package adnsson.musicplayer.data.backup

import adnsson.musicplayer.state.MAX_HISTORY
import adnsson.musicplayer.state.KEY_RECENT_HISTORY
import adnsson.musicplayer.state.PLAY_COUNT_PREFS
import adnsson.musicplayer.data.prefs.ViewPreferences
import adnsson.musicplayer.data.prefs.PrefKeys
import adnsson.musicplayer.R
import adnsson.musicplayer.app.readActiveTabs
import adnsson.musicplayer.app.restoreActiveTabs
import adnsson.musicplayer.data.storage.StorageKind
import adnsson.musicplayer.model.ScanFilter
import adnsson.musicplayer.player.PlayerController
import adnsson.musicplayer.util.LauncherIcon
import adnsson.musicplayer.data.playlist.PlaylistDao
import adnsson.musicplayer.data.repository.FlavorArtistData
import adnsson.musicplayer.model.HomePinKey
import adnsson.musicplayer.model.LyricAlignment
import adnsson.musicplayer.model.LyricSettings
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.state.AppSettings
import adnsson.musicplayer.ui.screens.settings.HomeSectionType
import adnsson.musicplayer.util.showToast
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class SongRef(
    val songId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("songId", songId)
        put("title", title)
        put("artist", artist)
        put("album", album)
        put("durationMs", durationMs)
    }

    companion object {
        fun fromSong(song: Song): SongRef = SongRef(
            songId = song.id,
            title = song.title,
            artist = song.artist,
            album = song.album,
            durationMs = song.durationMs
        )

        fun fromJson(obj: JSONObject): SongRef = SongRef(
            songId = obj.optLong("songId", -1L),
            title = obj.optString("title", ""),
            artist = obj.optString("artist", ""),
            album = obj.optString("album", ""),
            durationMs = obj.optLong("durationMs", 0L)
        )
    }
}

data class RestoredPlaylistInput(
    val oldId: Long,
    val name: String,
    val trackIds: List<Long>,
    val playbackOrderIds: List<Long>,
    val currentTrackId: Long?,
    val lastPositionMs: Long,
    val isShuffled: Boolean,
    val hasStarted: Boolean,
    val coverUri: String? = null
)

data class RestoreReport(
    val settingsRestored: Boolean,
    val pinnedCount: Int,
    val favoritesCount: Int,
    val playlistsCount: Int,
    val playlistProgressCount: Int,
    val missingSongsCount: Int
)

object BackupRestoreManager {

    private const val BACKUP_VERSION = 3
    private const val ENTRY_JSON = "backup.json"
    private const val MAX_JSON_BYTES = 32 * 1024 * 1024
    private const val MAX_IMAGE_BYTES = 16L * 1024 * 1024
    private const val ENTRY_AVATAR = "avatar.jpg"
    private const val ENTRY_BANNER = "banner.jpg"
    private const val ENTRY_COVER_PREFIX = "playlist_covers/"
    private val COVER_ENTRY_REGEX = Regex("playlist_covers/\\d{1,6}")
    private const val EQ_PREFS_NAME = "equalizer_settings"
    private const val REPLAY_GAIN_PREFS_NAME = "replay_gain"
    private const val SESSION_PREFS_NAME = "player_last_session"
    private val SEARCH_HISTORY_KEYS = setOf("search_history", "search_history_entries")
    private const val ENTRY_ARTIST_PREFIX = "artist_photos/"
    private val ARTIST_ENTRY_REGEX = Regex("artist_photos/\\d{1,6}")

    // Harus sama dengan PREFS_NAME dan KEY_DAC_VOLUME_PREFIX di MusicPlaybackService.
    private const val DAC_PREFS_NAME = "player_settings"
    private const val DAC_VOLUME_PREFIX = "dac_vol_"
    private val DAC_ID_REGEX = Regex("[0-9a-f]{4}_[0-9a-f]{4}")

