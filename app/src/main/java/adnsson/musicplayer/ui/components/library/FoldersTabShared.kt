package adnsson.musicplayer.ui.components.library

import adnsson.musicplayer.data.storage.StorageKind
import adnsson.musicplayer.model.FolderGroup
import adnsson.musicplayer.model.Song
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

internal data class ExplorerDirectoryContent(
    val subFolders: List<FolderGroup>,
    val leafFolderPaths: Set<String>,
    val directSongs: List<Song>,
    val allRecursiveSongs: List<Song>,
    /** Hanya terisi di root: jalur penyimpanan ke jenisnya. */
    val storageKinds: Map<String, StorageKind> = emptyMap()
)
