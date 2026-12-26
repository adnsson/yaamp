package adnsson.musicplayer.data.search

import adnsson.musicplayer.model.AlbumGroup
import adnsson.musicplayer.model.ArtistGroup
import adnsson.musicplayer.model.FolderGroup
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.SearchHistoryEntry
import adnsson.musicplayer.model.SearchHistoryItemType
import adnsson.musicplayer.model.Song
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

internal const val HOME_SEARCH_SECTION_LIMIT = 8

internal data class HistoryCategorySection(
    val type: SearchHistoryItemType,
    @StringRes val titleRes: Int,
    val entries: List<SearchHistoryEntry>
)

internal data class HomeSearchBuckets(
    val songs: List<Song>,
    val artists: List<ArtistGroup>,
    val albums: List<AlbumGroup>,
    val folders: List<FolderGroup>,
    val playlists: List<PlaylistEntity>
) {
    val isEmpty: Boolean
    get() = songs.isEmpty() && artists.isEmpty() && albums.isEmpty() &&
        folders.isEmpty() && playlists.isEmpty()
}