    fun defaultFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "yaamp-$stamp.zip"
    }

    suspend fun exportToUri(
        context: Context,
        targetUri: Uri,
        appSettings: AppSettings,
        playlistDao: PlaylistDao,
        allSongs: List<Song>,
        songsById: Map<Long, Song>,
        categories: Set<BackupCategory>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val playlists = playlistDao.getAllPlaylistsSnapshot()
            val playlistsById = playlists.associateBy { it.id }

            val withProfile = BackupCategory.PROFILE in categories
            val avatarBytes = appSettings.userAvatarUri?.takeIf { withProfile }?.let {
                compressImageUriToJpeg(context, it, maxDimension = 512, quality = 88)
            }
            val bannerBytes = appSettings.userBannerUri?.takeIf { withProfile }?.let {
                compressImageUriToJpeg(context, it, maxDimension = 1280, quality = 85)
            }

            val artistPhotos = if (BackupCategory.ARTISTS in categories) {
                FlavorArtistData.customPhotoFiles(context)
                    .filterValues { it.length() <= MAX_IMAGE_BYTES }
                    .entries.mapIndexed { index, (name, file) ->
                        Triple(name, "$ENTRY_ARTIST_PREFIX$index", file)
                    }
            } else {
                emptyList()
            }

            // Cover playlist pilihan pengguna: id playlist -> (nama entry, isi JPEG).
            val playlistCovers = if (BackupCategory.LIBRARY in categories) {
                playlists.mapNotNull { pl ->
                    val uri = pl.coverUri?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val bytes = compressImageUriToJpeg(context, Uri.parse(uri), maxDimension = 1024, quality = 88)
                        ?: return@mapNotNull null
                    pl.id to bytes
                }.mapIndexed { index, (id, bytes) -> id to ("$ENTRY_COVER_PREFIX$index" to bytes) }.toMap()
            } else {
                emptyMap()
            }

            val root = JSONObject().apply {
                put("version", BACKUP_VERSION)
                put("app", "adnsson.musicplayer")
                put("exportedAt", System.currentTimeMillis())
                put("categories", JSONArray(categories.map { it.name }))

                if (BackupCategory.SETTINGS in categories) {
                    put("settings", encodeSettings(appSettings))
                    put("dacVolumes", encodeDacVolumes(context))
                    put("equalizer", PrefsBackup.dump(context, EQ_PREFS_NAME))
                    put("replayGain", PrefsBackup.dump(context, REPLAY_GAIN_PREFS_NAME))
                    put("scanFilter", JSONObject().apply {
                        put("excludedFolders", JSONArray(appSettings.scanFilter.excludedFolders.toList()))
                        put("minDurationSec", appSettings.scanFilter.minDurationSec)
                    })
                    put("launcherIcon", LauncherIcon.current(context).name)
                }

                if (BackupCategory.APPEARANCE in categories) {
                    put("appearance", JSONObject().apply {
                        put("visibleHomeSections", JSONArray(appSettings.visibleHomeSections.map { it.name }))
                        put("viewPrefs", PrefsBackup.dump(context, ViewPreferences.FILE))
                        // String kosong berarti semua penyimpanan.
                        put("libraryStorage", appSettings.libraryStorage?.name.orEmpty())
                        put("activeTabs", readActiveTabs(context))
                    })
                }

                if (withProfile) {
                    put("profile", JSONObject().put("userName", appSettings.userName))
                }

                if (BackupCategory.LIBRARY in categories) {
                    put("pinnedItems", encodePinnedItems(appSettings.pinnedHomeKeys, allSongs, songsById, playlistsById))
                    put("favoriteSongs", JSONArray().apply {
                        appSettings.favoriteSongIds.forEach { favId ->
                            songsById[favId]?.let { song -> put(SongRef.fromSong(song).toJson()) }
                        }
                    })
                    put("playlists", encodePlaylists(playlists, songsById, playlistCovers.mapValues { it.value.first }))
                    put("playStats", encodePlayStats(context, songsById))
                    put("searchHistory", PrefsBackup.dump(context, PrefKeys.FILE) { it in SEARCH_HISTORY_KEYS })
                }

                if (BackupCategory.PLAYBACK in categories) {
                    put("playback", encodePlayback(context, songsById))
                }

                if (BackupCategory.ARTISTS in categories) {
                    put("artistData", FlavorArtistData.exportCaches(context).apply {
                        put("customPhotos", JSONArray().apply {
                            artistPhotos.forEach { (name, entryName, _) ->
                                put(JSONObject().put("name", name).put("entry", entryName))
                            }
                        })
                    })
                }
            }

            val rawOut = context.contentResolver.openOutputStream(targetUri)
                ?: error(context.getString(R.string.backup_error_open_output))

            ZipOutputStream(BufferedOutputStream(rawOut)).use { zip ->
                zip.putNextEntry(ZipEntry(ENTRY_JSON))
                zip.write(root.toString(2).toByteArray(Charsets.UTF_8))
                zip.closeEntry()

                if (avatarBytes != null) {
                    zip.putNextEntry(ZipEntry(ENTRY_AVATAR))
                    zip.write(avatarBytes)
                    zip.closeEntry()
                }

                if (bannerBytes != null) {
                    zip.putNextEntry(ZipEntry(ENTRY_BANNER))
                    zip.write(bannerBytes)
                    zip.closeEntry()
                }

                playlistCovers.values.forEach { (entryName, bytes) ->
                    zip.putNextEntry(ZipEntry(entryName))
                    zip.write(bytes)
                    zip.closeEntry()
                }

                artistPhotos.forEach { (_, entryName, file) ->
                    zip.putNextEntry(ZipEntry(entryName))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }

                zip.finish()
            }

            withContext(Dispatchers.Main) {
                context.showToast(R.string.backup_success_msg)
            }
        }
    }

    suspend fun restoreFromUri(
        context: Context,
        sourceUri: Uri,
        appSettings: AppSettings,
        playlistDao: PlaylistDao,
        allSongs: List<Song>,
        songsById: Map<Long, Song>,
        stopPlayback: () -> Unit
    ): Result<RestoreReport> = withContext(Dispatchers.IO) {
        runCatching {
            val rawInput = context.contentResolver.openInputStream(sourceUri)
                ?: error(context.getString(R.string.backup_error_open_input))

            val buffered = BufferedInputStream(rawInput)
            val isZip = isZipHeader(buffered)

            var rawJson: String? = null
            var restoredAvatarUri: Uri? = null
            var restoredBannerUri: Uri? = null

            // Foto artis ditampung sementara sampai backup.json selesai dibaca.
            val artistTempDir = File(context.cacheDir, "restore_artist").apply {
                deleteRecursively()
                mkdirs()
            }
            val artistTempFiles = mutableMapOf<String, File>()
            val coverBytes = mutableMapOf<String, ByteArray>()

            if (isZip) {
                ZipInputStream(buffered).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            when (entry.name) {
                                ENTRY_JSON -> {
                                    rawJson = readBounded(zip, MAX_JSON_BYTES).toString(Charsets.UTF_8)
                                }
                                ENTRY_AVATAR -> {
                                    restoredAvatarUri = saveStreamToInternalProfileFile(
                                        context = context,
                                        input = zip,
                                        prefix = "restored_avatar"
                                    )
                                }
                                ENTRY_BANNER -> {
                                    restoredBannerUri = saveStreamToInternalProfileFile(
                                        context = context,
                                        input = zip,
                                        prefix = "restored_banner"
                                    )
                                }
                            }
                            if (COVER_ENTRY_REGEX.matches(entry.name)) {
                                coverBytes[entry.name] = readBounded(zip, MAX_IMAGE_BYTES.toInt())
                            }
                            if (ARTIST_ENTRY_REGEX.matches(entry.name)) {
                                val target = File(artistTempDir, entry.name.substringAfterLast('/'))
                                val bytes = readBounded(zip, MAX_IMAGE_BYTES.toInt())
                                target.writeBytes(bytes)
                                artistTempFiles[entry.name] = target
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            } else {
                rawJson = buffered.use { readBounded(it, MAX_JSON_BYTES).toString(Charsets.UTF_8) }
            }

            val jsonText = rawJson ?: error(context.getString(R.string.backup_error_missing_data))
            val root = JSONObject(jsonText)
            val version = root.optInt("version", -1)
            require(version in 1..BACKUP_VERSION) {
                context.getString(R.string.backup_error_unsupported_version, version)
            }

            val matcher = SongMatcher(allSongs, songsById)
            var missingSongs = 0

            val playlistsArr = root.optJSONArray("playlists") ?: JSONArray()
            val playlistInputs = mutableListOf<RestoredPlaylistInput>()
            var restoredProgressCount = 0
            val namesWithCover = playlistDao.getAllPlaylistsSnapshot()
                .filter { !it.coverUri.isNullOrBlank() }
                .map { it.name.trim().lowercase() }
                .toSet()

            for (i in 0 until playlistsArr.length()) {
                val pObj = playlistsArr.optJSONObject(i) ?: continue
                val oldId = pObj.optLong("id", -1L)
                val name = pObj.optString("name", "").trim()
                if (name.isEmpty()) continue

                val tracksArr = pObj.optJSONArray("tracks") ?: JSONArray()
                val resolvedTrackIds = mutableListOf<Long>()
                for (j in 0 until tracksArr.length()) {
                    val refObj = tracksArr.optJSONObject(j) ?: continue
                    val resolved = matcher.resolve(SongRef.fromJson(refObj))
                    if (resolved != null) {
                        resolvedTrackIds.add(resolved)
                    } else {
                        missingSongs++
                    }
                }

                val progObj = pObj.optJSONObject("progress")
                val orderArr = progObj?.optJSONArray("playbackOrder") ?: JSONArray()
                val resolvedOrderIds = mutableListOf<Long>()
                for (j in 0 until orderArr.length()) {
                    val refObj = orderArr.optJSONObject(j) ?: continue
                    val resolved = matcher.resolve(SongRef.fromJson(refObj))
                    if (resolved != null) {
                        resolvedOrderIds.add(resolved)
                    }
                }

                val currentTrackRef = progObj?.optJSONObject("currentTrack")?.let { SongRef.fromJson(it) }
                val resolvedCurrentTrackId = currentTrackRef?.let { matcher.resolve(it) }
                val validOrder = resolvedOrderIds.ifEmpty { resolvedTrackIds }
                val canResume = (progObj?.optBoolean("hasStarted", false) == true) &&
                    resolvedCurrentTrackId != null &&
                    resolvedCurrentTrackId in validOrder

                if (canResume) {
                    restoredProgressCount++
                }

                playlistInputs.add(
                    RestoredPlaylistInput(
                        oldId = oldId,
                        name = name,
                        trackIds = resolvedTrackIds,
                        playbackOrderIds = if (resolvedOrderIds.isNotEmpty()) resolvedOrderIds else resolvedTrackIds,
                        currentTrackId = if (canResume) resolvedCurrentTrackId else null,
                        lastPositionMs = if (canResume) (progObj?.optLong("lastPositionMs", 0L) ?: 0L).coerceAtLeast(0L) else 0L,
                        isShuffled = progObj?.optBoolean("isShuffled", false) ?: false,
                        hasStarted = canResume,
                        coverUri = coverBytes[pObj.optString("coverEntry")]
                            ?.takeIf { name.lowercase() !in namesWithCover }
                            ?.let { saveRestoredCover(context, it, i) }
                    )
                )
            }

            val playlistIdMap = playlistDao.restorePlaylists(playlistInputs)
            val latestPlaylists = playlistDao.getAllPlaylistsSnapshot()

            // null = bagian ini tidak ada di cadangan, data yang sekarang dipertahankan.
            val favArr = root.optJSONArray("favoriteSongs") ?: JSONArray()
            val restoredFavorites = linkedSetOf<Long>()
            for (i in 0 until favArr.length()) {
                val refObj = favArr.optJSONObject(i) ?: continue
                val resolved = matcher.resolve(SongRef.fromJson(refObj))
                if (resolved != null) {
                    restoredFavorites.add(resolved)
                } else {
                    missingSongs++
                }
            }

            val pinnedArr = root.optJSONArray("pinnedItems") ?: JSONArray()
            val restoredPinnedKeys = linkedSetOf<String>()
            for (i in 0 until pinnedArr.length()) {
                val pinObj = pinnedArr.optJSONObject(i) ?: continue
                val resolvedKey = resolvePinnedKey(pinObj, allSongs, matcher, playlistIdMap, latestPlaylists)
                if (resolvedKey != null) {
                    restoredPinnedKeys.add(resolvedKey)
                }
            }

            root.optJSONObject("artistData")?.let { artistData ->
                val arr = artistData.optJSONArray("customPhotos") ?: JSONArray()
                val photos = buildMap {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val file = artistTempFiles[obj.optString("entry")] ?: continue
                        put(obj.optString("name"), file)
                    }
                }
                FlavorArtistData.restore(context, artistData, photos)
            }
            artistTempDir.deleteRecursively()

            root.optJSONObject("dacVolumes")?.let { restoreDacVolumes(context, it) }
            root.optJSONObject("equalizer")?.let { PrefsBackup.restore(context, EQ_PREFS_NAME, it) }
            root.optJSONObject("playStats")?.let { restorePlayStats(context, it, matcher) }
            root.optJSONObject("searchHistory")?.let { history ->
                PrefsBackup.restore(context, PrefKeys.FILE, history) { it in SEARCH_HISTORY_KEYS }
            }
            val appearance = root.optJSONObject("appearance")
            appearance?.optJSONObject("viewPrefs")?.let { PrefsBackup.restore(context, ViewPreferences.FILE, it) }
            root.optJSONObject("replayGain")?.let { PrefsBackup.restore(context, REPLAY_GAIN_PREFS_NAME, it) }

            val settingsObj = root.optJSONObject("settings")
            val profile = root.optJSONObject("profile")
            withContext(Dispatchers.Main) {
                appSettings.restoreFromBackup(
                    // Cadangan lama menyimpan nama dan layout Home di "settings".
                    userName = (profile ?: settingsObj)?.optString("userName")?.takeIf { it.isNotBlank() },
                    userAvatarUri = restoredAvatarUri,
                    userBannerUri = restoredBannerUri,
                    blurEffectsEnabled = settingsObj?.takeIf { it.has("blurEffectsEnabled") }?.optBoolean("blurEffectsEnabled"),
                    hiddenLibraryTabs = settingsObj?.takeIf { it.has("hiddenLibraryTabs") }?.optString("hiddenLibraryTabs"),
                    miniPlayerRootOnly = settingsObj?.takeIf { it.has("miniPlayerRootOnly") }?.optBoolean("miniPlayerRootOnly"),
                    miniPlayerSwipeEnabled = settingsObj?.takeIf { it.has("miniPlayerSwipeEnabled") }?.optBoolean("miniPlayerSwipeEnabled"),
                    nowPlayingCoverSwipeTrack = settingsObj?.takeIf { it.has("nowPlayingCoverSwipeTrack") }?.optBoolean("nowPlayingCoverSwipeTrack"),
                    usbBitPerfectEnabled = settingsObj?.takeIf { it.has("usbBitPerfectEnabled") }?.optBoolean("usbBitPerfectEnabled"),
                    visibleHomeSections = (appearance ?: settingsObj)?.optJSONArray("visibleHomeSections")?.let { arr ->
                        buildSet {
                            for (i in 0 until arr.length()) {
                                HomeSectionType.entries.find { it.name == arr.optString(i) }?.let(::add)
                            }
                        }
                    },
                    lyricSettings = settingsObj?.optJSONObject("lyricSettings")?.let { lObj ->
                        LyricSettings(
                            fontSizeSp = lObj.optDouble("fontSizeSp", 24.0).toFloat()
                                .takeIf { it.isFinite() }
                                ?.coerceIn(14f, 32f)
                                ?: 24f,
                            alignment = LyricAlignment.entries.getOrElse(
                                lObj.optInt("alignment", LyricAlignment.CENTER.ordinal)
                            ) { LyricAlignment.CENTER },
                            keepScreenOn = lObj.optBoolean("keepScreenOn", true),
                            showPlaybackControls = lObj.optBoolean("showPlaybackControls", true)
                        )
                    },
                    pinnedHomeKeys = restoredPinnedKeys.takeIf { root.has("pinnedItems") },
                    favoriteSongIds = restoredFavorites.takeIf { root.has("favoriteSongs") },
                    coverArtThemeEnabled = settingsObj?.takeIf { it.has("coverArtThemeEnabled") }?.optBoolean("coverArtThemeEnabled"),
                    sleepFinishLastSong = settingsObj?.takeIf { it.has("sleepFinishLastSong") }?.optBoolean("sleepFinishLastSong")
                )

                root.optJSONObject("scanFilter")?.let { obj ->
                    val folders = obj.optJSONArray("excludedFolders") ?: JSONArray()
                    appSettings.updateScanFilter(
                        ScanFilter(
                            excludedFolders = (0 until folders.length()).map { folders.optString(it) }.toSet(),
                            minDurationSec = obj.optInt("minDurationSec", 0).coerceAtLeast(0)
                        )
                    )
                }
                if (appearance?.has("libraryStorage") == true) {
                    val name = appearance.optString("libraryStorage")
                    appSettings.updateLibraryStorage(StorageKind.entries.find { it.name == name })
                }
                LauncherIcon.entries.find { it.name == root.optString("launcherIcon") }
                    ?.takeIf { it != LauncherIcon.current(context) }
                    ?.let { LauncherIcon.select(context, it) }
                // Antrean lama dikosongkan dulu agar tidak menimpa sesi dari cadangan.
                root.optJSONObject("playback")?.let { restorePlayback(context, it, matcher, stopPlayback) }

                context.showToast(R.string.restore_success)
            }

            appearance?.optJSONObject("activeTabs")?.let { restoreActiveTabs(context, it) }

            RestoreReport(
                settingsRestored = settingsObj != null,
                pinnedCount = restoredPinnedKeys.size,
                favoritesCount = restoredFavorites.size,
                playlistsCount = playlistInputs.size,
                playlistProgressCount = restoredProgressCount,
                missingSongsCount = missingSongs
            )
        }
    }

    /** Membaca stream sampai habis dengan batas ukuran, agar berkas ZIP/JSON abnormal tidak menghabiskan memori. */
    private fun readBounded(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            require(total <= maxBytes) { "Backup file is too large" }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun isZipHeader(input: BufferedInputStream): Boolean {
        input.mark(4)
        val b0 = input.read()
        val b1 = input.read()
        input.reset()
        return b0 == 0x50 && b1 == 0x4B // 'P', 'K'
    }

    private fun compressImageUriToJpeg(
        context: Context,
        uri: Uri,
        maxDimension: Int,
        quality: Int
    ): ByteArray? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        val origW = bounds.outWidth
        val origH = bounds.outHeight
        if (origW <= 0 || origH <= 0) return@runCatching null

        var sampleSize = 1
        while (origW / sampleSize > maxDimension * 2 || origH / sampleSize > maxDimension * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return@runCatching null

        val largest = max(decoded.width, decoded.height)
        val scaled = if (largest > maxDimension) {
            val ratio = maxDimension.toFloat() / largest.toFloat()
            val targetW = (decoded.width * ratio).toInt().coerceAtLeast(1)
            val targetH = (decoded.height * ratio).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }

        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        scaled.recycle()
        out.toByteArray()
    }.getOrNull()

    private fun saveStreamToInternalProfileFile(
        context: Context,
        input: InputStream,
        prefix: String
    ): Uri? = runCatching {
        val dir = File(context.filesDir, "profile_media").apply { mkdirs() }
        dir.listFiles()?.filter { it.name.startsWith(prefix) }?.forEach { it.delete() }

        val target = File(dir, "${prefix}_${System.currentTimeMillis()}.jpg")
        var copied = 0L
        FileOutputStream(target).use { out ->
            val buffer = ByteArray(8 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                copied += read
                if (copied > MAX_IMAGE_BYTES) {
                    target.delete()
                    return@runCatching null
                }
                out.write(buffer, 0, read)
            }
            out.flush()
        }
        Uri.fromFile(target)
    }.getOrNull()

    private fun encodeDacVolumes(context: Context): JSONObject = JSONObject().apply {
        context.getSharedPreferences(DAC_PREFS_NAME, Context.MODE_PRIVATE).all.forEach { (key, value) ->
            if (key.startsWith(DAC_VOLUME_PREFIX) && value is Int) {
                put(key.removePrefix(DAC_VOLUME_PREFIX), value)
            }
        }
    }

    private fun restoreDacVolumes(context: Context, volumes: JSONObject) {
        val editor = context.getSharedPreferences(DAC_PREFS_NAME, Context.MODE_PRIVATE).edit()
        for (id in volumes.keys()) {
            val percent = volumes.optInt(id, -1)
            if (DAC_ID_REGEX.matches(id) && percent in 0..100) {
                editor.putInt(DAC_VOLUME_PREFIX + id, percent)
            }
        }
        editor.apply()
    }

    private fun encodeSettings(s: AppSettings): JSONObject = JSONObject().apply {
        put("blurEffectsEnabled", s.blurEffectsEnabled)
        put("hiddenLibraryTabs", s.hiddenLibraryTabs.joinToString(",") { it.name })
        put("miniPlayerRootOnly", s.miniPlayerRootOnly)
        put("miniPlayerSwipeEnabled", s.miniPlayerSwipeEnabled)
        put("nowPlayingCoverSwipeTrack", s.nowPlayingCoverSwipeTrack)
        put("usbBitPerfectEnabled", s.usbBitPerfectEnabled)
        put("coverArtThemeEnabled", s.coverArtThemeEnabled)
        put("sleepFinishLastSong", s.sleepFinishLastSong)
        put("lyricSettings", JSONObject().apply {
            put("fontSizeSp", s.lyricSettings.fontSizeSp.toDouble())
            put("alignment", s.lyricSettings.alignment.ordinal)
            put("keepScreenOn", s.lyricSettings.keepScreenOn)
            put("showPlaybackControls", s.lyricSettings.showPlaybackControls)
        })
    }

    private fun encodePinnedItems(
        pinnedKeys: Set<String>,
        allSongs: List<Song>,
        songsById: Map<Long, Song>,
        playlistsById: Map<Long, PlaylistEntity>
    ): JSONArray = JSONArray().apply {
        pinnedKeys.forEach { key ->
            when {
                key.startsWith(HomePinKey.SONG) -> {
                    val id = key.removePrefix(HomePinKey.SONG).toLongOrNull() ?: return@forEach
                    val song = songsById[id] ?: return@forEach
                    put(JSONObject().apply {
                        put("type", "SONG")
                        put("key", key)
                        put("song", SongRef.fromSong(song).toJson())
                    })
                }
                key.startsWith(HomePinKey.ALBUM) -> {
                    val albumId = key.removePrefix(HomePinKey.ALBUM).toLongOrNull() ?: return@forEach
                    val sample = allSongs.firstOrNull { it.albumId == albumId } ?: return@forEach
                    put(JSONObject().apply {
                        put("type", "ALBUM")
                        put("key", key)
                        put("albumId", albumId)
                        put("albumTitle", sample.album)
                        put("albumArtist", sample.artist)
                    })
                }
                key.startsWith(HomePinKey.ARTIST) -> {
                    val artistName = key.removePrefix(HomePinKey.ARTIST)
                    put(JSONObject().apply {
                        put("type", "ARTIST")
                        put("key", key)
                        put("artistName", artistName)
                    })
                }
                key.startsWith(HomePinKey.PLAYLIST) -> {
                    val plId = key.removePrefix(HomePinKey.PLAYLIST).toLongOrNull() ?: return@forEach
                    val pl = playlistsById[plId] ?: return@forEach
                    put(JSONObject().apply {
                        put("type", "PLAYLIST")
                        put("key", key)
                        put("playlistId", plId)
                        put("playlistName", pl.name)
                    })
                }
            }
        }
    }

    private fun encodePlaylists(
        playlists: List<PlaylistEntity>,
        songsById: Map<Long, Song>,
        coverEntries: Map<Long, String>
    ): JSONArray = JSONArray().apply {
        playlists.forEach { pl ->
            put(JSONObject().apply {
                put("id", pl.id)
                put("name", pl.name)
                coverEntries[pl.id]?.let { put("coverEntry", it) }
                put("tracks", JSONArray().apply {
                    pl.trackIds.forEach { id ->
                        songsById[id]?.let { put(SongRef.fromSong(it).toJson()) }
                    }
                })
                put("progress", JSONObject().apply {
                    put("playbackOrder", JSONArray().apply {
                        pl.playbackOrderIds.forEach { id ->
                            songsById[id]?.let { put(SongRef.fromSong(it).toJson()) }
                        }
                    })
                    pl.currentTrackId?.let { curId ->
                        songsById[curId]?.let { put("currentTrack", SongRef.fromSong(it).toJson()) }
                    }
                    put("lastPositionMs", pl.lastPositionMs)
                    put("isShuffled", pl.isShuffled)
                    put("hasStarted", pl.hasStarted)
                })
            })
        }
    }

    private fun encodePlayStats(context: Context, songsById: Map<Long, Song>): JSONObject {
        val prefs = context.getSharedPreferences(PLAY_COUNT_PREFS, Context.MODE_PRIVATE)
        val counts = JSONArray()
        prefs.all.forEach { (key, value) ->
            val song = key.toLongOrNull()?.let { songsById[it] } ?: return@forEach
            if (value is Int) counts.put(SongRef.fromSong(song).toJson().put("count", value))
        }
        val history = JSONArray()
        prefs.getString(KEY_RECENT_HISTORY, "").orEmpty().split(',')
            .mapNotNull { id -> id.toLongOrNull()?.let { songsById[it] } }
            .forEach { history.put(SongRef.fromSong(it).toJson()) }
        return JSONObject().put("counts", counts).put("history", history)
    }

    private fun restorePlayStats(context: Context, stats: JSONObject, matcher: SongMatcher) {
        val prefs = context.getSharedPreferences(PLAY_COUNT_PREFS, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        val counts = stats.optJSONArray("counts") ?: JSONArray()
        for (i in 0 until counts.length()) {
            val obj = counts.optJSONObject(i) ?: continue
            val id = matcher.resolve(SongRef.fromJson(obj))?.toString() ?: continue
            editor.putInt(id, max(prefs.getInt(id, 0), obj.optInt("count", 0)))
        }
        val history = stats.optJSONArray("history") ?: JSONArray()
        val restored = (0 until history.length()).mapNotNull { i ->
            history.optJSONObject(i)?.let { matcher.resolve(SongRef.fromJson(it)) }
        }
        val current = prefs.getString(KEY_RECENT_HISTORY, "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }
        editor.putString(KEY_RECENT_HISTORY, (restored + current).distinct().take(MAX_HISTORY).joinToString(","))
        editor.apply()
    }

    private fun encodePlayback(context: Context, songsById: Map<Long, Song>): JSONObject {
        val prefs = context.getSharedPreferences(SESSION_PREFS_NAME, Context.MODE_PRIVATE)
        fun refs(key: String) = JSONArray().apply {
            prefs.getString(key, "").orEmpty().split(',')
                .mapNotNull { id -> id.toLongOrNull()?.let { songsById[it] } }
                .forEach { put(SongRef.fromSong(it).toJson()) }
        }
        return JSONObject().apply {
            songsById[prefs.getLong(PlayerController.KEY_SONG_ID, -1L)]
                ?.let { put("currentTrack", SongRef.fromSong(it).toJson()) }
            put("queue", refs(PlayerController.KEY_QUEUE_IDS))
            put("originalQueue", refs(PlayerController.KEY_ORIGINAL_QUEUE_IDS))
            put("positionMs", prefs.getLong(PlayerController.KEY_POSITION_MS, 0L))
            put("shuffle", prefs.getBoolean(PlayerController.KEY_SHUFFLE, false))
            put("repeatMode", prefs.getInt(PlayerController.KEY_REPEAT_MODE, 0))
        }
    }

    private fun restorePlayback(context: Context, data: JSONObject, matcher: SongMatcher, stopPlayback: () -> Unit) {
        val current = data.optJSONObject("currentTrack")?.let { matcher.resolve(SongRef.fromJson(it)) } ?: return
        fun ids(key: String): String {
            val arr = data.optJSONArray(key) ?: JSONArray()
            return (0 until arr.length())
                .mapNotNull { i -> arr.optJSONObject(i)?.let { matcher.resolve(SongRef.fromJson(it)) } }
                .joinToString(",")
        }
        stopPlayback()
        context.getSharedPreferences(SESSION_PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putLong(PlayerController.KEY_SONG_ID, current)
            .putString(PlayerController.KEY_QUEUE_IDS, ids("queue"))
            .putString(PlayerController.KEY_ORIGINAL_QUEUE_IDS, ids("originalQueue"))
            .putLong(PlayerController.KEY_POSITION_MS, data.optLong("positionMs", 0L).coerceAtLeast(0L))
            .putBoolean(PlayerController.KEY_SHUFFLE, data.optBoolean("shuffle", false))
            .putInt(PlayerController.KEY_REPEAT_MODE, data.optInt("repeatMode", 0).coerceIn(0, 2))
            .apply()
    }

    private fun saveRestoredCover(context: Context, bytes: ByteArray, index: Int): String? = runCatching {
        val dir = File(context.filesDir, "playlist_covers").apply { mkdirs() }
        val target = File(dir, "playlist_restored_${System.currentTimeMillis()}_$index.jpg")
        target.writeBytes(bytes)
        Uri.fromFile(target).toString()
    }.getOrNull()

    /**
     * Pencocokan lagu cadangan ke library. Indeks judul dibangun sekali, sehingga mencocokkan ribuan lagu
     * tidak lagi O(jumlah referensi × ukuran library).
     */
    private class SongMatcher(
        allSongs: List<Song>,
        private val songsById: Map<Long, Song>
    ) {
        private val byTitle: Map<String, List<Song>> = allSongs.groupBy { it.title.trim().lowercase() }

        fun resolve(ref: SongRef): Long? {
            songsById[ref.songId]?.let { existing ->
                if (ref.title.isBlank() || existing.title.equals(ref.title, ignoreCase = true)) {
                    return existing.id
                }
            }
            if (ref.title.isBlank()) return null

            val candidates = byTitle[ref.title.trim().lowercase()].orEmpty()
            if (candidates.isEmpty()) return null

            candidates.firstOrNull {
                it.artist.equals(ref.artist, ignoreCase = true) &&
                    it.album.equals(ref.album, ignoreCase = true) &&
                    abs(it.durationMs - ref.durationMs) <= 2000L
            }?.let { return it.id }

            candidates.firstOrNull {
                it.artist.equals(ref.artist, ignoreCase = true) &&
                    abs(it.durationMs - ref.durationMs) <= 2000L
            }?.let { return it.id }

            return candidates.firstOrNull { abs(it.durationMs - ref.durationMs) <= 1500L }?.id
        }
    }

    private fun resolvePinnedKey(
        pinObj: JSONObject,
        allSongs: List<Song>,
        matcher: SongMatcher,
        playlistIdMap: Map<Long, Long>,
        latestPlaylists: List<PlaylistEntity>
    ): String? {
        return when (pinObj.optString("type")) {
            "SONG" -> {
                val ref = pinObj.optJSONObject("song")?.let { SongRef.fromJson(it) } ?: return null
                val resolvedId = matcher.resolve(ref) ?: return null
                "${HomePinKey.SONG}$resolvedId"
            }
            "ALBUM" -> {
                val oldAlbumId = pinObj.optLong("albumId", -1L)
                val albumTitle = pinObj.optString("albumTitle", "")
                val albumArtist = pinObj.optString("albumArtist", "")

                val directMatch = allSongs.firstOrNull { it.albumId == oldAlbumId }
                if (directMatch != null && (albumTitle.isBlank() || directMatch.album.equals(albumTitle, true))) {
                    return "${HomePinKey.ALBUM}${directMatch.albumId}"
                }
                val metaMatch = allSongs.firstOrNull {
                    it.album.equals(albumTitle, ignoreCase = true) &&
                        (albumArtist.isBlank() || it.artist.equals(albumArtist, ignoreCase = true))
                } ?: allSongs.firstOrNull { it.album.equals(albumTitle, ignoreCase = true) }

                metaMatch?.let { "${HomePinKey.ALBUM}${it.albumId}" }
            }
            "ARTIST" -> {
                val artistName = pinObj.optString("artistName", "")
                if (artistName.isBlank()) null else "${HomePinKey.ARTIST}$artistName"
            }
            "PLAYLIST" -> {
                val oldPlId = pinObj.optLong("playlistId", -1L)
                val plName = pinObj.optString("playlistName", "")
                val resolvedPlId = playlistIdMap[oldPlId]
                    ?: latestPlaylists.firstOrNull { it.name.equals(plName, ignoreCase = true) }?.id
                resolvedPlId?.let { "${HomePinKey.PLAYLIST}$it" }
            }
            else -> null
        }
    }
}
