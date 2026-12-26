package adnsson.musicplayer.ui.screens.detail

import adnsson.musicplayer.R
import adnsson.musicplayer.model.CategoryBucket
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.model.SongSortOption
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.formatDuration
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun CategoryDetailScreen(
    category: CategoryBucket,
    songs: List<Song>,
    playlists: List<PlaylistEntity>,
    allSongsMap: Map<Long, Song>,
    currentSongId: Long?,
    isPlaying: Boolean,
    hasMiniPlayer: Boolean,
    favoriteSongIds: Set<Long>,
    onToggleFavoriteSongs: (List<Song>) -> Unit,
    onTogglePlayPause: () -> Unit,
    onBack: () -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onShuffleSongs: (List<Song>) -> Unit,
    onPlayNext: (List<Song>) -> Unit,
    onAddToQueue: (List<Song>) -> Unit,
    onAddToPlaylist: (Long, List<Song>) -> Unit,
    onCreatePlaylistAndAdd: (String, List<Song>) -> Unit,
    onDeleteSongsFromDevice: (List<Song>) -> Unit
) {
    val totalDurationMs = remember(songs) { songs.sumOf { it.durationMs } }
    val songsCountText = stringResource(R.string.songs_count_format, songs.size)
    val coverUri = songs.firstOrNull()?.albumArtUri

    CollectionDetailScreen(
        title = category.label,
        backgroundCoverUri = coverUri,
        songs = songs,
        playlists = playlists,
        allSongsMap = allSongsMap,
        currentSongId = currentSongId,
        onTogglePlayPause = onTogglePlayPause,
        defaultSort = SongSortOption.TITLE,
        useAlbumTrackOrder = false,
        showTrackNumbers = false,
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
                imageVector = if (category.key.startsWith("year_")) {
                    Icons.Rounded.CalendarMonth
                } else {
                    Icons.Rounded.Category
                },
                contentDescription = category.label,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(84.dp)
            )
        },
        heroSubtitles = {
            Spacer(modifier = Modifier.height(Dimens.Space4))
            Text(
                text = "$songsCountText • ${formatDuration(totalDurationMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    )
}
