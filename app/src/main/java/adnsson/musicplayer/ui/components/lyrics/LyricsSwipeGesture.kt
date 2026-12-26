package adnsson.musicplayer.ui.components.lyrics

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

fun Modifier.lyricsSwipeGesture(
    pagerOffset: Animatable<Float, AnimationVector1D>?,
    stepPx: Float,
    scope: CoroutineScope,
    onClose: () -> Unit
): Modifier = this
    .pointerInput(pagerOffset, stepPx) {
        var totalDx = 0f
        var isHorizontalSwipe: Boolean? = null

        detectDragGestures(
            onDragStart = {
                totalDx = 0f
                isHorizontalSwipe = null
            },
            onDrag = { change, dragAmount ->
                if (isHorizontalSwipe == null && (abs(dragAmount.x) > 10f || abs(dragAmount.y) > 10f)) {
                    isHorizontalSwipe = abs(dragAmount.x) > abs(dragAmount.y)
                }
                if (isHorizontalSwipe == true) {
                    change.consume()
                    totalDx += dragAmount.x
                    val pager = pagerOffset
                    val step = if (stepPx > 1f) stepPx else size.width.toFloat().coerceAtLeast(1f)
                    if (pager != null) {
                        val nextPos = (pager.value - dragAmount.x / step).coerceIn(1f, 2f)
                        scope.launch { pager.snapTo(nextPos) }
                    }
                }
            },
            onDragEnd = {
                val threshold = 75f
                if (isHorizontalSwipe == true) {
                    val pager = pagerOffset
                    if (pager != null) {
                        val goToNowPlaying = totalDx > threshold || pager.value <= 1.55f
                        scope.launch {
                            pager.animateTo(
                                targetValue = if (goToNowPlaying) 1f else 2f,
                                animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f)
                            )
                        }
                    } else if (totalDx > threshold) {
                        onClose()
                    }
                }
                isHorizontalSwipe = null
            },
            onDragCancel = {
                val pager = pagerOffset
                if (pager != null && isHorizontalSwipe == true) {
                    scope.launch {
                        pager.animateTo(
                            targetValue = 2f,
                            animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f)
                        )
                    }
                }
                isHorizontalSwipe = null
            }
        )
    }
