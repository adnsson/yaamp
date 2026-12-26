package adnsson.musicplayer.ui.components.scroll

import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.categoryKeyFor
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Sudah dikombinasikan dengan .navigationBarsPadding() pada ScrollbarTrackOverlay
private fun defaultScrollbarBottomPadding(hasMiniPlayer: Boolean): Dp =
    if (hasMiniPlayer) 160.dp else 86.dp

@Composable
fun PillScrollbar(
    listState: LazyListState,
    itemLabels: List<String>,
    modifier: Modifier = Modifier,
    hasMiniPlayer: Boolean = false,
    bottomPadding: Dp = defaultScrollbarBottomPadding(hasMiniPlayer)
) {
    if (itemLabels.size < 5) return
    val coroutineScope = rememberCoroutineScope()
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var isScrollbarVisible by remember { mutableStateOf(false) }

    LaunchedEffect(listState.isScrollInProgress, isDragging) {
        if (listState.isScrollInProgress || isDragging) {
            isScrollbarVisible = true
        } else {
            delay(1200L)
            isScrollbarVisible = false
        }
    }

    val scrollbarVisibilityProgress by animateFloatAsState(
        targetValue = if (isScrollbarVisible) 1f else 0f,
        animationSpec = if (isScrollbarVisible) {
            spring(dampingRatio = 0.78f, stiffness = 460f)
        } else {
            tween(durationMillis = 320, easing = FastOutSlowInEasing)
        },
        label = "pill_scrollbar_visibility"
    )

    val scrollProgress by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val visibleItems = layoutInfo.visibleItemsInfo
            if (totalItems <= 0 || visibleItems.isEmpty()) {
                0f
            } else if (!listState.canScrollForward && listState.canScrollBackward) {
                1f
            } else {
                val maxFirstIndex = (totalItems - visibleItems.size).coerceAtLeast(1)
                val firstItem = visibleItems.first()
                val itemFraction = if (firstItem.size > 0) {
                    (-firstItem.offset.toFloat() / firstItem.size.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                ((listState.firstVisibleItemIndex + itemFraction) / maxFirstIndex.toFloat()).coerceIn(0f, 1f)
            }
        }
    }

    val currentIndex by remember {
        derivedStateOf {
            if (isDragging) {
                (dragFraction * itemLabels.lastIndex).toInt().coerceIn(0, itemLabels.lastIndex)
            } else if (!listState.canScrollForward && listState.canScrollBackward) {
                itemLabels.lastIndex
            } else {
                listState.firstVisibleItemIndex.coerceIn(0, itemLabels.lastIndex)
            }
        }
    }

    val currentLetter = remember(currentIndex, itemLabels) {
        val raw = itemLabels.getOrNull(currentIndex) ?: "#"
        if (raw.all { it.isDigit() }) raw else categoryKeyFor(raw)
    }

    val thumbFraction = if (isDragging) dragFraction else scrollProgress

    ScrollbarTrackOverlay(
        isDragging = isDragging,
        currentLetter = currentLetter,
        thumbFraction = thumbFraction,
        bottomPadding = bottomPadding,
        onDragStart = { f ->
            isDragging = true
            dragFraction = f
        },
        onDragMove = { f ->
            dragFraction = f
            val totalItems = listState.layoutInfo.totalItemsCount.takeIf { it > 0 } ?: itemLabels.size
            val lastIdx = (totalItems - 1).coerceAtLeast(0)
            if (f >= 0.99f) {
                listState.requestScrollToItem(lastIdx)
            } else {
                val visibleCount = listState.layoutInfo.visibleItemsInfo.size
                val maxTargetIdx = (totalItems - visibleCount).coerceAtLeast(0)
                val targetIdx = (f * maxTargetIdx).toInt().coerceIn(0, maxTargetIdx)
                listState.requestScrollToItem(targetIdx)
            }
        },
        onDragEnd = { isDragging = false },
        modifier = modifier.graphicsLayer {
            val p = scrollbarVisibilityProgress.coerceIn(0f, 1f)
            alpha = p
            translationX = (1f - p) * 14.dp.toPx()
        }
    )
}

