package adnsson.musicplayer.state

import adnsson.musicplayer.model.ScanFilter
import adnsson.musicplayer.R
import adnsson.musicplayer.data.library.buildGenreBuckets
import adnsson.musicplayer.data.library.buildYearBuckets
import adnsson.musicplayer.model.CategoryBucket
import adnsson.musicplayer.model.CategorySortOption
import adnsson.musicplayer.model.SongFilter
import adnsson.musicplayer.util.albumSortComparator
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import adnsson.musicplayer.data.artwork.ArtworkResolver
import adnsson.musicplayer.data.prefs.ViewPreferences
import adnsson.musicplayer.data.repository.AudioRepository
import adnsson.musicplayer.data.search.searchAlbums
import adnsson.musicplayer.data.search.searchArtists
import adnsson.musicplayer.data.search.searchFolders
import adnsson.musicplayer.data.search.searchPlaylists
import adnsson.musicplayer.data.search.searchSongs
import adnsson.musicplayer.model.AlbumGroup
import adnsson.musicplayer.model.AlbumSortOption
import adnsson.musicplayer.model.ArtistGroup
import adnsson.musicplayer.model.ArtistSortOption
import adnsson.musicplayer.model.FolderGroup
import adnsson.musicplayer.model.FolderSortOption
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.SearchFilter
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.model.SongSortOption
import adnsson.musicplayer.util.NaturalTitleComparator
import android.net.Uri
import androidx.compose.runtime.*
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val FALLBACK_FOLDER_PATH = "Internal Storage"

private fun albumGroupKey(song: Song): String =
    if (song.albumId > 0L) {
        "id:${song.albumId}"
    } else {
        val parent = song.filePath.takeIf { it.isNotBlank() }?.let { File(it).parentFile?.absolutePath }
        "path:${parent ?: song.album}|${song.albumArtist.ifBlank { song.artist }}"
    }

private fun folderGroupKey(song: Song): String {
    if (song.filePath.isBlank()) return FALLBACK_FOLDER_PATH
    val file = File(song.filePath)
    val parent = file.parentFile ?: return FALLBACK_FOLDER_PATH
    return runCatching { parent.canonicalPath }.getOrElse { parent.absolutePath }
}

private fun normalizePathKey(rawPath: String): String {
    if (rawPath.isBlank()) return ""
    val file = File(rawPath)
    val resolved = runCatching { file.canonicalPath }.getOrElse { file.absolutePath }
    return resolved.lowercase(Locale.ROOT)
}

