package adnsson.musicplayer.ui.components.library

import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.library.ExplorerDirectoryContent
import adnsson.musicplayer.ui.components.library.SelectionActionPillBar
import adnsson.musicplayer.ui.components.library.SelectionReveal
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier

@Composable
internal fun FoldersSelectionBar(
    visible: Boolean,
    directoryContent: ExplorerDirectoryContent,
    selectedFolderPaths: SnapshotStateList<String>,
    selectedSongIds: SnapshotStateList<Long>,
    onPlayNext: (List<Song>) -> Unit,
    onAddToQueue: (List<Song>) -> Unit,
    onAddToPlaylist: (List<Song>) -> Unit,
    onDelete: (List<Song>) -> Unit,
    modifier: Modifier = Modifier
) {
    SelectionReveal(
        visible = visible,
        modifier = modifier
    ) {
        val selectedFolders = directoryContent.subFolders.filter { selectedFolderPaths.contains(it.path) }
        val selectedDirectSongs = directoryContent.directSongs.filter { selectedSongIds.contains(it.id) }
        val selectedSongs = (selectedFolders.flatMap { it.songs } + selectedDirectSongs).distinctBy { it.id }

        val totalItemsCount = directoryContent.subFolders.size + directoryContent.directSongs.size
        val selectedItemsCount = selectedFolders.size + selectedDirectSongs.size

        SelectionActionPillBar(
            selectedCount = selectedItemsCount,
            totalCount = totalItemsCount,
            onSelectAll = {
                selectedFolderPaths.clear()
                selectedFolderPaths.addAll(directoryContent.subFolders.map { it.path })
                selectedSongIds.clear()
                selectedSongIds.addAll(directoryContent.directSongs.map { it.id })
            },
            onClearSelection = {
                selectedFolderPaths.clear()
                selectedSongIds.clear()
            },
            onPlayNext = {
                onPlayNext(selectedSongs)
                selectedFolderPaths.clear()
                selectedSongIds.clear()
            },
            onAddToQueue = {
                onAddToQueue(selectedSongs)
                selectedFolderPaths.clear()
                selectedSongIds.clear()
            },
            onAddToPlaylist = {
                onAddToPlaylist(selectedSongs)
            },
            onDelete = {
                onDelete(selectedSongs)
            }
        )
    }
}
