package adnsson.musicplayer.ui.components.player

import adnsson.musicplayer.ui.components.buttons.IconTooltipWrapper
import adnsson.musicplayer.R
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlin.math.abs
import kotlin.math.min
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MiniPlayerBar(
    song: Song?,
    isDismissed: Boolean,
    isPlaying: Boolean,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onExpandNowPlaying: () -> Unit,
    onExpandDragStart: () -> Unit = {},
    onExpandDragDelta: (Float) -> Unit = {},
    onExpandDragEnd: (Float) -> Unit = {},
    onBoundsInRootChanged: (Rect) -> Unit = {},
    onDismiss: () -> Unit,
    isFullRounded: Boolean = false,
    swipeTrackChangeEnabled: Boolean = true,
    applyOuterMargins: Boolean = true,
    previousSong: Song? = null,
    nextSong: Song? = null
) {

    if (song == null || isDismissed) return

    val isLightMode = MaterialTheme.colorScheme.surface.luminance() >= 0.5f

    val bottomCornerRadius by animateDpAsState(
        targetValue = if (isFullRounded) Dimens.Space24 else 0.dp,
        animationSpec = tween(260, easing = FastOutSlowInEasing),
        label = "miniplayer_bottom_corner"
    )
    val horizontalMargin by animateDpAsState(
        targetValue = if (isFullRounded) Dimens.Space12 else 0.dp,
        animationSpec = tween(260, easing = FastOutSlowInEasing),
        label = "miniplayer_horizontal_margin"
    )
    val bottomMargin by animateDpAsState(
        targetValue = if (isFullRounded) Dimens.Space8 else 0.dp,
        animationSpec = tween(260, easing = FastOutSlowInEasing),
        label = "miniplayer_bottom_margin"
    )

    val cardShape = RoundedCornerShape(
        topStart = Dimens.Space24,
        topEnd = Dimens.Space24,
        bottomStart = bottomCornerRadius,
        bottomEnd = bottomCornerRadius
    )

    val coroutineScope = rememberCoroutineScope()
    val horizontalSwipeOffset = remember(song.id) { Animatable(0f) }
    var pagerWidthPx by remember { mutableFloatStateOf(0f) }

    val currentPrevSong by rememberUpdatedState(previousSong)
    val currentNextSong by rememberUpdatedState(nextSong)
    val currentOnPrev by rememberUpdatedState(onPrev)
    val currentOnNext by rememberUpdatedState(onNext)

    val showPrevPeek by remember(song.id) { derivedStateOf { horizontalSwipeOffset.value > 0.5f } }
    val showNextPeek by remember(song.id) { derivedStateOf { horizontalSwipeOffset.value < -0.5f } }

    Surface(
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (applyOuterMargins) {
                    Modifier.padding(start = horizontalMargin, end = horizontalMargin, bottom = bottomMargin)
                } else {
                    Modifier
                }
            )
            .onGloballyPositioned { coords ->
                onBoundsInRootChanged(coords.boundsInRoot())
            }
            .clip(cardShape)
            .pointerInput(song.id, swipeTrackChangeEnabled) {
                var totalX = 0f
                var totalY = 0f
                var dragAxis: Int? = null // 1 = horizontal, 2 = vertical
                var isExpandingNowPlaying = false
                var lastEventTimeMs = 0L
                var instantVelocityY = 0f
                val velocityTracker = VelocityTracker()

                detectDragGestures(
                    onDragStart = {
                        totalX = 0f
                        totalY = 0f
                        dragAxis = null
                        isExpandingNowPlaying = false
                        lastEventTimeMs = 0L
                        instantVelocityY = 0f
                        velocityTracker.resetTracking()
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        velocityTracker.addPosition(change.uptimeMillis, change.position)

                        val dt = if (lastEventTimeMs > 0L) {
                            (change.uptimeMillis - lastEventTimeMs).coerceAtLeast(1L)
                        } else {
                            12L
                        }
                        instantVelocityY = (dragAmount.y / dt) * 1000f
                        lastEventTimeMs = change.uptimeMillis

                        totalX += dragAmount.x
                        totalY += dragAmount.y

                        if (dragAxis == null && (abs(totalX) > 6f || abs(totalY) > 6f)) {
                            dragAxis = if (abs(totalX) > abs(totalY)) 1 else 2
                            if (dragAxis == 2 && totalY < 0f) {
                                isExpandingNowPlaying = true
                                onExpandDragStart()
                                onExpandDragDelta(totalY)
                            }
                        } else {
                            when (dragAxis) {
                                1 -> {
                                    if (swipeTrackChangeEnabled) {
                                        val width = pagerWidthPx.coerceAtLeast(1f)
                                        val current = horizontalSwipeOffset.value
                                        val noTarget =
                                            (dragAmount.x < 0f && current <= 0f && currentNextSong == null) ||
                                                (dragAmount.x > 0f && current >= 0f && currentPrevSong == null)
                                        val delta = if (noTarget) dragAmount.x * 0.35f else dragAmount.x
                                        coroutineScope.launch {
                                            horizontalSwipeOffset.snapTo((current + delta).coerceIn(-width, width))
                                        }
                                    }
                                }
                                2 -> {
                                    if (!isExpandingNowPlaying && totalY < -6f) {
                                        isExpandingNowPlaying = true
                                        onExpandDragStart()
                                        onExpandDragDelta(totalY)
                                    } else if (isExpandingNowPlaying) {
                                        onExpandDragDelta(dragAmount.y)
                                    }
                                }
                            }
                        }
                    },
                    onDragEnd = {
                        val trackerVel = velocityTracker.calculateVelocity()
                        val effectiveVelY = min(trackerVel.y, instantVelocityY)

                        when (dragAxis) {
                            1 -> {
                                if (swipeTrackChangeEnabled) {
                                    val width = pagerWidthPx.coerceAtLeast(1f)
                                    val threshold = (width * 0.25f).coerceAtLeast(65f)
                                    val goNext = totalX < -threshold || (totalX < -20f && trackerVel.x < -900f)
                                    val goPrev = totalX > threshold || (totalX > 20f && trackerVel.x > 900f)
                                    when {
                                        goNext -> commitSwipe(
                                            offset = horizontalSwipeOffset,
                                            target = if (currentNextSong != null) -width else null,
                                            scope = coroutineScope,
                                            action = currentOnNext
                                        )
                                        goPrev -> commitSwipe(
                                            offset = horizontalSwipeOffset,
                                            target = if (currentPrevSong != null) width else null,
                                            scope = coroutineScope,
                                            action = currentOnPrev
                                        )
                                        else -> coroutineScope.launch {
                                            horizontalSwipeOffset.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 380f))
                                        }
                                    }
                                }
                            }
                            2 -> {
                                if (isExpandingNowPlaying) {
                                    onExpandDragEnd(effectiveVelY)
                                } else if (totalY < -18f) {
                                    onExpandNowPlaying()
                                } else if (totalY > 60f) {
                                    onDismiss()
                                }
                            }
                        }
                        if (dragAxis != 1) {
                            coroutineScope.launch {
                                horizontalSwipeOffset.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 380f))
                            }
                        }
                        totalX = 0f
                        totalY = 0f
                        dragAxis = null
                        isExpandingNowPlaying = false
                    },
                    onDragCancel = {
                        if (isExpandingNowPlaying) {
                            onExpandDragEnd(instantVelocityY)
                        }
                        coroutineScope.launch {
                            horizontalSwipeOffset.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 380f))
                        }
                        totalX = 0f
                        totalY = 0f
                        dragAxis = null
                        isExpandingNowPlaying = false
                    }
                )
            }
            .clickable { onExpandNowPlaying() }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = Dimens.Space14, top = Dimens.Space10, bottom = Dimens.Space10)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clipToBounds()
                    .onSizeChanged { pagerWidthPx = it.width.toFloat() }
            ) {
                MiniPlayerTrackInfo(
                    song = song,
                    modifier = Modifier.graphicsLayer {
                        val w = pagerWidthPx.coerceAtLeast(1f)
                        val offset = horizontalSwipeOffset.value
                        translationX = offset
                        alpha = 1f - 0.7f * (abs(offset) / w).coerceIn(0f, 1f)
                    }
                )
                if (showPrevPeek) {
                    currentPrevSong?.let { prev ->
                        MiniPlayerTrackInfo(
                            song = prev,
                            modifier = Modifier
                                .graphicsLayer {
                                    val w = pagerWidthPx.coerceAtLeast(1f)
                                    val p = (abs(horizontalSwipeOffset.value) / w).coerceIn(0f, 1f)
                                    translationX = -w * PEEK_START_FRACTION * (1f - peekApproach(p))
                                    alpha = (p * PEEK_FADE_SPEED).coerceIn(0f, 1f)
                                }
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        )
                    }
                }
                if (showNextPeek) {
                    currentNextSong?.let { next ->
                        MiniPlayerTrackInfo(
                            song = next,
                            modifier = Modifier
                                .graphicsLayer {
                                    val w = pagerWidthPx.coerceAtLeast(1f)
                                    val p = (abs(horizontalSwipeOffset.value) / w).coerceIn(0f, 1f)
                                    translationX = w * PEEK_START_FRACTION * (1f - peekApproach(p))
                                    alpha = (p * PEEK_FADE_SPEED).coerceIn(0f, 1f)
                                }
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(Dimens.Space8))

            val transportPillColor = if (isLightMode) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
            }
            val transportIconTint = if (isLightMode) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            }

            CoupledMiniTransportControls(
                isPlaying = isPlaying,
                containerColor = transportPillColor,
                iconTint = transportIconTint,
                dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(
                    alpha = if (isLightMode) 0.75f else 1f
                ),
                onPrev = onPrev,
                onPlayPause = onPlayPause,
                onNext = onNext
            )
        }
    }
}

