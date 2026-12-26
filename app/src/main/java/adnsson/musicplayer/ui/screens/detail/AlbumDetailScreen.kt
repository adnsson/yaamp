package adnsson.musicplayer.ui.screens.detail

import adnsson.musicplayer.R
import adnsson.musicplayer.data.artwork.ArtworkResolver
import adnsson.musicplayer.data.repository.AudioRepository
import adnsson.musicplayer.model.AlbumGroup
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.model.SongSortOption
import adnsson.musicplayer.ui.overlays.TagEditorOverlay
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.formatDuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

@Composable
fun AlbumDetailScreen(
    album: AlbumGroup,
    playlists: List<PlaylistEntity>,
    allSongsMap: Map<Long, Song> = emptyMap(),
    currentSongId: Long?,
    onTogglePlayPause: (() -> Unit)? = null,
    onBack: () -> Unit,
    onOpenArtist: (String) -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onShuffleSongs: (List<Song>) -> Unit,
    onPlayNext: (List<Song>) -> Unit,
    onAddToQueue: (List<Song>) -> Unit,
    onAddToPlaylist: (Long, List<Song>) -> Unit,
    onCreatePlaylistAndAdd: (String, List<Song>) -> Unit = { _, _ -> },
    onDeleteSongsFromDevice: (List<Song>) -> Unit,
    isPinnedToHome: Boolean = false,
    onTogglePinAlbumToHome: (() -> Unit)? = null,
    favoriteSongIds: Set<Long> = emptySet(),
    onToggleFavoriteSongs: ((List<Song>) -> Unit)? = null,
    isPlaying: Boolean = true,
    hasMiniPlayer: Boolean = false,
    repository: AudioRepository? = null,
    onTagsSaved: (List<Song>) -> Unit = {}
) {
    var showTagEditor by remember { mutableStateOf(false) }
    var artworkRefreshNonce by remember(album.id) { mutableStateOf(0) }
    val totalDurationMs = remember(album.songs) { album.songs.sumOf { it.durationMs } }
    val songsCountText = stringResource(R.string.songs_count_format, album.songs.size)
    val metaSubtitle = if (album.year > 0) {
        "${album.year} • $songsCountText • ${formatDuration(totalDurationMs)}"
    } else {
        "$songsCountText • ${formatDuration(totalDurationMs)}"
    }

    CollectionDetailScreen(
        title = album.title,
        backgroundCoverUri = album.coverUri,
        songs = album.songs,
        playlists = playlists,
        allSongsMap = allSongsMap,
        currentSongId = currentSongId,
        onTogglePlayPause = onTogglePlayPause,
        defaultSort = SongSortOption.ALBUM,
        useAlbumTrackOrder = true,
        showTrackNumbers = true,
        bottomListPadding = 160.dp,
        isPlaying = isPlaying,
        hasMiniPlayer = hasMiniPlayer,
        isPinnedToHome = isPinnedToHome,
        onTogglePinToHome = onTogglePinAlbumToHome,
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
        onEditMetadata = { showTagEditor = true },
        heroArtwork = {
            AsyncImage(
                model = "${album.coverUri}#v=$artworkRefreshNonce",
                contentDescription = album.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        },
        heroSubtitles = {
            Spacer(modifier = Modifier.height(Dimens.Space4))
            Text(
                text = album.artist,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(RoundedCornerShape(Dimens.Space8))
                    .clickable { onOpenArtist(album.artist) }
                    .padding(horizontal = Dimens.Space8, vertical = Dimens.Space2)
            )
            Spacer(modifier = Modifier.height(Dimens.Space4))
            Text(
                text = metaSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    )

    if (showTagEditor) {
        TagEditorOverlay(
            songs = remember(album.id, album.songs) { album.songs },
            repository = repository,
            onDismiss = { showTagEditor = false },
            onSaved = { savedSongs ->
                val albumIds = (savedSongs.map { it.albumId } + album.id).toSet()
                albumIds.forEach { ArtworkResolver.invalidateAlbum(it) }
                artworkRefreshNonce++
                onTagsSaved(savedSongs)
            }
        )
    }
}
