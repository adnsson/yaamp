package adnsson.musicplayer.data.repository

import adnsson.musicplayer.data.audio.SELF_PARSED_EXTENSIONS
import adnsson.musicplayer.data.audio.YearTagReader
import adnsson.musicplayer.data.audio.ArtworkPayload
import adnsson.musicplayer.data.audio.AudioHeaderInspector
import adnsson.musicplayer.data.audio.SongTagData
import adnsson.musicplayer.data.audio.SongTagReader
import adnsson.musicplayer.data.audio.SongTagWriter
import adnsson.musicplayer.data.audio.TagKeys
import adnsson.musicplayer.data.audio.TagSaveStatus
import adnsson.musicplayer.data.audio.TagWriteOutcome
import adnsson.musicplayer.data.lyrics.LyricLine
import adnsson.musicplayer.data.lyrics.LyricsLoader
import adnsson.musicplayer.data.lyrics.LyricsRevision
import adnsson.musicplayer.data.playlist.M3uPlaylistIo
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.model.albumArtUriFor
import adnsson.musicplayer.model.hasOwnArtwork
import adnsson.musicplayer.util.DiskPathCase
import adnsson.musicplayer.model.stableSongId
import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.storage.StorageManager
import android.provider.MediaStore
import android.util.LruCache
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

sealed interface FolderRenameResult {
    data class Success(val newPath: String, val affectedCount: Int) : FolderRenameResult
    object NoAccess : FolderRenameResult
    object InvalidName : FolderRenameResult
    object NotFound : FolderRenameResult
    object AlreadyExists : FolderRenameResult
    object Failed : FolderRenameResult
}

private val INVALID_FOLDER_NAME_REGEX = Regex("""[\\/:*?"<>|\u0000]""")

private const val YEAR_BATCH_SIZE = 100

class AudioRepository(private val context: Context) {

    private val specsCache = LruCache<Long, Triple<String, String, String>>(200)
    private val lyricsCache = LruCache<Long, Pair<String, List<LyricLine>>>(100)

    private val headerInspector = AudioHeaderInspector(context)
    private val lyricsLoader = LyricsLoader(context)
    private val playlistIo = M3uPlaylistIo(context)

    private val librarySnapshotCacheFile by lazy {
        File(context.cacheDir, "library_songs_snapshot_v4.json")
    }

    private val legacyLibrarySnapshotCacheFile by lazy {
        File(context.cacheDir, "library_songs_snapshot_v2.json")
    }

    private val extendedScanCacheFile by lazy {
        File(context.cacheDir, "extended_audio_scan_cache_v6.json")
    }

    private data class CachedExtendedSong(
        val lastModified: Long,
        val sizeBytes: Long,
        val song: Song
    )

    fun hasAllFilesAccess(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()
    }

    fun invalidateLibraryCache() {
        try {
            if (librarySnapshotCacheFile.exists()) {
                librarySnapshotCacheFile.delete()
            }
            if (legacyLibrarySnapshotCacheFile.exists()) {
                legacyLibrarySnapshotCacheFile.delete()
            }
            if (extendedScanCacheFile.exists()) {
                extendedScanCacheFile.delete()
            }
        } catch (e: Exception) {
            android.util.Log.w("MusicPlayer.AudioRepository", "Handled exception", e)
        }
    }

    fun invalidateLibrarySnapshotOnly() {
        try {
            if (librarySnapshotCacheFile.exists()) {
                librarySnapshotCacheFile.delete()
            }
            if (legacyLibrarySnapshotCacheFile.exists()) {
                legacyLibrarySnapshotCacheFile.delete()
            }
        } catch (e: Exception) {
            android.util.Log.w("MusicPlayer.AudioRepository", "Handled exception", e)
        }
    }

    private fun normalizePathKey(rawPath: String): String {
        if (rawPath.isBlank()) return ""
        val file = File(rawPath)
        val resolved = runCatching { file.canonicalPath }.getOrElse { file.absolutePath }
        return resolved.lowercase(Locale.ROOT)
    }

    private fun resolveMediaStoreAudioUri(song: Song): Uri? {
        if (song.uri.scheme != "content") return null
        val authority = song.uri.authority.orEmpty()
        if (!authority.contains("media")) return null
        val path = song.uri.path.orEmpty()
        if (!path.contains("/audio/media/")) return null
        return song.uri
    }