@Stable
class MusicLibrary(
    private val repository: AudioRepository,
    private val scanFilter: () -> ScanFilter = { ScanFilter() }
) {
    /** Semua folder berisi lagu (termasuk yang dikecualikan) beserta jumlah lagunya. */
    var scannedFolders: Map<String, Int> by mutableStateOf(emptyMap())
        private set

    private var appliedFilter: ScanFilter? = null

    private fun applyScanFilter(songs: List<Song>): List<Song> {
        val filter = scanFilter()
        appliedFilter = filter
        scannedFolders = songs.mapNotNull { File(it.filePath).parent }.groupingBy { it }.eachCount()
        return songs.filter(filter::allows)
    }

    /** Muat ulang hanya bila filter berbeda dari yang terakhir dipakai. */
    suspend fun onScanFilterChanged() {
        val applied = appliedFilter ?: return
        if (applied == scanFilter()) return
        reloadMutex.withLock { lastStamp = null }
        reload()
    }

    var allSongs: List<Song> by mutableStateOf(emptyList())
        private set

    var artworkRevision: Long by mutableLongStateOf(0L)
        private set

    var hasLoaded: Boolean by mutableStateOf(false)
        private set

    private val reloadMutex = Mutex()
    private var lastStamp: String? = null

    /** Naik setiap kali daftar lagu dimuat, sebagai pemicu pengisian tahun di background. */
    var yearFillRequest: Int by mutableStateOf(0)
        private set

    suspend fun fillMissingYears() {
        repository.readMissingYears(allSongs) { years ->
            reloadMutex.withLock {
                allSongs = allSongs.map { song ->
                    val year = years[song.id]
                    if (year != null && song.year <= 0) song.copy(year = year) else song
                }
            }
        }
    }

    /**
     * Tag hasil edit yang dibaca langsung dari file. Dipakai di atas data MediaStore sampai MediaStore
     * selesai memindai dan nilainya sama, sehingga daftar tidak "kembali" ke data lama di sela-selanya.
     * Disimpan dengan kunci ID dan path file agar tetap cocok bila ID MediaStore berubah saat rename.
     */
    private val tagOverridesById = java.util.concurrent.ConcurrentHashMap<Long, Song>()
    private val tagOverridesByPath = java.util.concurrent.ConcurrentHashMap<String, Song>()

    private fun Song.sameTags(o: Song) =
        title == o.title && artist == o.artist && album == o.album && albumArtist == o.albumArtist &&
            genre == o.genre && year == o.year && trackNumber == o.trackNumber &&
            discNumber == o.discNumber && composer == o.composer

    private fun Song.withTagsOf(o: Song) = copy(
        title = o.title, artist = o.artist, album = o.album, albumArtist = o.albumArtist,
        genre = o.genre, year = o.year, trackNumber = o.trackNumber,
        discNumber = o.discNumber, composer = o.composer
    )

    private fun applyOverrides(songs: List<Song>): List<Song> {
        if (tagOverridesById.isEmpty() && tagOverridesByPath.isEmpty()) return songs
        return songs.map { s ->
            val pathKey = normalizePathKey(s.filePath)
            val o = tagOverridesById[s.id]
                ?: pathKey.takeIf { it.isNotBlank() }?.let { tagOverridesByPath[it] }
                ?: return@map s
            if (s.sameTags(o)) {
                tagOverridesById.remove(s.id)
                tagOverridesById.remove(o.id)
                if (pathKey.isNotBlank()) tagOverridesByPath.remove(pathKey)
                val oPathKey = normalizePathKey(o.filePath)
                if (oPathKey.isNotBlank()) tagOverridesByPath.remove(oPathKey)
                s
            } else {
                s.withTagsOf(o)
            }
        }
    }

    /**
     * Memuat ulang library. Tanpa [forceRescan], pemuatan dilewati bila MediaStore tidak berubah
     * sejak muat terakhir; dengan [forceRescan], snapshot dibuang dan library dipindai ulang
     * tanpa menghapus cache metadata per-file agar refresh lebih cepat.
     */
    suspend fun reload(forceRescan: Boolean = false) = reloadMutex.withLock {
        if (forceRescan) {
            lastStamp = null
            repository.invalidateLibrarySnapshotOnly()
        }
        // Stempel diambil sebelum memuat: perubahan yang terjadi saat memuat akan terdeteksi di muat berikutnya.
        val stamp = repository.libraryStamp()
        if (!forceRescan && stamp != null && stamp == lastStamp && allSongs.isNotEmpty()) return@withLock

        // Muat pertama: tampilkan snapshot terakhir dulu (beserta override tag), baru pindai ulang bila sudah basi.
        if (!forceRescan && allSongs.isEmpty()) {
            repository.loadCachedSongs()?.let { (cached, isCurrent) ->
                val resolvedCached = applyScanFilter(applyOverrides(cached))
                allSongs = resolvedCached
                withContext(Dispatchers.Default) { ArtworkResolver.updateIndex(resolvedCached) }
                if (isCurrent) {
                    lastStamp = stamp
                    hasLoaded = true
                    yearFillRequest++
                    return@withLock
                }
            }
        }

        val songs = applyScanFilter(applyOverrides(repository.loadAllSongs(forceRescan)))
        lastStamp = stamp
        // Hindari recomposition dan penghitungan ulang grouping/sorting bila isinya identik.
        if (songs != allSongs || forceRescan) {
            allSongs = songs
            // Indeks lagu wakil per album untuk cadangan pemuatan cover.
            withContext(Dispatchers.Default) { ArtworkResolver.updateIndex(songs) }
        }
        hasLoaded = true
        yearFillRequest++
    }

    /** SD card/OTG dipasang atau dicabut: versi MediaStore belum tentu berubah, jadi pindai ulang dipaksa. */
    suspend fun onStorageChanged() {
        reloadMutex.withLock {
            lastStamp = null
            repository.invalidateLibrarySnapshotOnly()
        }
        reload()
    }

    suspend fun onTagsSaved(editedSongs: List<Song>) {
        if (editedSongs.isEmpty()) return
        ArtworkResolver.markEdited(editedSongs.map { it.albumId }.filter { it > 0L }.distinct())

        val refreshed = withContext(Dispatchers.IO) {
            editedSongs.associate { it.id to repository.refreshSongFromTags(it) }
        }
        tagOverridesById.putAll(refreshed)
        refreshed.values.forEach { song ->
            val key = normalizePathKey(song.filePath)
            if (key.isNotBlank()) tagOverridesByPath[key] = song
        }
        reloadMutex.withLock {
            allSongs = allSongs.map { cur ->
                val key = normalizePathKey(cur.filePath)
                val updated = refreshed[cur.id]
                    ?: key.takeIf { it.isNotBlank() }?.let { tagOverridesByPath[it] }
                updated?.let { cur.withTagsOf(it) } ?: cur
            }
        }
        val current = allSongs
        withContext(Dispatchers.Default) { ArtworkResolver.updateIndex(current) }
        artworkRevision = System.currentTimeMillis()

        reload()
        ArtworkResolver.markEdited(
            allSongs.filter { it.id in refreshed.keys }.map { it.albumId }.filter { it > 0L }.distinct()
        )
        artworkRevision = System.currentTimeMillis()
    }
}

