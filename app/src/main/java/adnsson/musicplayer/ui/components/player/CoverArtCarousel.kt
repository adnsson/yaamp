package adnsson.musicplayer.ui.components.player

import adnsson.musicplayer.ui.sheets.QueueSheetState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import adnsson.musicplayer.data.prefs.rememberPersistedBoolean
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.animation.playerSharedElement
import adnsson.musicplayer.ui.components.artwork.PreloadCover
import adnsson.musicplayer.ui.components.artwork.SmoothCoverImage
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val COVER_SIZE_PX = 768
private const val SWIPE_RESET_FALLBACK_MS = 300L

@Composable
internal fun CoverArtCarousel(
    song: Song,
    isPlaying: Boolean,
    prevSong: Song?,
    nextSong: Song?,
    swipeTrackChangeEnabled: Boolean,
    hasSubOverlay: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    queueSheet: QueueSheetState,
    onInteractiveMinimizeStart: () -> Unit,
    onInteractiveMinimizeDelta: (Float, Float) -> Unit,
    onInteractiveMinimizeEnd: (Float) -> Unit
) {
    val density = LocalDensity.current
    var showVisualizer by rememberPersistedBoolean("now_playing_visualizer", false)
    val carouselGapPx = remember(density) { with(density) { Dimens.Space14.toPx() } }
    val coverScope = rememberCoroutineScope()
    val coverDragOffsetX = remember(song.id) { Animatable(0f) }

    val latestPrevSong by rememberUpdatedState(prevSong)
    val latestNextSong by rememberUpdatedState(nextSong)
    val latestOnPrev by rememberUpdatedState(onPrev)
    val latestOnNext by rememberUpdatedState(onNext)
    val latestOnMinimizeStart by rememberUpdatedState(onInteractiveMinimizeStart)
    val latestOnMinimizeDelta by rememberUpdatedState(onInteractiveMinimizeDelta)
    val latestOnMinimizeEnd by rememberUpdatedState(onInteractiveMinimizeEnd)

    PreloadCover(prevSong?.albumArtUri, COVER_SIZE_PX)
    PreloadCover(nextSong?.albumArtUri, COVER_SIZE_PX)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .then(
                if (swipeTrackChangeEnabled && !hasSubOverlay) {
                    Modifier.pointerInput(song.id) {
                        val cardStep = (size.width.toFloat() + carouselGapPx).coerceAtLeast(1f)
                        var cDragX = 0f
                        var cDragY = 0f
                        var cAxis: Int? = null
                        var isCoverMinimizing = false
                        var isQueueDragging = false
                        var lastCoverEventTimeMs = 0L
                        var lastCoverVelocityY = 0f

                        detectDragGestures(
                            onDragStart = {
                                cDragX = 0f
                                cDragY = 0f
                                cAxis = null
                                isCoverMinimizing = false
                                isQueueDragging = false
                                lastCoverEventTimeMs = 0L
                                lastCoverVelocityY = 0f
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val dt = if (lastCoverEventTimeMs > 0L) {
                                    (change.uptimeMillis - lastCoverEventTimeMs).coerceAtLeast(1L)
                                } else {
                                    16L
                                }
                                lastCoverVelocityY = (dragAmount.y / dt) * 1000f
                                lastCoverEventTimeMs = change.uptimeMillis

                                cDragX += dragAmount.x
                                cDragY += dragAmount.y

                                if (cAxis == null && (abs(cDragX) > 12f || abs(cDragY) > 12f)) {
                                    cAxis = if (abs(cDragX) > abs(cDragY)) 1 else 2
                                    if (cAxis == 2 && cDragY > 0f) {
                                        isCoverMinimizing = true
                                        latestOnMinimizeStart()
                                    } else if (cAxis == 2) {
                                        isQueueDragging = true
                                        queueSheet.startDrag()
                                    }
                                }

                                when (cAxis) {
                                    1 -> {
                                        val hasPrev = latestPrevSong != null
                                        val hasNext = latestNextSong != null
                                        val maxRight = if (hasPrev) cardStep else cardStep * 0.24f
                                        val maxLeft = if (hasNext) -cardStep else -cardStep * 0.24f
                                        val resistance = when {
                                            cDragX > 0f && !hasPrev -> 0.25f
                                            cDragX < 0f && !hasNext -> 0.25f
                                            else -> 1f
                                        }
                                        coverScope.launch {
                                            coverDragOffsetX.snapTo(
                                                (coverDragOffsetX.value + dragAmount.x * resistance)
                                                    .coerceIn(maxLeft, maxRight)
                                            )
                                        }
                                    }
                                    2 -> {
                                        if (isCoverMinimizing) {
                                            latestOnMinimizeDelta(dragAmount.x, dragAmount.y)
                                        } else if (isQueueDragging) {
                                            queueSheet.dragBy(dragAmount.y)
                                        }
                                    }
                                }
                            },
                            onDragEnd = {
                                val threshold = 75f
                                if (isCoverMinimizing) {
                                    latestOnMinimizeEnd(lastCoverVelocityY)
                                } else if (cAxis == 1) {
                                    when {
                                        cDragX < -threshold && latestNextSong != null -> {
                                            coverScope.launch {
                                                coverDragOffsetX.animateTo(
                                                    targetValue = -cardStep,
                                                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 460f)
                                                )
                                                latestOnNext()
                                                // Cadangan bila lagu tidak berubah.
                                                delay(SWIPE_RESET_FALLBACK_MS)
                                                coverDragOffsetX.snapTo(0f)
                                            }
                                        }
                                        cDragX > threshold && latestPrevSong != null -> {
                                            coverScope.launch {
                                                coverDragOffsetX.animateTo(
                                                    targetValue = cardStep,
                                                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 460f)
                                                )
                                                latestOnPrev()
                                                // Cadangan bila lagu tidak berubah.
                                                delay(SWIPE_RESET_FALLBACK_MS)
                                                coverDragOffsetX.snapTo(0f)
                                            }
                                        }
                                        else -> {
                                            coverScope.launch {
                                                coverDragOffsetX.animateTo(
                                                    targetValue = 0f,
                                                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f)
                                                )
                                            }
                                        }
                                    }
                                } else if (isQueueDragging) {
                                    queueSheet.endDrag(lastCoverVelocityY)
                                }
                                cAxis = null
                                isCoverMinimizing = false
                                isQueueDragging = false
                            },
                            onDragCancel = {
                                if (isCoverMinimizing) {
                                    latestOnMinimizeEnd(0f)
                                }
                                if (isQueueDragging) queueSheet.cancelDrag()
                                coverScope.launch {
                                    coverDragOffsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f)
                                    )
                                }
                                cAxis = null
                                isCoverMinimizing = false
                                isQueueDragging = false
                            }
                        )
                    }
                } else {
                    Modifier
                }
            )
    ) {
        val cardStepPx = remember(constraints.maxWidth, carouselGapPx) {
            (constraints.maxWidth.toFloat() + carouselGapPx).coerceAtLeast(1f)
        }
        val offsetX = if (swipeTrackChangeEnabled) coverDragOffsetX.value else 0f
        val rawFraction = (offsetX / cardStepPx).coerceIn(-1f, 1f)
        val absFraction = abs(rawFraction)

        if (swipeTrackChangeEnabled && prevSong != null && offsetX > 1f) {
            key("prev_${prevSong.id}") {
                val incomingProgress = rawFraction.coerceIn(0f, 1f)
                val prevScale = 0.88f + 0.12f * incomingProgress
                val prevCorner = (32f - 8f * incomingProgress).dp
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = -cardStepPx + offsetX
                            scaleX = prevScale
                            scaleY = prevScale
                            alpha = 0.55f + 0.45f * incomingProgress
                        }
                        .clip(RoundedCornerShape(prevCorner))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    SmoothCoverImage(
                        uri = prevSong.albumArtUri,
                        sizePx = COVER_SIZE_PX,
                        contentDescription = prevSong.album,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        if (swipeTrackChangeEnabled && nextSong != null && offsetX < -1f) {
            key("next_${nextSong.id}") {
                val incomingProgress = (-rawFraction).coerceIn(0f, 1f)
                val nextScale = 0.88f + 0.12f * incomingProgress
                val nextCorner = (32f - 8f * incomingProgress).dp
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = cardStepPx + offsetX
                            scaleX = nextScale
                            scaleY = nextScale
                            alpha = 0.55f + 0.45f * incomingProgress
                        }
                        .clip(RoundedCornerShape(nextCorner))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    SmoothCoverImage(
                        uri = nextSong.albumArtUri,
                        sizePx = COVER_SIZE_PX,
                        contentDescription = nextSong.album,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        val activeScale = 1f - 0.12f * absFraction
        val activeCorner = (24f + 8f * absFraction).dp
        Box(
            modifier = Modifier
                .fillMaxSize()
                .playerSharedElement("player_cover_${song.id}")
                .graphicsLayer {
                    translationX = offsetX
                    scaleX = activeScale
                    scaleY = activeScale
                    alpha = 1f - 0.45f * absFraction
                }
                .clip(RoundedCornerShape(activeCorner))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            SmoothCoverImage(
                uri = song.albumArtUri,
                sizePx = COVER_SIZE_PX,
                contentDescription = song.album,
                modifier = Modifier.fillMaxSize()
            )

            // Seluruh cover: ketuk untuk menampilkan atau menyembunyikan visualizer
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = !hasSubOverlay
                    ) { showVisualizer = !showVisualizer }
            ) {
                if (showVisualizer) {
                    MiniEqualizerVisualizer(
                        isPlaying = isPlaying,
                        barColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                        barWidth = 8.dp,
                        barSpacing = 6.dp,
                        barCount = 10,
                        modifier = Modifier.height(140.dp)
                    )
                }
            }
        }
    }
}