    /**
     * Penanda perubahan MediaStore. `MediaStore.getVersion` saja hanya berubah saat database
     * MediaStore dibuat ulang, jadi di API 30+ ditambah generation tiap volume eksternal
     * (naik setiap ada lagu ditambah, dihapus, atau tag-nya diubah).
     */
    private fun currentMediaStoreVersion(): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return "legacy"
        return try {
            val version = MediaStore.getVersion(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val generations = MediaStore.getExternalVolumeNames(context)
                    .sorted()
                    .joinToString(",") { volume ->
                        "$volume=${MediaStore.getGeneration(context, volume)}"
                    }
                "$version|$generations"
            } else {
                version
            }
        } catch (e: Exception) {
            android.util.Log.w("MusicPlayer.AudioRepository", "Handled exception", e)
            "unknown"
        }
    }

    /**
     * Stempel library saat ini, atau null bila tidak bisa dipakai untuk mendeteksi perubahan
     * (API < 29 atau MediaStore tidak bisa ditanya). Dua stempel sama berarti isi library sama.
     */
    suspend fun libraryStamp(): String? = withContext(Dispatchers.IO) {
        val stamp = "${currentMediaStoreVersion()}|allFiles=${hasAllFilesAccess()}"
        stamp.takeUnless { it.startsWith("legacy") || it.startsWith("unknown") }
    }

    /** Emit setiap kali MediaStore audio berubah (lagu ditambah/dihapus/diedit). Belum di-debounce. */
    fun observeMediaStoreChanges(): Flow<Unit> = callbackFlow {
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        context.contentResolver.registerContentObserver(uri, true, observer)
        awaitClose { context.contentResolver.unregisterContentObserver(observer) }
    }.conflate()

    suspend fun loadAllSongs(forceRescan: Boolean = false): List<Song> = withContext(Dispatchers.IO) {
        val currentVersion = currentMediaStoreVersion()
        val canDirectScan = hasAllFilesAccess()

        if (forceRescan) {
            invalidateLibraryCache()
        }

        if (!forceRescan && currentVersion != "legacy" && currentVersion != "unknown") {
            readLibrarySnapshot(currentVersion, canDirectScan)?.let { cachedSongs ->
                return@withContext cachedSongs
            }
        }

        val songs = ArrayList<Song>(256)
        val pathCase = DiskPathCase()
        val seenPaths = HashSet<String>(256)

        // Muat cache metadata per-file (.dsf/.aiff/.ape/.wav) agar file yang tidak berubah tidak dibaca ulang dari disk
        val existingExtendedCache = if (forceRescan) mutableMapOf() else readExtendedCache()
        val updatedExtendedCache = LinkedHashMap<String, CachedExtendedSong>(existingExtendedCache.size)

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val isApi30Plus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        val legacyGenreMap = if (isApi30Plus) emptyMap() else loadAudioGenreMap()

        val projectionList = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.COMPOSER,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.MIME_TYPE
        )
        if (isApi30Plus) {
            projectionList.add(MediaStore.Audio.Media.GENRE)
            projectionList.add(MediaStore.Audio.Media.ALBUM_ARTIST)
            projectionList.add(MediaStore.Audio.Media.DISC_NUMBER)
            projectionList.add(MediaStore.Audio.Media.BITRATE)
        }

        val selection = "(" +
                "${MediaStore.Audio.Media.DURATION} > 5000 AND (" +
                "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR " +
                "${MediaStore.Audio.Media.DATA} LIKE '%.opus' OR " +
                "${MediaStore.Audio.Media.DATA} LIKE '%.flac' OR " +
                "${MediaStore.Audio.Media.DATA} LIKE '%.m4a' OR " +
                "${MediaStore.Audio.Media.DATA} LIKE '%.aac')" +
                ") OR (" +
                "${MediaStore.Audio.Media.SIZE} > 0 AND (" +
                "${MediaStore.Audio.Media.DATA} LIKE '%.aiff' OR " +
                "${MediaStore.Audio.Media.DATA} LIKE '%.aif' OR " +
                "${MediaStore.Audio.Media.DATA} LIKE '%.dsf' OR " +
                "${MediaStore.Audio.Media.DATA} LIKE '%.ape' OR " +
                "${MediaStore.Audio.Media.DATA} LIKE '%.alac' OR " +
                "${MediaStore.Audio.Media.DATA} LIKE '%.wv' OR " +
                "${MediaStore.Audio.Media.DATA} LIKE '%.wma')" +
                ")"

        context.contentResolver.query(
            collection,
            projectionList.toTypedArray(),
            selection,
            null,
            "${MediaStore.Audio.Media.TITLE} ASC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val trackCol = cursor.getColumnIndex(MediaStore.Audio.Media.TRACK)
            val composerCol = cursor.getColumnIndex(MediaStore.Audio.Media.COMPOSER)
            val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val pathCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
            val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)

            val genreCol = if (isApi30Plus) cursor.getColumnIndex(MediaStore.Audio.Media.GENRE) else -1
            val albumArtistCol = if (isApi30Plus) cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ARTIST) else -1
            val discCol = if (isApi30Plus) cursor.getColumnIndex(MediaStore.Audio.Media.DISC_NUMBER) else -1
            val bitrateCol = if (isApi30Plus) cursor.getColumnIndex(MediaStore.Audio.Media.BITRATE) else -1

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val path = pathCase.resolve(cursor.getString(pathCol).orEmpty())
                if (path.isNotBlank() && !File(path).exists()) continue
                val pathKey = normalizePathKey(path)
                if (pathKey.isNotBlank()) {
                    if (!seenPaths.add(pathKey)) continue
                }
                val ext = path.substringAfterLast('.', "").uppercase(Locale.ROOT)
                val mime = cursor.getString(mimeCol).orEmpty()
                val formatLabel = headerInspector.resolveFormatLabel(ext, mime)
                val mediaUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)

                val rawTitle = cursor.getString(titleCol)
                val title = if (!rawTitle.isNullOrBlank()) {
                    rawTitle
                } else {
                    path.substringAfterLast('/').substringBeforeLast('.', "Unknown Title")
                }

                val dateAddedSeconds = cursor.getLong(dateAddedCol)
                val sizeBytes = cursor.getLong(sizeCol)
                val directGenre = if (genreCol >= 0) cursor.getString(genreCol)?.trim().orEmpty() else ""
                val resolvedGenre = directGenre
                    .takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                    ?: legacyGenreMap[id].orEmpty()
                val mediaYear = cursor.getInt(yearCol)

                if (ext == "DSF" && path.isNotBlank()) {
                    val dsfFile = File(path)
                    if (dsfFile.exists() && dsfFile.canRead()) {
                        val lastMod = dsfFile.lastModified()
                        val actualSize = if (sizeBytes > 0L) sizeBytes else dsfFile.length()
                        val cached = existingExtendedCache[pathKey]
                        val uniqueId = stableSongId(pathKey, mediaUri.toString())
                        val resolvedDsf = if (cached != null && cached.lastModified == lastMod && cached.sizeBytes == actualSize) {
                            cached.song.copy(id = uniqueId, uri = mediaUri, filePath = path)
                        } else {
                            val parsedDsf = headerInspector.buildSongFromFileOrUri(
                                id = uniqueId,
                                uri = mediaUri,
                                file = dsfFile,
                                fallbackTitle = title,
                                dateAddedSeconds = dateAddedSeconds,
                                sizeBytes = actualSize,
                                mimeType = mime.ifBlank { "audio/dsf" },
                                formatLabel = formatLabel
                            )
                            parsedDsf.copy(
                                genre = parsedDsf.genre.ifBlank { resolvedGenre },
                                year = if (parsedDsf.year > 0) parsedDsf.year else mediaYear
                            )
                        }
                        if (pathKey.isNotBlank()) {
                            updatedExtendedCache[pathKey] = CachedExtendedSong(lastMod, actualSize, resolvedDsf)
                        }
                        songs.add(resolvedDsf)
                        continue
                    }
                }

                val rawMediaArtist = cursor.getString(artistCol)
                    ?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                val rawMediaAlbum = cursor.getString(albumCol)
                    ?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                val rawAlbumArtist = if (albumArtistCol >= 0) cursor.getString(albumArtistCol)?.trim().orEmpty() else ""

                var finalTitle = title
                var finalArtist = rawMediaArtist ?: "Unknown Artist"
                var finalAlbum = rawMediaAlbum ?: "Unknown Album"
                var finalAlbumArtist = rawAlbumArtist
                    .takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                    ?: finalArtist

                if (ext in setOf("WAV", "AIFF", "AIF") && path.isNotBlank() &&
                    (rawMediaArtist == null || rawMediaAlbum == null)
                ) {
                    val audioFile = File(path)
                    if (audioFile.exists() && audioFile.canRead()) {
                        val lastMod = audioFile.lastModified()
                        val cached = existingExtendedCache[pathKey]
                        if (cached != null && cached.lastModified == lastMod && cached.sizeBytes == sizeBytes) {
                            finalTitle = cached.song.title.ifBlank { finalTitle }
                            finalArtist = cached.song.artist.ifBlank { finalArtist }
                            finalAlbum = cached.song.album.ifBlank { finalAlbum }
                            finalAlbumArtist = cached.song.albumArtist.ifBlank { finalArtist }
                        } else {
                            val tagEntries = SongTagReader.read(audioFile)?.entries.orEmpty()
                            fun tagVal(key: String) = tagEntries
                                .firstOrNull { it.key == key }?.value?.trim()?.takeIf { it.isNotEmpty() }
                            finalTitle = tagVal(TagKeys.TITLE) ?: finalTitle
                            finalArtist = tagVal(TagKeys.ARTIST) ?: finalArtist
                            finalAlbum = tagVal(TagKeys.ALBUM) ?: finalAlbum
                            finalAlbumArtist = tagVal(TagKeys.ALBUMARTIST) ?: finalArtist
                        }
                    }
                }

                val rawTrack = if (trackCol >= 0) cursor.getInt(trackCol) else 0
                val normalizedTrack = if (rawTrack >= 1000) rawTrack % 1000 else rawTrack
                val rawDisc = if (discCol >= 0) {
                    cursor.getString(discCol)?.substringBefore('/')?.trim()?.toIntOrNull() ?: 0
                } else 0
                val normalizedDisc = when {
                    rawDisc > 0 -> rawDisc
                    rawTrack >= 1000 -> rawTrack / 1000
                    else -> 0
                }

                val resolvedComposer = if (composerCol >= 0) {
                    cursor.getString(composerCol)?.trim()
                        ?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                        .orEmpty()
                } else ""

                val resolvedBitrate = if (bitrateCol >= 0) cursor.getInt(bitrateCol) else 0

                var durationMs = cursor.getLong(durCol)
                if (durationMs <= 0L && path.isNotBlank()) {
                    val file = File(path)
                    if (file.exists()) {
                        val lastMod = file.lastModified()
                        val cached = existingExtendedCache[pathKey]
                        if (cached != null && cached.lastModified == lastMod && cached.sizeBytes == sizeBytes && cached.song.durationMs > 0L) {
                            durationMs = cached.song.durationMs
                        } else {
                            durationMs = headerInspector.probeDurationFromHeader(file)
                        }
                    }
                }

                val song = Song(
                    id = stableSongId(pathKey.ifBlank { path }, mediaUri.toString()),
                    title = finalTitle,
                    artist = finalArtist,
                    albumArtist = finalAlbumArtist,
                    album = finalAlbum,
                    albumId = cursor.getLong(albumIdCol),
                    trackNumber = normalizedTrack,
                    discNumber = normalizedDisc,
                    composer = resolvedComposer,
                    bitrate = resolvedBitrate,
                    durationMs = durationMs,
                    uri = mediaUri,
                    filePath = path,
                    genre = resolvedGenre,
                    year = mediaYear,
                    dateAddedSeconds = dateAddedSeconds,
                    sizeBytes = sizeBytes,
                    mimeType = mime,
                    formatLabel = formatLabel
                )
                // Nilai MediaStore untuk format ini kosong, jadi tag dibaca dari file.
                val finalSong = if (path.substringAfterLast('.').lowercase(Locale.ROOT) in SELF_PARSED_EXTENSIONS) {
                    refreshSongFromTags(song)
                } else song
                if (ext in setOf("AIFF", "AIF", "APE", "WV", "WMA", "WAV") && pathKey.isNotBlank()) {
                    val f = File(path)
                    if (f.exists()) {
                        updatedExtendedCache[pathKey] = CachedExtendedSong(f.lastModified(), sizeBytes, finalSong)
                    }
                }
                songs.add(finalSong)
            }
        }

        loadUnindexedExtendedAudioFromFiles(songs, seenPaths, existingExtendedCache, updatedExtendedCache)

        if (canDirectScan) {
            if (forceRescan || !extendedScanCacheFile.exists()) {
                scanStorageForExtendedAudio(songs, seenPaths, existingExtendedCache, updatedExtendedCache)
            } else {
                for ((key, item) in existingExtendedCache) {
                    val normKey = normalizePathKey(item.song.filePath)
                    if (normKey.isNotBlank() && normKey !in seenPaths && item.song.filePath.isNotBlank()) {
                        val f = File(item.song.filePath)
                        if (f.exists() && f.lastModified() == item.lastModified && f.length() == item.sizeBytes) {
                            seenPaths.add(normKey)
                            val updatedSong = item.song.copy(
                                id = stableSongId(normKey, item.song.uri.toString())
                            )
                            updatedExtendedCache[normKey] = CachedExtendedSong(item.lastModified, item.sizeBytes, updatedSong)
                            songs.add(updatedSong)
                        }
                    }
                }
            }
        }

        writeExtendedCache(updatedExtendedCache)

        applyCachedYears(songs)

        songs.sortBy { it.title.lowercase(Locale.ROOT) }
        if (currentVersion != "legacy" && currentVersion != "unknown") {
            writeLibrarySnapshot(currentVersion, canDirectScan, songs)
        }
        songs
    }

    /*
     * MediaStore tidak selalu membaca tahun (mis. WAV/AIFF/OGG/Opus/FLAC), jadi tahun yang kosong
     * dibaca dari tag file. Hasilnya (termasuk "tidak ada tahun") disimpan per path dan dipakai
     * ulang selama waktu ubah dan ukuran file tidak berubah.
     */
    private val yearCache by lazy { context.getSharedPreferences("tag_year_cache", Context.MODE_PRIVATE) }

    private fun yearStamp(file: File) = "${file.lastModified()}:${file.length()}:"

    private fun cachedYear(file: File, key: String): Int? {
        val cached = yearCache.getString(key, null) ?: return null
        val stamp = yearStamp(file)
        return if (cached.startsWith(stamp)) cached.substring(stamp.length).toIntOrNull() else null
    }

    /** Hanya memakai cache, tanpa membaca isi file, supaya scan tidak tertahan. */
    private fun applyCachedYears(songs: MutableList<Song>) {
        for (i in songs.indices) {
            val song = songs[i]
            if (song.year > 0 || song.filePath.isBlank()) continue
            val year = cachedYear(File(song.filePath), normalizePathKey(song.filePath)) ?: continue
            if (year > 0) songs[i] = song.copy(year = year)
        }
    }

    /**
     * Membaca tahun yang belum ada. [onBatch] menerima hasil (id lagu ke tahun) secara berkala,
     * dan cache disimpan di tiap batch supaya tidak mengulang bila aplikasi ditutup.
     */
    suspend fun readMissingYears(songs: List<Song>, onBatch: suspend (Map<Long, Int>) -> Unit) =
        withContext(Dispatchers.IO) {
            val found = HashMap<Long, Int>()
            var editor = yearCache.edit()
            var reads = 0
            for (song in songs) {
                ensureActive()
                if (song.year > 0 || song.filePath.isBlank()) continue
                val file = File(song.filePath)
                if (!file.canRead()) continue
                val key = normalizePathKey(song.filePath)
                var year = cachedYear(file, key)
                if (year == null) {
                    // Gagal baca tidak disimpan, supaya dicoba lagi pada scan berikutnya.
                    year = YearTagReader.read(file) ?: continue
                    editor.putString(key, yearStamp(file) + year)
                    reads++
                }
                if (year > 0) found[song.id] = year
                if (reads >= YEAR_BATCH_SIZE) {
                    editor.apply()
                    editor = yearCache.edit()
                    reads = 0
                    onBatch(HashMap(found))
                    found.clear()
                }
            }
            editor.apply()
            if (found.isNotEmpty()) onBatch(found)
        }

    private fun resolveStorageRoots(): List<File> {
        val roots = LinkedHashMap<String, File>()

        @Suppress("DEPRECATION")
        Environment.getExternalStorageDirectory()?.let { primary ->
            if (primary.exists() && primary.isDirectory && primary.canRead()) {
                roots[normalizePathKey(primary.absolutePath)] = primary
            }
        }

        // 1. Deteksi SD Card & USB OTG dari StorageManager (Android 11+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val sm = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
            sm?.storageVolumes?.forEach { volume ->
                val dir = volume.directory ?: return@forEach
                if (dir.exists() && dir.isDirectory && dir.canRead()) {
                    roots.putIfAbsent(normalizePathKey(dir.absolutePath), dir)
                }
            }
        }

        // 2. Fallback dari getExternalFilesDirs
        context.getExternalFilesDirs(null).forEach { appDir ->
            val path = appDir?.absolutePath ?: return@forEach
            val androidIdx = path.indexOf("/Android/")
            if (androidIdx > 0) {
                val volRoot = File(path.substring(0, androidIdx))
                if (volRoot.exists() && volRoot.isDirectory && volRoot.canRead()) {
                    roots.putIfAbsent(normalizePathKey(volRoot.absolutePath), volRoot)
                }
            }
        }

        return roots.values.toList()
    }

    private fun scanStorageForExtendedAudio(
        targetList: MutableList<Song>,
        seenPaths: MutableSet<String>,
        existingCache: Map<String, CachedExtendedSong>,
        updatedCache: MutableMap<String, CachedExtendedSong>
    ) {
        @Suppress("DEPRECATION")
        val primaryKey = normalizePathKey(Environment.getExternalStorageDirectory().absolutePath)
        val foundFiles = ArrayList<File>(64)

        for (root in resolveStorageRoots()) {
            val isRemovableVolume = normalizePathKey(root.absolutePath) != primaryKey
            collectExtendedAudioFiles(root, foundFiles, includeAllAudioFormats = isRemovableVolume)
        }

        for (file in foundFiles) {
            val pathKey = normalizePathKey(file.absolutePath)
            if (pathKey.isBlank() || !seenPaths.add(pathKey)) continue

            val lastMod = file.lastModified()
            val sizeBytes = file.length()
            val cached = existingCache[pathKey]
            val fileUri = Uri.fromFile(file)
            val uniqueId = stableSongId(pathKey, fileUri.toString())

            val song = if (cached != null && cached.lastModified == lastMod && cached.sizeBytes == sizeBytes) {
                cached.song.copy(id = uniqueId, uri = fileUri, filePath = file.absolutePath)
            } else {
                val extLower = file.extension.lowercase(Locale.ROOT)
                val extUpper = extLower.uppercase(Locale.ROOT)
                val fallbackTitle = file.nameWithoutExtension.ifBlank { "Unknown Title" }

                headerInspector.buildSongFromFileOrUri(
                    id = uniqueId,
                    uri = fileUri,
                    file = file,
                    fallbackTitle = fallbackTitle,
                    dateAddedSeconds = lastMod / 1000L,
                    sizeBytes = sizeBytes,
                    mimeType = "audio/$extLower",
                    formatLabel = headerInspector.resolveFormatLabel(extUpper, "")
                )
            }

            updatedCache[pathKey] = CachedExtendedSong(lastMod, sizeBytes, song)
            targetList.add(song)
        }
    }

    private fun collectExtendedAudioFiles(
        rootDir: File,
        outFiles: MutableList<File>,
        includeAllAudioFormats: Boolean = false
    ) {
        val extendedExts = setOf("dsf", "aiff", "aif", "ape", "wv", "wma")
        val standardExts = setOf("mp3", "flac", "opus", "m4a", "aac", "ogg", "wav", "alac")
        val supportedExts = if (includeAllAudioFormats) extendedExts + standardExts else extendedExts

        val skippedTopFolders = setOf(
            "Android", "DCIM", "Pictures", "Movies", "Alarms",
            "Notifications", "Ringtones", "Subtitles", "MIUI", "System Volume Information"
        )
        val stack = ArrayDeque<File>()
        stack.addLast(rootDir)

        while (stack.isNotEmpty()) {
            val dir = stack.removeLast()
            val children = dir.listFiles() ?: continue
            if (children.any { it.name == ".nomedia" }) continue

            for (child in children) {
                val name = child.name
                if (name.startsWith(".")) continue
                if (child.isDirectory) {
                    if (name !in skippedTopFolders) {
                        stack.addLast(child)
                    }
                } else if (child.isFile && child.length() > 0L) {
                    val dotIdx = name.lastIndexOf('.')
                    if (dotIdx > 0) {
                        val ext = name.substring(dotIdx + 1).lowercase(Locale.ROOT)
                        if (ext in supportedExts) {
                            outFiles.add(child)
                        }
                    }
                }
            }
        }
    }

    /**
     * Memindahkan folder. Bila sistem menolak rename folder secara langsung, isinya dipindahkan
     * satu per satu ke folder baru; kalau ada yang gagal, yang sudah pindah dikembalikan.
     */
    private fun moveDirectory(source: File, target: File): Boolean {
        if (source.renameTo(target)) return true
        val children = source.listFiles() ?: return false
        if (target.exists() || !target.mkdir()) return false
        val moved = ArrayList<Pair<File, File>>(children.size)
        for (child in children) {
            val destination = File(target, child.name)
            val ok = if (child.isDirectory) moveDirectory(child, destination) else child.renameTo(destination)
            if (!ok) {
                android.util.Log.w("MusicPlayer.AudioRepository", "Gagal memindahkan ${child.absolutePath}")
                moved.asReversed().forEach { (from, to) ->
                    if (to.isDirectory) moveDirectory(to, from) else to.renameTo(from)
                }
                target.delete()
                return false
            }
            moved.add(child to destination)
        }
        source.delete()
        return true
    }

    private fun collectFilesUnder(rootDir: File): List<File> {
        val outFiles = ArrayList<File>()
        val stack = ArrayDeque<File>()
        stack.addLast(rootDir)
        while (stack.isNotEmpty()) {
            val dir = stack.removeLast()
            val children = dir.listFiles() ?: continue
            for (child in children) {
                if (child.isDirectory) {
                    stack.addLast(child)
                } else if (child.isFile) {
                    outFiles.add(child)
                }
            }
        }
        return outFiles
    }

    private suspend fun scanPathsAndWait(paths: List<String>, timeoutMs: Long = 12_000L) {
        if (paths.isEmpty()) return
        withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<Unit> { cont ->
                val remaining = AtomicInteger(paths.size)
                MediaScannerConnection.scanFile(
                    context,
                    paths.toTypedArray(),
                    null
                ) { _, _ ->
                    if (remaining.decrementAndGet() <= 0 && cont.isActive) {
                        cont.resume(Unit)
                    }
                }
            }
        }
    }

    private fun loadUnindexedExtendedAudioFromFiles(
        targetList: MutableList<Song>,
        seenPaths: MutableSet<String>,
        existingCache: Map<String, CachedExtendedSong>,
        updatedCache: MutableMap<String, CachedExtendedSong>
    ) {
        val pathCase = DiskPathCase()
        val filesCollection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Files.getContentUri("external")
        }

        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DATA,
            MediaStore.Files.FileColumns.TITLE,
            MediaStore.Files.FileColumns.DATE_ADDED,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.MIME_TYPE
        )

        val selection = "${MediaStore.Files.FileColumns.SIZE} > 0 AND (" +
                "${MediaStore.Files.FileColumns.DATA} LIKE '%.aiff' OR " +
                "${MediaStore.Files.FileColumns.DATA} LIKE '%.aif' OR " +
                "${MediaStore.Files.FileColumns.DATA} LIKE '%.dsf' OR " +
                "${MediaStore.Files.FileColumns.DATA} LIKE '%.ape' OR " +
                "${MediaStore.Files.FileColumns.DATA} LIKE '%.wv' OR " +
                "${MediaStore.Files.FileColumns.DATA} LIKE '%.wma')"

        try {
            context.contentResolver.query(
                filesCollection,
                projection,
                selection,
                null,
                null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATA)
                val titleCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.TITLE)
                val dateAddedCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATE_ADDED)
                val sizeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.SIZE)
                val mimeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.MIME_TYPE)

                while (cursor.moveToNext()) {
                    val path = pathCase.resolve(cursor.getString(dataCol).orEmpty())
                    if (path.isBlank()) continue
                    val pathKey = normalizePathKey(path)
                    if (pathKey.isBlank() || !seenPaths.add(pathKey)) continue

                    val file = File(path)
                    if (!file.exists() || !file.canRead()) continue

                    val lastMod = file.lastModified()
                    val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol).takeIf { it > 0L } ?: file.length() else file.length()
                    val cached = existingCache[pathKey]
                    val fileId = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(filesCollection, fileId)
                    val uniqueId = stableSongId(pathKey, contentUri.toString())

                    val parsedSong = if (cached != null && cached.lastModified == lastMod && cached.sizeBytes == sizeBytes) {
                        cached.song.copy(id = uniqueId, uri = contentUri, filePath = path)
                    } else {
                        val ext = file.extension.uppercase(Locale.ROOT)
                        val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                        val rawTitle = if (titleCol >= 0) cursor.getString(titleCol) else null
                        val fallbackTitle = file.nameWithoutExtension.ifBlank { "Unknown Title" }
                        val dateAdded = if (dateAddedCol >= 0) cursor.getLong(dateAddedCol) else (lastMod / 1000L)

                        headerInspector.buildSongFromFileOrUri(
                            id = uniqueId,
                            uri = contentUri,
                            file = file,
                            fallbackTitle = rawTitle?.takeIf { it.isNotBlank() } ?: fallbackTitle,
                            dateAddedSeconds = dateAdded,
                            sizeBytes = sizeBytes,
                            mimeType = mime.ifBlank { "audio/${ext.lowercase(Locale.ROOT)}" },
                            formatLabel = headerInspector.resolveFormatLabel(ext, mime)
                        )
                    }

                    updatedCache[pathKey] = CachedExtendedSong(lastMod, sizeBytes, parsedSong)
                    targetList.add(parsedSong)
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("MusicPlayer.AudioRepository", "Handled exception", e)
        }
    }

    /**
     * Snapshot terakhir walaupun MediaStore sudah berubah, untuk ditampilkan selagi library dipindai.
     * Nilai kedua true bila snapshot masih terbaru sehingga tidak perlu dipindai lagi.
     */
    suspend fun loadCachedSongs(): Pair<List<Song>, Boolean>? = withContext(Dispatchers.IO) {
        val currentVersion = currentMediaStoreVersion()
        readLibrarySnapshot(hasAllFilesAccess())?.let { (version, songs) ->
            val isCurrent = version == currentVersion && version != "legacy" && version != "unknown"
            songs to isCurrent
        }
    }

    private fun readLibrarySnapshot(expectedVersion: String, expectedAllFilesAccess: Boolean): List<Song>? =
        readLibrarySnapshot(expectedAllFilesAccess, expectedVersion)?.second

    /** Mengembalikan versi dan isi snapshot. Bila [requiredVersion] diisi, versi lain langsung ditolak. */
    private fun readLibrarySnapshot(
        expectedAllFilesAccess: Boolean,
        requiredVersion: String? = null
    ): Pair<String, List<Song>>? {
        if (!librarySnapshotCacheFile.exists()) return null
        return try {
            val root = JSONObject(librarySnapshotCacheFile.readText(Charsets.UTF_8))
            val version = root.optString("version", "")
            if (requiredVersion != null && version != requiredVersion) return null
            if (root.optBoolean("allFilesAccess", false) != expectedAllFilesAccess) return null
            val arr = root.optJSONArray("songs") ?: return null
            if (arr.length() == 0) return null

            val list = ArrayList<Song>(arr.length())
            val seenIds = HashSet<Long>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val song = jsonToSong(obj)
                if (seenIds.add(song.id)) {
                    list.add(song)
                }
            }
            if (list.isEmpty()) null else version to list
        } catch (e: Exception) {
            android.util.Log.w("MusicPlayer.AudioRepository", "Handled exception", e)
            null
        }
    }

    private fun writeLibrarySnapshot(version: String, allFilesAccess: Boolean, songs: List<Song>) {
        try {
            val arr = JSONArray()
            for (s in songs) {
                arr.put(songToJson(s))
            }
            val root = JSONObject().apply {
                put("version", version)
                put("allFilesAccess", allFilesAccess)
                put("songs", arr)
            }
            val tmp = File(librarySnapshotCacheFile.parentFile, librarySnapshotCacheFile.name + ".tmp")
            tmp.writeText(root.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(librarySnapshotCacheFile)) {
                librarySnapshotCacheFile.delete()
                if (!tmp.renameTo(librarySnapshotCacheFile)) tmp.delete()
            }
        } catch (e: Exception) {
            android.util.Log.w("MusicPlayer.AudioRepository", "Handled exception", e)
        }
    }

    private fun readExtendedCache(): MutableMap<String, CachedExtendedSong> {
        val result = HashMap<String, CachedExtendedSong>()
        if (!extendedScanCacheFile.exists()) return result
        try {
            val arr = JSONArray(extendedScanCacheFile.readText(Charsets.UTF_8))
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val song = jsonToSong(obj)
                val key = obj.optString("key", "").ifBlank { normalizePathKey(song.filePath) }
                if (key.isBlank()) continue
                val lastMod = obj.optLong("lastModified", 0L)
                val sizeBytes = obj.optLong("sizeBytes", 0L)
                result[key] = CachedExtendedSong(lastMod, sizeBytes, song)
            }
        } catch (e: Exception) {
            android.util.Log.w("MusicPlayer.AudioRepository", "Handled exception", e)
        }
        return result
    }

    private fun writeExtendedCache(entries: Map<String, CachedExtendedSong>) {
        try {
            val arr = JSONArray()
            for ((key, item) in entries) {
                arr.put(songToJson(item.song).apply {
                    put("key", key)
                    put("lastModified", item.lastModified)
                    put("sizeBytes", item.sizeBytes)
                })
            }
            val tmp = File(extendedScanCacheFile.parentFile, extendedScanCacheFile.name + ".tmp")
            tmp.writeText(arr.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(extendedScanCacheFile)) {
                extendedScanCacheFile.delete()
                if (!tmp.renameTo(extendedScanCacheFile)) tmp.delete()
            }
        } catch (e: Exception) {
            android.util.Log.w("MusicPlayer.AudioRepository", "Handled exception", e)
        }
    }

    private fun songToJson(s: Song): JSONObject = JSONObject().apply {
        put("id", s.id)
        put("title", s.title)
        put("artist", s.artist)
        put("albumArtist", s.albumArtist)
        put("album", s.album)
        put("albumId", s.albumId)
        put("trackNumber", s.trackNumber)
        put("discNumber", s.discNumber)
        put("composer", s.composer)
        put("bitrate", s.bitrate)
        put("durationMs", s.durationMs)
        put("sizeBytes", s.sizeBytes)
        put("mimeType", s.mimeType)
        put("formatLabel", s.formatLabel)
        put("genre", s.genre)
        put("year", s.year)
        put("dateAddedSeconds", s.dateAddedSeconds)
        put("uri", s.uri.toString())
        put("filePath", s.filePath)
        put("albumArtUri", s.albumArtUri.toString())
    }

    private fun jsonToSong(obj: JSONObject): Song {
        val albumId = obj.optLong("albumId", 0L)
        val artStr = obj.optString("albumArtUri", "")
        val filePath = obj.optString("filePath", "")
        val artUri = if (artStr.isNotBlank() && !hasOwnArtwork(filePath)) {
            Uri.parse(artStr)
        } else {
            albumArtUriFor(albumId, filePath)
        }
        val uriStr = obj.optString("uri", "")
        val pathKey = normalizePathKey(filePath)
        return Song(
            id = stableSongId(pathKey.ifBlank { filePath }, uriStr),
            title = obj.optString("title", "Unknown Title"),
            artist = obj.optString("artist", "Unknown Artist"),
            albumArtist = obj.optString("albumArtist", ""),
            album = obj.optString("album", "Unknown Album"),
            albumId = albumId,
            trackNumber = obj.optInt("trackNumber", 0),
            discNumber = obj.optInt("discNumber", 0),
            composer = obj.optString("composer", ""),
            bitrate = obj.optInt("bitrate", 0),
            durationMs = obj.optLong("durationMs", 0L),
            sizeBytes = obj.optLong("sizeBytes", 0L),
            mimeType = obj.optString("mimeType", "audio/mpeg"),
            formatLabel = obj.optString("formatLabel", "AUDIO"),
            genre = obj.optString("genre", ""),
            year = obj.optInt("year", 0),
            dateAddedSeconds = obj.optLong("dateAddedSeconds", 0L),
            uri = Uri.parse(uriStr),
            filePath = filePath,
            albumArtUri = artUri
        )
    }

    fun loadSongFromUri(uri: Uri, displayName: String? = null): Song? {
        val fileName = displayName ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Unknown Audio"
        val fallbackTitle = fileName.substringBeforeLast('.').ifBlank { fileName }
        val ext = fileName.substringAfterLast('.', "").uppercase(Locale.ROOT)
        val mime = context.contentResolver.getType(uri).orEmpty()
        val formatLabel = headerInspector.resolveFormatLabel(ext, mime)

        val filePath = uri.path?.takeIf { uri.scheme == "file" } ?: ""
        val pathKey = normalizePathKey(filePath)
        val uniqueId = stableSongId(filePath = pathKey.ifBlank { filePath }, uri = uri.toString())

        val localFile = filePath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }

        return headerInspector.buildSongFromFileOrUri(
            id = uniqueId,
            uri = uri,
            file = localFile,
            fallbackTitle = fallbackTitle,
            dateAddedSeconds = System.currentTimeMillis() / 1000L,
            sizeBytes = localFile?.length() ?: 0L,
            mimeType = mime.ifBlank { "audio/${ext.lowercase(Locale.ROOT)}" },
            formatLabel = formatLabel
        )
    }

    private fun loadAudioGenreMap(): Map<Long, String> {
        val result = HashMap<Long, String>()
        try {
            val genresUri = MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI
            val genreProjection = arrayOf(
                MediaStore.Audio.Genres._ID,
                MediaStore.Audio.Genres.NAME
            )
            context.contentResolver.query(genresUri, genreProjection, null, null, null)?.use { genreCursor ->
                val genreIdCol = genreCursor.getColumnIndexOrThrow(MediaStore.Audio.Genres._ID)
                val genreNameCol = genreCursor.getColumnIndexOrThrow(MediaStore.Audio.Genres.NAME)

                while (genreCursor.moveToNext()) {
                    val genreId = genreCursor.getLong(genreIdCol)
                    val genreName = genreCursor.getString(genreNameCol)?.trim().orEmpty()
                    if (genreName.isBlank() || genreName.equals("<unknown>", ignoreCase = true)) continue

                    val membersUri = MediaStore.Audio.Genres.Members.getContentUri("external", genreId)
                    val memberProjection = arrayOf(MediaStore.Audio.Genres.Members.AUDIO_ID)
                    context.contentResolver.query(membersUri, memberProjection, null, null, null)?.use { memberCursor ->
                        val audioIdCol = memberCursor.getColumnIndexOrThrow(MediaStore.Audio.Genres.Members.AUDIO_ID)
                        while (memberCursor.moveToNext()) {
                            result.putIfAbsent(memberCursor.getLong(audioIdCol), genreName)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("MusicPlayer.AudioRepository", "Handled exception", e)
        }
        return result
    }

    suspend fun extractAudioSpecs(song: Song): Triple<String, String, String> = withContext(Dispatchers.IO) {
        specsCache.get(song.id)?.let { return@withContext it }
        val resolved = headerInspector.extractSpecs(song)
        specsCache.put(song.id, resolved)
        resolved
    }

    suspend fun loadParsedLyrics(song: Song): List<LyricLine> = withContext(Dispatchers.IO) {
        // Cache hanya berlaku selama file audio dan .lrc pendampingnya tidak berubah.
        val audioFile = File(song.filePath)
        val lrcFile = File(audioFile.parentFile, "${audioFile.nameWithoutExtension}.lrc")
        val stamp = "${audioFile.lastModified()}|${lrcFile.lastModified()}"
        lyricsCache.get(song.id)
            ?.takeIf { it.first == stamp && it.second.isNotEmpty() }
            ?.let { return@withContext it.second }
        val parsed = lyricsLoader.loadParsedLyrics(song)
        lyricsCache.put(song.id, stamp to parsed)
        parsed
    }

    suspend fun exportPlaylistM3u8(outputUri: Uri, songs: List<Song>) = withContext(Dispatchers.IO) {
        playlistIo.exportM3u8(outputUri, songs)
    }

    suspend fun importPlaylistM3u(inputUri: Uri, librarySongs: List<Song>): Pair<String, List<Long>> =
        withContext(Dispatchers.IO) {
            playlistIo.importM3u(inputUri, librarySongs)
        }

    suspend fun renameFolder(oldPath: String, newName: String): FolderRenameResult = withContext(Dispatchers.IO) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty() ||
            trimmed == "." ||
            trimmed == ".." ||
            INVALID_FOLDER_NAME_REGEX.containsMatchIn(trimmed)
        ) {
            return@withContext FolderRenameResult.InvalidName
        }

        if (!hasAllFilesAccess()) {
            return@withContext FolderRenameResult.NoAccess
        }

        val oldDir = File(oldPath.trimEnd('/', '\\'))
        if (!oldDir.exists() || !oldDir.isDirectory) {
            return@withContext FolderRenameResult.NotFound
        }

        val parentDir = oldDir.parentFile ?: return@withContext FolderRenameResult.Failed
        if (oldDir.name == trimmed) {
            return@withContext FolderRenameResult.Success(oldDir.absolutePath, 0)
        }

        val newDir = File(parentDir, trimmed)
        val isCaseOnlyRename = oldDir.name.equals(trimmed, ignoreCase = true)
        if (!isCaseOnlyRename && newDir.exists()) {
            return@withContext FolderRenameResult.AlreadyExists
        }

        val oldBase = oldDir.absolutePath.trimEnd('/')
        val relativeFiles = collectFilesUnder(oldDir).map { file ->
            file.absolutePath.removePrefix(oldBase)
        }

        val renamed = if (isCaseOnlyRename) {
            // Nama sementara tidak diawali titik: folder tersembunyi bisa ditolak MediaProvider.
            val tempDir = File(parentDir, "${oldDir.name}_rename_${System.currentTimeMillis()}")
            if (tempDir.exists() || !moveDirectory(oldDir, tempDir)) {
                false
            } else if (!moveDirectory(tempDir, newDir)) {
                moveDirectory(tempDir, oldDir)
                false
            } else {
                true
            }
        } else {
            moveDirectory(oldDir, newDir)
        }

        if (!renamed || !newDir.isDirectory) {
            return@withContext FolderRenameResult.Failed
        }

        val newBase = newDir.absolutePath.trimEnd('/')
        val oldFilePaths = relativeFiles.map { oldBase + it }
        val newFilePaths = relativeFiles.map { newBase + it }

        specsCache.evictAll()
        lyricsCache.evictAll()
        invalidateLibraryCache()

        // Pada rename beda kapitalisasi saja, jangan scan path lama agar tidak terbaca sebagai file yang sama di FS case-insensitive.
        val pathsToScan = if (isCaseOnlyRename) newFilePaths else oldFilePaths + newFilePaths
        scanPathsAndWait(pathsToScan)

        FolderRenameResult.Success(newBase, newFilePaths.size)
    }

    fun updateSongMetadata(
        song: Song,
        title: String? = null,
        artist: String? = null,
        album: String? = null,
        albumArtist: String? = null,
        year: Int? = null,
        trackNumber: Int? = null
    ): Boolean = runCatching {
        val values = android.content.ContentValues().apply {
            if (title != null) put(MediaStore.Audio.Media.TITLE, title)
            if (artist != null) put(MediaStore.Audio.Media.ARTIST, artist)
            if (album != null) put(MediaStore.Audio.Media.ALBUM, album)
            if (albumArtist != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                put(MediaStore.Audio.Media.ALBUM_ARTIST, albumArtist)
            }
            if (year != null && year > 0) {
                put(MediaStore.Audio.Media.YEAR, year)
            }
            if (trackNumber != null && trackNumber > 0) {
                put(MediaStore.Audio.Media.TRACK, trackNumber)
            }
        }
        val mediaUri = resolveMediaStoreAudioUri(song)
        val updated = mediaUri != null && runCatching {
            context.contentResolver.update(mediaUri, values, null, null) > 0
        }.getOrDefault(false)

        if (song.filePath.isNotBlank()) {
            MediaScannerConnection.scanFile(
                context,
                arrayOf(song.filePath),
                null,
                null
            )
        }
        specsCache.remove(song.id)
        lyricsCache.remove(song.id)
        invalidateLibrarySnapshotOnly()
        updated || song.filePath.isNotBlank()
    }.getOrDefault(false)

    fun readSongTags(song: Song): SongTagData {
        val file = song.filePath.takeIf { it.isNotBlank() }?.let { File(it) }
        val fromFile = file?.let { SongTagReader.read(it) }
        if (fromFile != null && fromFile.entries.isNotEmpty()) return fromFile
        val fallback = SongTagReader.fallbackFromSong(song)
        return if (fromFile != null) fallback.copy(container = fromFile.container, hasArtwork = fromFile.hasArtwork) else fallback
    }

    /**
     * Membangun ulang field tag pada [song] dari isi file saat ini, supaya UI bisa langsung menampilkan hasil
     * edit tanpa menunggu MediaStore selesai memindai. Mengembalikan [song] apa adanya bila file tak terbaca.
     */
    fun refreshSongFromTags(song: Song): Song {
        val file = song.filePath.takeIf { it.isNotBlank() }?.let { File(it) } ?: return song
        val data = SongTagReader.read(file) ?: return song
        if (data.entries.isEmpty()) return song
        val grouped = LinkedHashMap<String, MutableList<String>>()
        for (e in data.entries) {
            val v = e.value.trim()
            if (v.isEmpty()) continue
            val list = grouped.getOrPut(e.key) { mutableListOf() }
            if (v !in list) list.add(v)
        }
        fun text(key: String) = grouped[key]?.joinToString("; ").orEmpty()
        val artist = text(TagKeys.ARTIST).ifBlank { song.artist }
        return song.copy(
            title = text(TagKeys.TITLE).ifBlank { song.title },
            artist = artist,
            album = text(TagKeys.ALBUM).ifBlank { song.album },
            albumArtist = text(TagKeys.ALBUMARTIST).ifBlank { artist },
            composer = text(TagKeys.COMPOSER),
            genre = text(TagKeys.GENRE),
            year = text(TagKeys.DATE).take(4).toIntOrNull() ?: 0,
            trackNumber = text(TagKeys.TRACKNUMBER).substringBefore('/').trim().toIntOrNull() ?: 0,
            discNumber = text(TagKeys.DISCNUMBER).substringBefore('/').trim().toIntOrNull() ?: 0
        )
    }

    /**
     * Menyimpan perubahan tag dan/atau cover artwork. [changes]: kunci kanonik (TITLE, ARTIST, ...,
     * atau tag bebas) -> nilai baru; nilai kosong berarti tag dihapus. Ditulis langsung ke file bila
     * formatnya didukung, dan selalu disinkronkan ke MediaStore untuk tag dasar.
     */
    fun writeSongTags(
        song: Song,
        changes: Map<String, String>,
        artwork: ArtworkPayload? = null
    ): TagSaveStatus = runCatching {
        if (changes.isEmpty() && artwork == null) return@runCatching TagSaveStatus.SAVED
        val file = song.filePath.takeIf { it.isNotBlank() }?.let { File(it) }
        val needsEmbedded = artwork != null || changes.keys.any { it !in TagKeys.MEDIASTORE_KEYS }
        val hasAccess = Environment.isExternalStorageManager() || (file?.canWrite() == true)
        var outcome = TagWriteOutcome.ERROR
        if (file != null && file.exists() && hasAccess) {
            outcome = SongTagWriter.write(
                file,
                changes,
                File(context.cacheDir, "tag_backup"),
                artwork
            )
        }

        val values = android.content.ContentValues()
        fun put(column: String, key: String, allowBlank: Boolean = true) {
            val v = changes[key] ?: return
            if (v.isBlank()) {
                if (allowBlank) values.putNull(column)
            } else {
                values.put(column, v)
            }
        }
        put(MediaStore.Audio.Media.TITLE, "TITLE", allowBlank = false)
        put(MediaStore.Audio.Media.ARTIST, "ARTIST", allowBlank = false)
        put(MediaStore.Audio.Media.ALBUM, "ALBUM", allowBlank = false)
        put(MediaStore.Audio.Media.ALBUM_ARTIST, "ALBUMARTIST")
        put(MediaStore.Audio.Media.COMPOSER, "COMPOSER")
        put(MediaStore.Audio.Media.GENRE, "GENRE")
        changes["DATE"]?.let { d ->
            val y = d.trim().take(4).toIntOrNull()
            if (y != null && y > 0) values.put(MediaStore.Audio.Media.YEAR, y)
        }
        changes["TRACKNUMBER"]?.toIntOrNull()?.takeIf { it > 0 }?.let {
            values.put(MediaStore.Audio.Media.TRACK, it)
        }
        changes["DISCNUMBER"]?.let { d ->
            if (d.isBlank()) values.putNull(MediaStore.Audio.Media.DISC_NUMBER)
            else values.put(MediaStore.Audio.Media.DISC_NUMBER, d)
        }

        val mediaUri = resolveMediaStoreAudioUri(song)
        val mediaStoreOk = mediaUri != null && values.size() > 0 && runCatching {
            context.contentResolver.update(mediaUri, values, null, null) > 0
        }.getOrDefault(false)

        val ext = file?.extension?.uppercase(Locale.ROOT).orEmpty()
        if (song.filePath.isNotBlank() && !(mediaStoreOk && ext in setOf("WAV", "AIFF", "AIF"))) {
            MediaScannerConnection.scanFile(context, arrayOf(song.filePath), null, null)
        }
        specsCache.remove(song.id)
        lyricsCache.remove(song.id)
        invalidateLibrarySnapshotOnly()
        if ("LYRICS" in changes) LyricsRevision.bump()

        when {
            outcome == TagWriteOutcome.OK -> TagSaveStatus.SAVED
            !needsEmbedded ->
                if (mediaStoreOk) TagSaveStatus.SAVED
                else if (!hasAccess) TagSaveStatus.NO_ACCESS
                else TagSaveStatus.FAILED
            !hasAccess -> TagSaveStatus.NO_ACCESS
            outcome == TagWriteOutcome.UNSUPPORTED ->
                if (mediaStoreOk) TagSaveStatus.BASIC_ONLY else TagSaveStatus.FAILED
            else -> TagSaveStatus.FAILED
        }
    }.getOrDefault(TagSaveStatus.FAILED)
}
