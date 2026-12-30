package adnsson.musicplayer.model

import android.content.ContentUris
import android.net.Uri
import adnsson.musicplayer.util.splitArtistNames

enum class RootTab { HOME, LIBRARY, SETTINGS }
enum class LibraryTab { SONGS, ARTISTS, ALBUMS, PLAYLISTS, FOLDERS, GENRES, YEARS, SEARCH }
enum class MainTab { HOME, SONGS, ARTISTS, ALBUMS, FOLDERS, PLAYLISTS }
enum class SearchFilter { ALL, SONGS, ARTISTS, ALBUMS, FOLDERS, PLAYLISTS }
enum class SongSortOption { TITLE, ALBUM, DURATION, DATE_ADDED }
enum class ArtistSortOption { NAME, SONG_COUNT, DATE_ADDED }
enum class AlbumSortOption { TITLE, ARTIST, YEAR, DATE_ADDED }
enum class FolderSortOption { NAME, SONG_COUNT, DATE_ADDED }
enum class CategorySortOption { NAME }
enum class LyricAlignment { LEFT, CENTER, RIGHT }

data class LyricSettings(
    val fontSizeSp: Float = 24f,
    val alignment: LyricAlignment = LyricAlignment.CENTER,
    val keepScreenOn: Boolean = true,
    val showPlaybackControls: Boolean = true
)

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val albumArtist: String = "",
    val album: String,
    val albumId: Long,
    val trackNumber: Int = 0,
    val discNumber: Int = 0,
    val composer: String = "",
    val bitrate: Int = 0,
    val durationMs: Long,
    val sizeBytes: Long,
    val mimeType: String,
    val formatLabel: String,
    val genre: String = "",
    val year: Int = 0,
    val dateAddedSeconds: Long = 0L,
    val uri: Uri,
    val filePath: String,
    val albumArtUri: Uri = albumArtUriFor(albumId, filePath)
) {
    // Di luar constructor supaya ikut dihitung ulang saat copy(artist = ...).
    val artistNames: List<String> =
        splitArtistNames(artist).ifEmpty { listOf(artist.ifBlank { "Unknown Artist" }) }
}

/** WMA memakai cover per file (parameter "file"), karena albumId-nya bisa dipakai bersama lagu lain. */
fun hasOwnArtwork(filePath: String): Boolean = filePath.endsWith(".wma", ignoreCase = true)

fun albumArtUriFor(albumId: Long, filePath: String): Uri {
    val uri = ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId)
    return if (hasOwnArtwork(filePath)) uri.buildUpon().appendQueryParameter("file", filePath).build() else uri
}

data class ArtistGroup(
    val name: String,
    val albumCount: Int,
    val songCount: Int,
    val coverUri: Uri?,
    val songs: List<Song>
)

data class AlbumGroup(
    val id: Long,
    val title: String,
    val artist: String,
    val year: Int,
    val coverUri: Uri?,
    val songs: List<Song>
)

data class FolderGroup(
    val path: String,
    val name: String,
    val songCount: Int,
    val coverUri: Uri?,
    val songs: List<Song>
)

/** Kelompok lagu untuk tab Genre dan Tahun. */
data class CategoryBucket(
    val key: String,
    val label: String,
    val songs: List<Song>,
    val isUnknown: Boolean = false
)

data class PlaylistEntity(
    val id: Long = 0L,
    val name: String,
    val trackIds: List<Long>,
    val playbackOrderIds: List<Long> = emptyList(),
    val currentTrackId: Long? = null,
    val lastPositionMs: Long = 0L,
    val isShuffled: Boolean = false,
    val hasStarted: Boolean = false,
    val coverUri: String? = null
)


enum class SearchHistoryItemType { SONG, ARTIST, ALBUM, FOLDER, PLAYLIST }

data class SearchHistoryEntry(
    val query: String,
    val title: String,
    val subtitle: String,
    val coverUri: String? = null,
    val type: SearchHistoryItemType = SearchHistoryItemType.SONG
)
