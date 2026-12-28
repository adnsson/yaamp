package adnsson.musicplayer.ui.sheets

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Open/close progress of the queue sheet: 0f = hidden, 1f = fullscreen. */
@Stable
internal class QueueSheetState(private val scope: CoroutineScope) {
    var progress by mutableFloatStateOf(0f)
        private set
    var isOpen by mutableStateOf(false)
        private set
    var isDragging by mutableStateOf(false)
        private set
    var heightPx = 2400f

    val isVisible by derivedStateOf { isOpen || isDragging || progress > 0.001f }
    val isCovering by derivedStateOf { isOpen && !isDragging && progress >= 0.999f }

    private var settleJob: Job? = null

    fun open() {
        isOpen = true
        settle(1f)
    }

    fun close() {
        isOpen = false
        settle(0f)
    }

    fun startDrag() {
        settleJob?.cancel()
        isDragging = true
    }

    /** Positive [deltaY] moves the sheet down, following the finger 1:1. */
    fun dragBy(deltaY: Float) {
        if (isDragging) progress = (progress - deltaY / heightPx).coerceIn(0f, 1f)
    }

    /** Same thresholds as the Now Playing and mini player transition. */
    fun endDrag(velocityY: Float) {
        if (!isDragging) return
        val shouldOpen = if (isOpen) {
            progress > 0.76f && velocityY < 900f
        } else {
            progress > 0.16f || velocityY < -450f
        }
        isDragging = false
        if (shouldOpen) open() else close()
    }

    fun cancelDrag() {
        if (!isDragging) return
        isDragging = false
        settle(if (isOpen) 1f else 0f)
    }

    private fun settle(target: Float) {
        settleJob?.cancel()
        settleJob = scope.launch {
            animate(
                initialValue = progress,
                targetValue = target,
                animationSpec = spring(dampingRatio = 0.92f, stiffness = 420f, visibilityThreshold = 0.001f)
            ) { value, _ -> progress = value.coerceIn(0f, 1f) }
        }
    }
}