@Stable
class SortState<T : Enum<T>>(
    initial: T,
    private val values: Array<T>,
    private val prefsKey: String? = null,
    private val prefs: ViewPreferences? = null,
    private val defaultAscending: (T) -> Boolean
) {
    private val savedOption: T =
        if (prefs != null && prefsKey != null) prefs.getEnum(prefsKey, initial, values) else initial

    var option by mutableStateOf(savedOption)
        private set
    var ascending by mutableStateOf(
        if (prefs != null && prefsKey != null) {
            prefs.getBoolean("${prefsKey}_asc", defaultAscending(savedOption))
        } else {
            true
        }
    )
        private set

    /** Memilih opsi yang sama membalik arah; opsi baru memakai arah bawaannya. */
    fun select(newOption: T) {
        if (option == newOption) {
            ascending = !ascending
        } else {
            option = newOption
            ascending = defaultAscending(newOption)
        }
        if (prefs != null && prefsKey != null) {
            prefs.putEnum(prefsKey, option)
            prefs.putBoolean("${prefsKey}_asc", ascending)
        }
    }
}

@Stable
class LibrarySorting(prefs: ViewPreferences? = null) {
    val songs = SortState(
        SongSortOption.TITLE, SongSortOption.entries.toTypedArray(), "sort_songs", prefs
    ) { it != SongSortOption.DATE_ADDED }
    val artists = SortState(
        ArtistSortOption.NAME, ArtistSortOption.entries.toTypedArray(), "sort_artists", prefs
    ) { it != ArtistSortOption.SONG_COUNT && it != ArtistSortOption.DATE_ADDED }
    val albums = SortState(
        AlbumSortOption.TITLE, AlbumSortOption.entries.toTypedArray(), "sort_albums", prefs
    ) { it != AlbumSortOption.YEAR && it != AlbumSortOption.DATE_ADDED }
    val folders = SortState(
        FolderSortOption.NAME, FolderSortOption.entries.toTypedArray(), "sort_folders", prefs
    ) { it != FolderSortOption.SONG_COUNT && it != FolderSortOption.DATE_ADDED }
    val genres = SortState(
        CategorySortOption.NAME, CategorySortOption.entries.toTypedArray(), "sort_genres", prefs
    ) { true }
    val years = SortState(
        CategorySortOption.NAME, CategorySortOption.entries.toTypedArray(), "sort_years", prefs
    ) { false }
    var songFilter by mutableStateOf(SongFilter())
}