@Composable
private fun CoupledMiniTransportControls(
    isPlaying: Boolean,
    containerColor: Color,
    iconTint: Color,
    dividerColor: Color,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val prevInteraction = remember { MutableInteractionSource() }
    val playInteraction = remember { MutableInteractionSource() }
    val nextInteraction = remember { MutableInteractionSource() }
    val prevPressed by prevInteraction.collectIsPressedAsState()
    val playPressed by playInteraction.collectIsPressedAsState()
    val nextPressed by nextInteraction.collectIsPressedAsState()

    // 0 = netral, 1 = prev, 2 = play/pause, 3 = next
    var activePulse by remember { mutableIntStateOf(0) }
    val triggerPulse: (Int, () -> Unit) -> Unit = { id, action ->
        action()
        scope.launch {
            activePulse = id
            delay(140L)
            if (activePulse == id) activePulse = 0
        }
    }

    val activeId = when {
        prevPressed || activePulse == 1 -> 1
        playPressed || activePulse == 2 -> 2
        nextPressed || activePulse == 3 -> 3
        else -> 0
    }

    val widthSpec = spring<Dp>(
        dampingRatio = 0.62f,
        stiffness = 420f
    )
    val prevWidth by animateDpAsState(
        targetValue = when (activeId) {
            1 -> 46.dp
            2, 3 -> 31.dp
            else -> 36.dp
        },
        animationSpec = widthSpec,
        label = "mini_prev_width"
    )
    val playWidth by animateDpAsState(
        targetValue = when (activeId) {
            2 -> 52.dp
            1, 3 -> 37.dp
            else -> 42.dp
        },
        animationSpec = widthSpec,
        label = "mini_play_width"
    )
    val nextWidth by animateDpAsState(
        targetValue = when (activeId) {
            3 -> 46.dp
            1, 2 -> 31.dp
            else -> 36.dp
        },
        animationSpec = widthSpec,
        label = "mini_next_width"
    )
    val playCorner by animateDpAsState(
        targetValue = if (activeId == 2) 14.dp else 21.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "mini_play_corner"
    )

    Surface(
        shape = CircleShape,
        color = containerColor
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = Dimens.Space6, vertical = Dimens.Space4)
        ) {
            IconTooltipWrapper(tooltipText = stringResource(R.string.prev_desc)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(prevWidth)
                        .height(36.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = prevInteraction,
                            indication = ripple(),
                            onClick = { triggerPulse(1, onPrev) }
                        )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = stringResource(R.string.prev_desc),
                        tint = iconTint,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
            VerticalDivider(
                modifier = Modifier
                    .height(Dimens.Space20)
                    .padding(horizontal = 3.dp),
                color = dividerColor
            )
            IconTooltipWrapper(tooltipText = stringResource(R.string.play_pause_desc)) {
                FilledIconButton(
                    onClick = { triggerPulse(2, onPlayPause) },
                    interactionSource = playInteraction,
                    shape = RoundedCornerShape(playCorner),
                    modifier = Modifier
                        .width(playWidth)
                        .height(42.dp)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.play_pause_desc),
                        modifier = Modifier.size(23.dp)
                    )
                }
            }
            VerticalDivider(
                modifier = Modifier
                    .height(Dimens.Space20)
                    .padding(horizontal = 3.dp),
                color = dividerColor
            )
            IconTooltipWrapper(tooltipText = stringResource(R.string.next_desc)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(nextWidth)
                        .height(36.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = nextInteraction,
                            indication = ripple(),
                            onClick = { triggerPulse(3, onNext) }
                        )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = stringResource(R.string.next_desc),
                        tint = iconTint,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }
    }
}

private const val PEEK_START_FRACTION = 0.7f
private const val PEEK_APPROACH_EXPONENT = 3f
private const val PEEK_FADE_SPEED = 4f

private fun peekApproach(progress: Float): Float =
    1f - Math.pow((1f - progress).toDouble(), PEEK_APPROACH_EXPONENT.toDouble()).toFloat()

private fun commitSwipe(
    offset: Animatable<Float, AnimationVector1D>,
    target: Float?,
    scope: kotlinx.coroutines.CoroutineScope,
    action: () -> Unit
) {
    scope.launch {
        if (target != null) {
            offset.animateTo(target, tween(durationMillis = 160, easing = FastOutSlowInEasing))
        }
        action()
        delay(250)
        offset.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 380f))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MiniPlayerTrackInfo(
    song: Song,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = Dimens.Space14)
    ) {
        AsyncImage(
            model = song.albumArtUri,
            contentDescription = song.album,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(Dimens.Space12))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        )
        Spacer(modifier = Modifier.width(Dimens.Space12))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)
            )
            Spacer(modifier = Modifier.height(Dimens.Space2))
            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)
            )
        }
    }
}
