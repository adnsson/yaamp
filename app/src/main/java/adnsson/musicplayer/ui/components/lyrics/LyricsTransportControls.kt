package adnsson.musicplayer.ui.components.lyrics

import adnsson.musicplayer.ui.components.player.CoupledMiniTransportControls
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay

private const val IDLE_ALPHA = 0.35f
private const val IDLE_DELAY_MS = 2000L

/** Kontrol prev/play/next di layar lirik; memudar saat tidak disentuh agar teks tetap terbaca. */
@Composable
internal fun LyricsTransportControls(
    isPlaying: Boolean,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    var touching by remember { mutableStateOf(false) }
    var touches by remember { mutableIntStateOf(0) }
    var active by remember { mutableStateOf(false) }
    LaunchedEffect(touching, touches) {
        if (touches == 0) return@LaunchedEffect
        active = true
        if (!touching) {
            delay(IDLE_DELAY_MS)
            active = false
        }
    }
    val controlsAlpha by animateFloatAsState(
        targetValue = if (active) 1f else IDLE_ALPHA,
        animationSpec = tween(if (active) 100 else 400),
        label = "lyrics_controls_alpha"
    )

    // Warna pill mengikuti mini player, termasuk di tema terang.
    val colors = MaterialTheme.colorScheme
    val isLightMode = colors.surface.luminance() >= 0.5f

    Box(
        modifier = modifier
            .graphicsLayer { alpha = controlsAlpha }
            // Hanya mengamati sentuhan; klik tetap diterima tombol di dalamnya.
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    touches++
                    touching = true
                    try {
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                        } while (event.changes.any { it.pressed })
                    } finally {
                        touching = false
                    }
                }
            }
    ) {
        CoupledMiniTransportControls(
            isPlaying = isPlaying,
            containerColor = if (isLightMode) colors.secondaryContainer else colors.surfaceContainerHighest,
            iconTint = if (isLightMode) colors.onSecondaryContainer else colors.onSurface,
            dividerColor = colors.outlineVariant.copy(alpha = if (isLightMode) 0.75f else 1f),
            onPrev = onPrev,
            onPlayPause = onPlayPause,
            onNext = onNext
        )
    }
}
