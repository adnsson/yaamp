package adnsson.musicplayer.ui.components.detail

import adnsson.musicplayer.R
import adnsson.musicplayer.model.AlbumGroup
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.library.SelectionActionPillBar
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
internal fun BoxScope.ArtistSelectionBars(
    artistAlbums: List<AlbumGroup>,
    artistSongs: List<Song>,
    selectedAlbumIds: SnapshotStateList<Long>,
    selectedSongIds: SnapshotStateList<Long>,
    favoriteSongIds: Set<Long>,
    hasMiniPlayer: Boolean,
    onPlayNext: (List<Song>) -> Unit,
    onAddToQueue: (List<Song>) -> Unit,
    onToggleFavoriteSongs: ((List<Song>) -> Unit)?,
    onRequestPlaylist: (List<Song>) -> Unit,
    onRequestDelete: (List<Song>) -> Unit
) {
    val isAlbumSelectionMode = selectedAlbumIds.isNotEmpty()
    val isSelectionMode = selectedSongIds.isNotEmpty()
    AnimatedVisibility(
        visible = isAlbumSelectionMode,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = ExitTransition.None,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(bottom = if (hasMiniPlayer) 86.dp else 0.dp)
    ) {
        val selectedAlbums = artistAlbums.filter { selectedAlbumIds.contains(it.id) }
        val selectedAlbumSongs = selectedAlbums.flatMap { it.songs }
        SelectionActionPillBar(
            selectedCount = selectedAlbums.size,
            totalCount = artistAlbums.size,
            onSelectAll = {
                selectedAlbumIds.clear()
                selectedAlbumIds.addAll(artistAlbums.map { it.id })
            },
            onClearSelection = { selectedAlbumIds.clear() },
            onPlayNext = {
                onPlayNext(selectedAlbumSongs)
                selectedAlbumIds.clear()
            },
            onAddToQueue = {
                onAddToQueue(selectedAlbumSongs)
                selectedAlbumIds.clear()
            },
            onAddToPlaylist = { onRequestPlaylist(selectedAlbumSongs) },
            onDelete = { onRequestDelete(selectedAlbumSongs) }
        )
    }

    AnimatedVisibility(
        visible = isSelectionMode,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = ExitTransition.None,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(bottom = if (hasMiniPlayer) 86.dp else 0.dp)
    ) {
        val selectedSongs = artistSongs.filter { selectedSongIds.contains(it.id) }
        val allSelectedFavorite = selectedSongs.isNotEmpty() && selectedSongs.all { favoriteSongIds.contains(it.id) }
        SelectionActionPillBar(
            selectedCount = selectedSongs.size,
            totalCount = artistSongs.size,
            onSelectAll = {
                selectedSongIds.clear()
                selectedSongIds.addAll(artistSongs.map { it.id })
            },
            onClearSelection = { selectedSongIds.clear() },
            onPlayNext = {
                onPlayNext(selectedSongs)
                selectedSongIds.clear()
            },
            onAddToQueue = {
                onAddToQueue(selectedSongs)
                selectedSongIds.clear()
            },
            onAddToPlaylist = { onRequestPlaylist(selectedSongs) },
            onFavorite = onToggleFavoriteSongs?.let { toggle ->
                {
                    toggle(selectedSongs)
                    selectedSongIds.clear()
                }
            },
            favoriteLabel = if (allSelectedFavorite) {
                stringResource(R.string.remove_from_favorites_action)
            } else {
                stringResource(R.string.add_to_favorites_action)
            },
            onDelete = { onRequestDelete(selectedSongs) }
        )
    }
}
