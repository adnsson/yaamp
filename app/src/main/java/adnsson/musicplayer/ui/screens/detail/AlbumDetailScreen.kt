package adnsson.musicplayer.ui.screens.detail

import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import adnsson.musicplayer.util.showToast
import adnsson.musicplayer.ui.components.artwork.CoverViewerDialog
import adnsson.musicplayer.data.artwork.saveCoverToGallery
import adnsson.musicplayer.data.artwork.loadFullCover
import adnsson.musicplayer.data.artwork.FullCover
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
    var showCoverViewer by remember(album.id) { mutableStateOf(false) }
    var viewerCover by remember(album.id) { mutableStateOf<FullCover?>(null) }
    var viewerLoading by remember(album.id) { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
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
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(enabled = album.songs.isNotEmpty()) { showCoverViewer = true }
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

    if (showCoverViewer) {
        LaunchedEffect(album.id, artworkRefreshNonce) {
            viewerLoading = true
            viewerCover = null
            // fromEmbedded = true mengambil gambar asli dari file lagu bila ada
            viewerCover = loadFullCover(
                context = context,
                model = album.coverUri,
                song = album.songs.first(),
                fromEmbedded = true
            )
            viewerLoading = false
        }
        CoverViewerDialog(
            cover = viewerCover,
            loading = viewerLoading,
            onDownload = {
                val cover = viewerCover ?: return@CoverViewerDialog
                scope.launch {
                    val ok = withContext(Dispatchers.IO) {
                        saveCoverToGallery(context, cover, "${album.artist} - ${album.title}")
                    }
                    context.showToast(
                        context.getString(if (ok) R.string.tag_cover_saved else R.string.tag_cover_save_failed)
                    )
                }
            },
            onDismiss = { showCoverViewer = false }
        )
    }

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
