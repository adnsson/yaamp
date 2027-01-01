package adnsson.musicplayer.ui.components.player

import adnsson.musicplayer.player.PlayerController
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

val LocalSeekPlayer = staticCompositionLocalOf<PlayerController?> { null }

private const val HOLD_DELAY_MS = 400L
private const val MIN_SEEK_RATE = 5f
private const val MAX_SEEK_RATE = 25f
private const val RAMP_SECONDS = 3f

@Composable
fun rememberHoldToSeek(
    interactionSource: InteractionSource,
    direction: Int,
    onClick: () -> Unit
): () -> Unit {
    val player = LocalSeekPlayer.current
    val haptics = LocalHapticFeedback.current
    val currentOnClick by rememberUpdatedState(onClick)
    val held = remember { mutableStateOf(false) }

    LaunchedEffect(interactionSource, player) {
        interactionSource.interactions.collectLatest { interaction ->
            if (interaction !is PressInteraction.Press) return@collectLatest
            held.value = false
            if (player == null) return@collectLatest
            delay(HOLD_DELAY_MS)
            held.value = true
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)

            val songId = player.currentSong.value?.id
            var position = player.currentPositionMs.value.toDouble()
            var elapsed = 0f
            var last = withFrameNanos { it }
            while (player.currentSong.value?.id == songId) {
                val now = withFrameNanos { it }
                val seconds = (now - last) / 1_000_000_000f
                last = now
                elapsed += seconds
                val ramp = (elapsed / RAMP_SECONDS).coerceAtMost(1f)
                val rate = MIN_SEEK_RATE + (MAX_SEEK_RATE - MIN_SEEK_RATE) * ramp * ramp
                val end = (player.durationMs.value - 1000L).coerceAtLeast(0L).toDouble()
                position = (position + direction * rate * seconds * 1000f).coerceIn(0.0, end)
                player.seekTo(position.toLong())
            }
        }
    }

    return remember {
        {
            if (!held.value) currentOnClick()
            held.value = false
        }
    }
}