@Immutable
class LibraryLists(
    val songs: List<Song>,
    val artists: List<ArtistGroup>,
    val albums: List<AlbumGroup>,
    val folders: List<FolderGroup>,
    val genres: List<CategoryBucket>,
    val years: List<CategoryBucket>
)

@Immutable
class SearchResults(
    val songs: List<Song>,
    val artists: List<ArtistGroup>,
    val albums: List<AlbumGroup>,
    val folders: List<FolderGroup>,
    val playlists: List<PlaylistEntity>
)

fun buildArtistGroup(
    name: String,
    songs: List<Song>,
    coverUri: Uri? = songs.firstOrNull()?.albumArtUri
): ArtistGroup = ArtistGroup(
    name = name,
    albumCount = songs.map(::albumGroupKey).distinct().size,
    songCount = songs.size,
    coverUri = coverUri,
    songs = songs
)

private fun <T, R : Comparable<R>> List<T>.sortedByDirection(ascending: Boolean, selector: (T) -> R): List<T> =
    if (ascending) sortedBy(selector) else sortedByDescending(selector)

/**
 * Urutan judul "natural": mengabaikan huruf besar/kecil dan aksen, memperlakukan angka sebagai bilangan
 * ("Track 2" sebelum "Track 10"), dan selaras dengan pengelompokan huruf di daftar.
 */
private fun <T> List<T>.sortedByTitle(ascending: Boolean, selector: (T) -> String): List<T> {
    val comparator = Comparator<T> { a, b -> NaturalTitleComparator.compare(selector(a), selector(b)) }
    return sortedWith(if (ascending) comparator else comparator.reversed())
}

private val List<Song>.latestDateAdded: Long
    get() = maxOfOrNull { it.dateAddedSeconds } ?: 0L

@Composable
fun rememberLibraryLists(allSongs: List<Song>, sorting: LibrarySorting): LibraryLists {
    val songOption = sorting.songs.option
    val songAscending = sorting.songs.ascending
    val sortedSongs by produceState(initialValue = emptyList<Song>(), allSongs, songOption, songAscending) {
        value = withContext(Dispatchers.Default) {
            when (songOption) {
                SongSortOption.TITLE -> allSongs.sortedByTitle(songAscending) { it.title }
                SongSortOption.ALBUM -> allSongs.sortedWith(albumSortComparator(songAscending))
                SongSortOption.DURATION -> allSongs.sortedByDirection(songAscending) { it.durationMs }
                SongSortOption.DATE_ADDED -> allSongs.sortedByDirection(songAscending) { it.dateAddedSeconds }
            }
        }
    }

    val artistOption = sorting.artists.option
    val artistAscending = sorting.artists.ascending
    val sortedArtists by produceState(initialValue = emptyList<ArtistGroup>(), allSongs, artistOption, artistAscending) {
        value = withContext(Dispatchers.Default) {
            val grouped = allSongs
                .flatMap { song -> song.artistNames.map { artistName -> artistName to song } }
                .groupBy({ it.first }, { it.second })
                .map { (artistName, songs) -> buildArtistGroup(artistName, songs.distinctBy { it.id }) }
            when (artistOption) {
                ArtistSortOption.NAME -> grouped.sortedByTitle(artistAscending) { it.name }
                ArtistSortOption.SONG_COUNT -> grouped.sortedByDirection(artistAscending) { it.songCount }
                ArtistSortOption.DATE_ADDED -> grouped.sortedByDirection(artistAscending) { it.songs.latestDateAdded }
            }
        }
    }

    val albumOption = sorting.albums.option
    val albumAscending = sorting.albums.ascending
    val sortedAlbums by produceState(initialValue = emptyList<AlbumGroup>(), allSongs, albumOption, albumAscending) {
        value = withContext(Dispatchers.Default) {
            val grouped = allSongs.groupBy(::albumGroupKey).map { (_, songs) ->
                val first = songs.first()
                AlbumGroup(
                    id = first.albumId,
                    title = first.album,
                    artist = first.albumArtist.ifBlank { first.artist },
                    year = first.year,
                    coverUri = first.albumArtUri,
                    songs = songs
                )
            }
            when (albumOption) {
                AlbumSortOption.TITLE -> grouped.sortedByTitle(albumAscending) { it.title }
                AlbumSortOption.ARTIST -> grouped.sortedByTitle(albumAscending) { it.artist }
                AlbumSortOption.YEAR -> grouped.sortedByDirection(albumAscending) { it.year }
                AlbumSortOption.DATE_ADDED -> grouped.sortedByDirection(albumAscending) { it.songs.latestDateAdded }
            }
        }
    }

    val folderOption = sorting.folders.option
    val folderAscending = sorting.folders.ascending
    val sortedFolders by produceState(initialValue = emptyList<FolderGroup>(), allSongs, folderOption, folderAscending) {
        value = withContext(Dispatchers.Default) {
            val grouped = allSongs.groupBy(::folderGroupKey)
                .map { (path, songs) ->
                    FolderGroup(
                        path = path,
                        name = File(path).name.ifBlank { path },
                        songCount = songs.size,
                        coverUri = songs.firstOrNull()?.albumArtUri,
                        songs = songs
                    )
                }
            when (folderOption) {
                FolderSortOption.NAME -> grouped.sortedByTitle(folderAscending) { it.name }
                FolderSortOption.SONG_COUNT -> grouped.sortedByDirection(folderAscending) { it.songCount }
                FolderSortOption.DATE_ADDED -> grouped.sortedByDirection(folderAscending) { it.songs.latestDateAdded }
            }
        }
    }

    val unknownLabel = stringResource(R.string.bucket_unknown)
    val genreAscending = sorting.genres.ascending
    val genres by produceState(emptyList<CategoryBucket>(), allSongs, genreAscending, unknownLabel) {
        value = withContext(Dispatchers.Default) { buildGenreBuckets(allSongs, genreAscending, unknownLabel) }
    }
    val yearAscending = sorting.years.ascending
    val years by produceState(emptyList<CategoryBucket>(), allSongs, yearAscending, unknownLabel) {
        value = withContext(Dispatchers.Default) { buildYearBuckets(allSongs, yearAscending, unknownLabel) }
    }

    return LibraryLists(sortedSongs, sortedArtists, sortedAlbums, sortedFolders, genres, years)
}