@Composable
fun GridPillScrollbar(
    gridState: LazyGridState,
    itemLabels: List<String>,
    modifier: Modifier = Modifier,
    hasMiniPlayer: Boolean = false,
    bottomPadding: Dp = defaultScrollbarBottomPadding(hasMiniPlayer)
) {
    if (itemLabels.size < 4) return
    val coroutineScope = rememberCoroutineScope()
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var isScrollbarVisible by remember { mutableStateOf(false) }

    LaunchedEffect(gridState.isScrollInProgress, isDragging) {
        if (gridState.isScrollInProgress || isDragging) {
            isScrollbarVisible = true
        } else {
            delay(1200L)
            isScrollbarVisible = false
        }
    }

    val scrollbarVisibilityProgress by animateFloatAsState(
        targetValue = if (isScrollbarVisible) 1f else 0f,
        animationSpec = if (isScrollbarVisible) {
            spring(dampingRatio = 0.78f, stiffness = 460f)
        } else {
            tween(durationMillis = 320, easing = FastOutSlowInEasing)
        },
        label = "grid_pill_scrollbar_visibility"
    )

    val scrollProgress by remember {
        derivedStateOf {
            val layoutInfo = gridState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val visibleItems = layoutInfo.visibleItemsInfo
            if (totalItems <= 0 || visibleItems.isEmpty()) {
                0f
            } else if (!gridState.canScrollForward && gridState.canScrollBackward) {
                1f
            } else {
                val maxFirstIndex = (totalItems - visibleItems.size).coerceAtLeast(1)
                (gridState.firstVisibleItemIndex.toFloat() / maxFirstIndex.toFloat()).coerceIn(0f, 1f)
            }
        }
    }

    val currentIndex by remember {
        derivedStateOf {
            if (isDragging) {
                (dragFraction * itemLabels.lastIndex).toInt().coerceIn(0, itemLabels.lastIndex)
            } else if (!gridState.canScrollForward && gridState.canScrollBackward) {
                itemLabels.lastIndex
            } else {
                gridState.firstVisibleItemIndex.coerceIn(0, itemLabels.lastIndex)
            }
        }
    }

    val currentLetter = remember(currentIndex, itemLabels) {
        val raw = itemLabels.getOrNull(currentIndex) ?: "#"
        if (raw.all { it.isDigit() }) raw else categoryKeyFor(raw)
    }

    val thumbFraction = if (isDragging) dragFraction else scrollProgress

    ScrollbarTrackOverlay(
        isDragging = isDragging,
        currentLetter = currentLetter,
        thumbFraction = thumbFraction,
        bottomPadding = bottomPadding,
        onDragStart = { f ->
            isDragging = true
            dragFraction = f
        },
        onDragMove = { f ->
            dragFraction = f
            val totalItems = gridState.layoutInfo.totalItemsCount.takeIf { it > 0 } ?: itemLabels.size
            val lastIdx = (totalItems - 1).coerceAtLeast(0)
            if (f >= 0.99f) {
                gridState.requestScrollToItem(lastIdx)
            } else {
                val visibleCount = gridState.layoutInfo.visibleItemsInfo.size
                val maxTargetIdx = (totalItems - visibleCount).coerceAtLeast(0)
                val targetIdx = (f * maxTargetIdx).toInt().coerceIn(0, maxTargetIdx)
                gridState.requestScrollToItem(targetIdx)
            }
        },
        onDragEnd = { isDragging = false },
        modifier = modifier.graphicsLayer {
            val p = scrollbarVisibilityProgress.coerceIn(0f, 1f)
            alpha = p
            translationX = (1f - p) * 14.dp.toPx()
        }
    )
}

