package adnsson.musicplayer.ui.components.detail

import adnsson.musicplayer.ui.components.feedback.lockTouches
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.artwork.LocalBlurEnabled
import adnsson.musicplayer.ui.components.buttons.TopBarActionButton
import adnsson.musicplayer.ui.components.artwork.appBlur
import adnsson.musicplayer.ui.dialogs.AddToPlaylistDialog
import adnsson.musicplayer.ui.dialogs.DeleteSongsDialog
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest

@Stable
class DetailCollapse(val fraction: State<Float>, val topBarAlpha: State<Float>)

@Composable
fun rememberDetailCollapse(listState: LazyListState): DetailCollapse {
    val rangePx = with(LocalDensity.current) { 460.dp.toPx() }
    return remember(listState, rangePx) {
        val fraction = derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / rangePx).coerceIn(0f, 1f)
        }
        DetailCollapse(fraction, derivedStateOf { ((fraction.value - 0.35f) / 0.50f).coerceIn(0f, 1f) })
    }
}

@Composable
fun DetailBackdrop(model: Any?, collapseFraction: () -> Float) {
    val context = LocalContext.current
    val surfaceColor = MaterialTheme.colorScheme.surface
    val isDarkSurface = surfaceColor.luminance() < 0.5f

    if (LocalBlurEnabled.current && model != null) {
        AsyncImage(
            model = remember(model) {
                ImageRequest.Builder(context)
                    .data(model)
                    .size(160)
                    .crossfade(false)
                    .build()
            },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .appBlur(64.dp)
                .graphicsLayer {
                    val baseAlpha = if (isDarkSurface) 0.75f else 0.90f
                    alpha = (baseAlpha * (1f - collapseFraction() * 0.45f)).coerceIn(0.30f, baseAlpha)
                }
        )
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = if (isDarkSurface) {
                        arrayOf(
                            0.0f to surfaceColor.copy(alpha = 0.35f),
                            0.45f to surfaceColor.copy(alpha = 0.78f),
                            1.0f to surfaceColor.copy(alpha = 0.95f)
                        )
                    } else {
                        arrayOf(
                            0.0f to surfaceColor.copy(alpha = 0.18f),
                            0.38f to surfaceColor.copy(alpha = 0.52f),
                            0.72f to surfaceColor.copy(alpha = 0.88f),
                            1.0f to surfaceColor
                        )
                    }
                )
            )
    )
}

@Composable
fun DetailHeroColumn(collapseFraction: Float, content: @Composable ColumnScope.() -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = Dimens.Space24,
                end = Dimens.Space24,
                top = Dimens.Space8,
                bottom = Dimens.Space12
            )
            .graphicsLayer {
                val scale = 1f - 0.10f * collapseFraction
                scaleX = scale
                scaleY = scale
                alpha = (1f - collapseFraction * 0.90f).coerceIn(0f, 1f)
                translationY = collapseFraction * 36f
            },
        content = content
    )
}

@Composable
fun DetailBarButton(
    icon: ImageVector,
    contentDescription: String,
    barAlpha: Float,
    onClick: () -> Unit
) {
    TopBarActionButton(
        icon = icon,
        contentDescription = contentDescription,
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
            alpha = 0.78f + (0.22f * barAlpha)
        ),
        tint = MaterialTheme.colorScheme.onSurface
    )
}

@Composable
fun BoxScope.DetailTopBar(
    title: String,
    subtitle: String = "",
    alpha: Float,
    showTitle: Boolean = true,
    locked: Boolean = false,
    navigation: @Composable () -> Unit,
    actions: @Composable () -> Unit = {}
) {
    val barAlpha = alpha
    val titleProgress by animateFloatAsState(
        targetValue = if (showTitle && barAlpha > 0.5f) 1f else 0f,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "detailTitle"
    )
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f * barAlpha),
        modifier = Modifier
            .fillMaxWidth()
            .align(Alignment.TopCenter)
            .lockTouches(locked)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(60.dp)
                .padding(horizontal = Dimens.Space12)
        ) {
            navigation()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = Dimens.Space12)
                    .graphicsLayer {
                        this.alpha = titleProgress
                        translationY = (1f - titleProgress) * 14.dp.toPx()
                    }
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                }
            }
            actions()
        }
    }
}

@Composable
fun SongActionDialogs(
    songsForPlaylist: List<Song>?,
    songsToDelete: List<Song>?,
    playlists: List<PlaylistEntity>,
    allSongsMap: Map<Long, Song>,
    onDismissPlaylist: () -> Unit,
    onDismissDelete: () -> Unit,
    onAddToPlaylist: (Long, List<Song>) -> Unit,
    onCreatePlaylistAndAdd: (String, List<Song>) -> Unit,
    onFinished: () -> Unit = {},
    onDeleteSongsFromDevice: (List<Song>) -> Unit
) {
    songsForPlaylist?.let { chosenSongs ->
        AddToPlaylistDialog(
            songs = chosenSongs,
            playlists = playlists,
            allSongsMap = allSongsMap,
            onSelectPlaylist = { playlistId ->
                onAddToPlaylist(playlistId, chosenSongs)
                onDismissPlaylist()
                onFinished()
            },
            onCreatePlaylistAndAdd = { playlistName ->
                onCreatePlaylistAndAdd(playlistName, chosenSongs)
                onDismissPlaylist()
                onFinished()
            },
            onDismiss = onDismissPlaylist
        )
    }

    songsToDelete?.let { chosenSongs ->
        DeleteSongsDialog(
            count = chosenSongs.size,
            onDismiss = onDismissDelete,
            onConfirm = {
                onDeleteSongsFromDevice(chosenSongs)
                onDismissDelete()
                onFinished()
            }
        )
    }
}
