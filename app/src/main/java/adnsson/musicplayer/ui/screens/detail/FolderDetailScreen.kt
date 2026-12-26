package adnsson.musicplayer.ui.screens.detail

import adnsson.musicplayer.R
import adnsson.musicplayer.model.FolderGroup
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.model.SongSortOption
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.formatDuration
import android.net.Uri
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

private fun resolveFolderCoverUri(songs: List<Song>): Uri? {
    val songsWithArt = songs.filter { it.albumArtUri != null }
    if (songsWithArt.isEmpty()) return null

    val distinctAlbumIds = songsWithArt.map { it.albumId }.distinct()
    if (distinctAlbumIds.size == 1) {
        return songsWithArt.first().albumArtUri
    }

    return songsWithArt.maxByOrNull { it.dateAddedSeconds }?.albumArtUri
}

@Composable
fun FolderDetailScreen(
    folder: FolderGroup,
    playlists: List<PlaylistEntity>,
    allSongsMap: Map<Long, Song> = emptyMap(),
    currentSongId: Long?,
    onTogglePlayPause: (() -> Unit)? = null,
    onBack: () -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onShuffleSongs: (List<Song>) -> Unit,
    onPlayNext: (List<Song>) -> Unit,
    onAddToQueue: (List<Song>) -> Unit,
    onAddToPlaylist: (Long, List<Song>) -> Unit,
    onCreatePlaylistAndAdd: (String, List<Song>) -> Unit = { _, _ -> },
    onDeleteSongsFromDevice: (List<Song>) -> Unit,
    favoriteSongIds: Set<Long> = emptySet(),
    onToggleFavoriteSongs: ((List<Song>) -> Unit)? = null,
    isPlaying: Boolean = true,
    hasMiniPlayer: Boolean = false
) {
    val totalDurationMs = remember(folder.songs) { folder.songs.sumOf { it.durationMs } }
    val songsCountText = stringResource(R.string.songs_count_format, folder.songs.size)
    val metaSubtitle = "$songsCountText • ${formatDuration(totalDurationMs)}"
    val resolvedCoverUri = remember(folder.coverUri, folder.songs) {
        folder.coverUri ?: resolveFolderCoverUri(folder.songs)
    }

    CollectionDetailScreen(
        title = folder.name,
        backgroundCoverUri = resolvedCoverUri,
        songs = folder.songs,
        playlists = playlists,
        allSongsMap = allSongsMap,
        currentSongId = currentSongId,
        onTogglePlayPause = onTogglePlayPause,
        defaultSort = SongSortOption.TITLE,
        useAlbumTrackOrder = false,
        showTrackNumbers = false,
        bottomListPadding = 160.dp,
        isPlaying = isPlaying,
        hasMiniPlayer = hasMiniPlayer,
        favoriteSongIds = favoriteSongIds,
        onToggleFavoriteSongs = onToggleFavoriteSongs,
        onBack = onBack,
        onPlaySongs = onPlaySongs,
        onShuffleSongs = onShuffleSongs,
        onPlayNext = onPlayNext,
        onAddToQueue = onAddToQueue,
        onAddToPlaylist = onAddToPlaylist,
        onCreatePlaylistAndAdd = onCreatePlaylistAndAdd,
        onDeleteSongsFromDevice = onDeleteSongsFromDevice,
        heroArtwork = {
            Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = folder.name,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(84.dp)
            )
            if (resolvedCoverUri != null) {
                AsyncImage(
                    model = resolvedCoverUri,
                    contentDescription = folder.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        },
        heroSubtitles = {
            Spacer(modifier = Modifier.height(Dimens.Space4))
            Text(
                text = metaSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    )
}
