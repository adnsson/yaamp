package adnsson.musicplayer.ui.components.dialog

import adnsson.musicplayer.model.Song
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.vector.ImageVector

internal enum class AddSongBrowseCategory(val icon: ImageVector) {
    SONGS(Icons.Rounded.MusicNote),
    FOLDER(Icons.Rounded.Folder),
    ARTIST(Icons.Rounded.Person),
    ALBUM(Icons.Rounded.Album),
    GENRE(Icons.Rounded.Category),
    YEAR(Icons.Rounded.DateRange)
}

internal data class SongBrowserGroup(
    val key: String,
    val title: String,
    val subtitle: String,
    val coverUri: Any?,
    val songs: List<Song>,
    val searchText: String
)
