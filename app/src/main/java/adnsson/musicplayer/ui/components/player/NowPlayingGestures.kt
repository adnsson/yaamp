package adnsson.musicplayer.ui.components.player

import adnsson.musicplayer.ui.sheets.QueueSheetState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal fun Modifier.nowPlayingDragGestures(
    songKey: Any,
    carouselPageOffset: Animatable<Float, AnimationVector1D>?,
    carouselStepPx: Float,
    scope: CoroutineScope,
    onInteractiveMinimizeStart: () -> Unit,
    onInteractiveMinimizeDelta: (Float, Float) -> Unit,
    onInteractiveMinimizeEnd: (Float) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenLyrics: () -> Unit,
    queueSheet: QueueSheetState
): Modifier = pointerInput(songKey, carouselPageOffset, carouselStepPx) {
    var totalDragX = 0f
    var totalDragY = 0f
    var dragAxis: Int? = null
    var isMinimizingDrag = false
    var isQueueDrag = false
    var lastEventTimeMs = 0L
    var lastVelocityY = 0f

    detectDragGestures(
        onDragStart = {
            totalDragX = 0f
            totalDragY = 0f
            dragAxis = null
            isMinimizingDrag = false
            isQueueDrag = false
            lastEventTimeMs = 0L
            lastVelocityY = 0f
        },
        onDrag = { change, dragAmount ->
            change.consume()
            val dt = if (lastEventTimeMs > 0L) (change.uptimeMillis - lastEventTimeMs).coerceAtLeast(1L) else 16L
            lastVelocityY = (dragAmount.y / dt) * 1000f
            lastEventTimeMs = change.uptimeMillis

            totalDragX += dragAmount.x
            totalDragY += dragAmount.y

            if (dragAxis == null && (abs(totalDragX) > 12f || abs(totalDragY) > 12f)) {
                dragAxis = if (abs(totalDragX) > abs(totalDragY)) 1 else 2
                if (dragAxis == 2 && totalDragY > 0f) {
                    isMinimizingDrag = true
                    onInteractiveMinimizeStart()
                } else if (dragAxis == 2) {
                    isQueueDrag = true
                    queueSheet.startDrag()
                }
            }

            when (dragAxis) {
                1 -> {
                    val pager = carouselPageOffset
                    val step = if (carouselStepPx > 1f) carouselStepPx else size.width.toFloat().coerceAtLeast(1f)
                    if (pager != null) {
                        val nextPos = (pager.value - dragAmount.x / step).coerceIn(0f, 2f)
                        scope.launch { pager.snapTo(nextPos) }
                    }
                }
                2 -> {
                    if (isMinimizingDrag) {
                        onInteractiveMinimizeDelta(dragAmount.x, dragAmount.y)
                    } else if (isQueueDrag) {
                        queueSheet.dragBy(dragAmount.y)
                    }
                }
            }
        },
        onDragEnd = {
            val threshold = 75f
            if (isMinimizingDrag) {
                onInteractiveMinimizeEnd(lastVelocityY)
            } else if (dragAxis == 1) {
                val pager = carouselPageOffset
                if (pager != null) {
                    val targetPage = when {
                        totalDragX > threshold || pager.value < 0.65f -> 0f
                        totalDragX < -threshold || pager.value > 1.35f -> 2f
                        else -> 1f
                    }
                    scope.launch {
                        pager.animateTo(
                            targetValue = targetPage,
                            animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f)
                        )
                    }
                } else {
                    if (totalDragX > threshold) onOpenEqualizer()
                    else if (totalDragX < -threshold) onOpenLyrics()
                }
            } else if (isQueueDrag) {
                queueSheet.endDrag(lastVelocityY)
            }
            dragAxis = null
            isMinimizingDrag = false
            isQueueDrag = false
        },
        onDragCancel = {
            if (isMinimizingDrag) {
                onInteractiveMinimizeEnd(0f)
            }
            if (isQueueDrag) queueSheet.cancelDrag()
            val pager = carouselPageOffset
            if (pager != null && dragAxis == 1) {
                scope.launch {
                    pager.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f)
                    )
                }
            }
            dragAxis = null
            isMinimizingDrag = false
            isQueueDrag = false
        }
    )
}
