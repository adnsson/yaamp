package adnsson.musicplayer.model

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*

enum class HomePinnedItemType {
    SONG,
    ALBUM,
    ARTIST,
    FOLDER,
    PLAYLIST
}

@Immutable
data class HomePinnedFavoriteItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val coverUri: Uri? = null,
    val type: HomePinnedItemType,
    val isPinned: Boolean = false,
    val isFavorite: Boolean = false,
    val songs: List<Song> = emptyList(),
    val albumGroup: AlbumGroup? = null,
    val folderGroup: FolderGroup? = null,
    val playlistEntity: PlaylistEntity? = null
)

@Immutable
data class LocalMix(
    val id: String,
    val title: String,
    val subtitle: String,
    val songs: List<Song>,
    val coverUris: List<Uri>
)

@Immutable
data class HomeSongCollection(
    val title: String,
    val subtitle: String,
    val songs: List<Song>,
    val coverUris: List<Uri> = emptyList()
)

@Immutable
data class TopArtistItem(
    val name: String,
    val songs: List<Song>,
    val totalPlays: Int
)

@Immutable
data class TopAlbumItem(
    val album: AlbumGroup,
    val totalPlays: Int
)

@Immutable
data class HomeTopLists(
    val artists: List<TopArtistItem>,
    val albums: List<TopAlbumItem>
) {
    companion object {
        val Empty = HomeTopLists(emptyList(), emptyList())
    }
}
