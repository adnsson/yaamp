package adnsson.musicplayer.ui.components.detail

import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.rememberUpdatedState
import adnsson.musicplayer.R
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.library.SongPreferenceCard
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.groupCardShape
import adnsson.musicplayer.util.groupPositionFor
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlinx.coroutines.launch

@Composable
internal fun PlaylistTrackItem(
    song: Song,
    rowKey: String,
    index: Int,
    total: Int,
    drag: ReorderDragState,
    isReorderLocked: Boolean,
    demoHintPx: Float,
    dismissThresholdPx: Float,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isHighlighted: Boolean,
    isPinned: Boolean,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
    onUnlockReorder: () -> Unit,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onToggleSelected: () -> Unit,
    onRemove: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    restingColor: Color? = null
) {
    val isDragging = drag.draggingKey == rowKey
    val pos = groupPositionFor(index, total)
    val shape = groupCardShape(pos)
    val swipeOffsetX = remember(song.id, index, isReorderLocked) { Animatable(0f) }
    val coroutineScope = rememberCoroutineScope()
    val dragStart by rememberUpdatedState(onDragStart)
    val dragEnd by rememberUpdatedState(onDragEnd)
    val effectiveOffsetX = swipeOffsetX.value + demoHintPx

    Box(
        modifier = modifier
            .then(
                if (isReorderLocked) {
                    Modifier
                } else {
                    Modifier.reorderOnLongPress(
                        rowKey,
                        onStart = onDragStart,
                        onDrag = drag::dragBy,
                        onEnd = onDragEnd
                    )
                }
            )
            .zIndex(if (isDragging) 2f else 0f)
            .graphicsLayer {
                translationY = if (isDragging) drag.offsetY else 0f
                scaleX = if (isDragging) 1.02f else 1f
                scaleY = if (isDragging) 1.02f else 1f
            }
    ) {
        if (!isReorderLocked && abs(effectiveOffsetX) > 4f) {
            Surface(
                shape = shape,
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = Dimens.Space16, vertical = 1.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = Dimens.Space20)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .graphicsLayer { translationX = effectiveOffsetX }
                .then(
                    if (!isReorderLocked) {
                        Modifier.pointerInput(index, song.id) {
                            detectHorizontalDragGestures(
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    coroutineScope.launch {
                                        swipeOffsetX.snapTo(swipeOffsetX.value + dragAmount)
                                    }
                                },
                                onDragEnd = {
                                    coroutineScope.launch {
                                        if (abs(swipeOffsetX.value) >= dismissThresholdPx) {
                                            val exitTarget = if (swipeOffsetX.value > 0) 900f else -900f
                                            swipeOffsetX.animateTo(exitTarget, tween(180))
                                            onRemove()
                                        } else {
                                            swipeOffsetX.animateTo(
                                                0f,
                                                spring(dampingRatio = 0.72f, stiffness = 360f)
                                            )
                                        }
                                    }
                                },
                                onDragCancel = {
                                    coroutineScope.launch { swipeOffsetX.animateTo(0f) }
                                }
                            )
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            SongPreferenceCard(
                song = song,
                position = pos,
                isCurrent = isCurrent,
                isPlaying = isPlaying,
                isHighlightedPulse = isHighlighted,
                isPinnedToHome = isPinned,
                onPinToHome = null,
                containerColor = if (isDragging) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    restingColor ?: MaterialTheme.colorScheme.surfaceContainerLow
                },
                onTogglePlayPause = onTogglePlayPause.takeIf { isReorderLocked },
                trailingContent = if (isReorderLocked) {
                    null
                } else {
                    {
                        Icon(
                            imageVector = Icons.Rounded.DragHandle,
                            contentDescription = stringResource(R.string.reorder_desc),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(horizontal = Dimens.Space10, vertical = Dimens.Space8)
                                .pointerInput(rowKey) {
                                    detectVerticalDragGestures(
                                        onDragStart = { dragStart() },
                                        onDragEnd = { dragEnd() },
                                        onDragCancel = { dragEnd() },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            drag.dragBy(dragAmount)
                                        }
                                    )
                                }
                        )
                    }
                },
                detailOnClick = isReorderLocked,
                isSelectionMode = isSelectionMode,
                isSelected = isSelected,
                onLongClick = onUnlockReorder.takeIf { isReorderLocked && !isSelectionMode },
                onClick = { if (isSelectionMode) onToggleSelected() else onClick() }
            )
        }
    }
}