@Composable
private fun ScrollbarTrackOverlay(
    isDragging: Boolean,
    currentLetter: String,
    thumbFraction: Float,
    bottomPadding: Dp,
    onDragStart: (Float) -> Unit,
    onDragMove: (Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(currentLetter, isDragging) {
        if (isDragging) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val thumbWidth by animateDpAsState(
        targetValue = if (isDragging) 12.dp else Dimens.Space8,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "thumb_width"
    )
    val thumbHeight by animateDpAsState(
        targetValue = if (isDragging) 54.dp else 44.dp,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "thumb_height"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (isDragging) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
        animationSpec = tween(durationMillis = 180),
        label = "thumb_color"
    )
    val gripAlpha by animateFloatAsState(
        targetValue = if (isDragging) 0.9f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "thumb_grip_alpha"
    )
    val trackAlpha by animateFloatAsState(
        targetValue = if (isDragging) 0.45f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "track_rail_alpha"
    )

    val baseThumbHeightPx = remember(density) { with(density) { 44.dp.toPx() } }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .width(80.dp)
            .navigationBarsPadding()
            .padding(
                top = Dimens.Space12,
                bottom = bottomPadding,
                start = Dimens.Space6,
                end = Dimens.Space6
            ),
        contentAlignment = Alignment.TopEnd
    ) {
        val trackHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val scrollableTrackPx = (trackHeightPx - baseThumbHeightPx).coerceAtLeast(1f)
        val clampedFraction = thumbFraction.coerceIn(0f, 1f)
        val thumbOffsetY = ((maxHeight - thumbHeight) * clampedFraction).coerceAtLeast(0.dp)

        fun pointerToFraction(y: Float): Float {
            return ((y - baseThumbHeightPx / 2f) / scrollableTrackPx).coerceIn(0f, 1f)
        }

        AnimatedVisibility(
            visible = isDragging,
            enter = scaleIn(
                initialScale = 0.4f,
                transformOrigin = TransformOrigin(1f, 0.5f),
                animationSpec = spring(dampingRatio = 0.65f, stiffness = 440f)
            ) + fadeIn(tween(130)),
            exit = scaleOut(
                targetScale = 0.5f,
                transformOrigin = TransformOrigin(1f, 0.5f),
                animationSpec = tween(150, easing = FastOutSlowInEasing)
            ) + fadeOut(tween(130)),
            modifier = Modifier.offset(x = (-34).dp, y = (thumbOffsetY - 2.dp).coerceAtLeast(0.dp))
        ) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = Dimens.Space28,
                    topEnd = Dimens.Space28,
                    bottomStart = Dimens.Space28,
                    bottomEnd = Dimens.Space6
                ),
                color = MaterialTheme.colorScheme.primary,
                shadowElevation = Dimens.Space6,
                tonalElevation = Dimens.Space4,
                modifier = Modifier.size(54.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    AnimatedContent(
                        targetState = currentLetter,
                        transitionSpec = {
                            (slideInVertically(
                                initialOffsetY = { it / 3 },
                                animationSpec = spring(dampingRatio = 0.75f, stiffness = 500f)
                            ) + fadeIn(tween(110))).togetherWith(
                                slideOutVertically(
                                    targetOffsetY = { -it / 3 },
                                    animationSpec = tween(90)
                                ) + fadeOut(tween(90))
                            )
                        },
                        label = "scrollbar_bubble_letter"
                    ) { letter ->
                        Text(
                            text = letter,
                            style = if (letter.length > 2) {
                                MaterialTheme.typography.titleMedium
                            } else {
                                MaterialTheme.typography.titleLarge
                            },
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(Dimens.Space28)
                .pointerInput(scrollableTrackPx) {
                    detectVerticalDragGestures(
                        onDragStart = { offset -> onDragStart(pointerToFraction(offset.y)) },
                        onDragEnd = onDragEnd,
                        onDragCancel = onDragEnd,
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            onDragMove(pointerToFraction(change.position.y))
                        }
                    )
                },
            contentAlignment = Alignment.TopEnd
        ) {
            if (trackAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(end = 4.dp)
                        .width(4.dp)
                        .graphicsLayer { alpha = trackAlpha }
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                )
            }

            Surface(
                shape = CircleShape,
                color = thumbColor,
                shadowElevation = if (isDragging) Dimens.Space4 else 0.dp,
                modifier = Modifier
                    .offset(y = thumbOffsetY)
                    .width(thumbWidth)
                    .height(thumbHeight)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (gripAlpha > 0.01f) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(18.dp)
                                .graphicsLayer { alpha = gripAlpha }
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onPrimary)
                        )
                    }
                }
            }
        }
    }
}