private fun searchApplies(trimmedQuery: String, filter: SearchFilter, target: SearchFilter): Boolean =
    trimmedQuery.isNotEmpty() && (filter == SearchFilter.ALL || filter == target)

@Composable
fun rememberSearchResults(
    lists: LibraryLists,
    playlists: List<PlaylistEntity>,
    query: String,
    filter: SearchFilter
): SearchResults {
    val songResults by produceState(initialValue = emptyList<Song>(), lists.songs, query, filter) {
        value = withContext(Dispatchers.Default) {
            val q = query.trim()
            if (searchApplies(q, filter, SearchFilter.SONGS)) lists.songs.searchSongs(q) else emptyList()
        }
    }
    val artistResults by produceState(initialValue = emptyList<ArtistGroup>(), lists.artists, query, filter) {
        value = withContext(Dispatchers.Default) {
            val q = query.trim()
            if (searchApplies(q, filter, SearchFilter.ARTISTS)) lists.artists.searchArtists(q) else emptyList()
        }
    }
    val albumResults by produceState(initialValue = emptyList<AlbumGroup>(), lists.albums, query, filter) {
        value = withContext(Dispatchers.Default) {
            val q = query.trim()
            if (searchApplies(q, filter, SearchFilter.ALBUMS)) lists.albums.searchAlbums(q) else emptyList()
        }
    }
    val folderResults by produceState(initialValue = emptyList<FolderGroup>(), lists.folders, query, filter) {
        value = withContext(Dispatchers.Default) {
            val q = query.trim()
            if (searchApplies(q, filter, SearchFilter.FOLDERS)) lists.folders.searchFolders(q) else emptyList()
        }
    }
    val playlistResults = remember(playlists, query, filter) {
        val q = query.trim()
        if (searchApplies(q, filter, SearchFilter.PLAYLISTS)) playlists.searchPlaylists(q) else emptyList()
    }
    return SearchResults(songResults, artistResults, albumResults, folderResults, playlistResults)
}
