package adnsson.musicplayer.ui.components.lyrics

import adnsson.musicplayer.R
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private const val IDLE_ALPHA = 0.35f
private const val IDLE_DELAY_MS = 2000L

/** Play/pause melayang di layar lirik; memudar saat tidak disentuh agar teks tetap terbaca. */
@Composable
internal fun LyricsPlayPauseButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    var clicks by remember { mutableIntStateOf(0) }
    var active by remember { mutableStateOf(false) }
    LaunchedEffect(pressed, clicks) {
        if (pressed || clicks > 0) {
            active = true
            if (!pressed) {
                delay(IDLE_DELAY_MS)
                active = false
            }
        }
    }
    val buttonAlpha by animateFloatAsState(
        targetValue = if (active) 1f else IDLE_ALPHA,
        animationSpec = tween(if (active) 100 else 400),
        label = "lyrics_play_alpha"
    )
    // Ukuran dan bentuk mengikuti tombol play di Now Playing.
    val width by animateDpAsState(
        targetValue = if (pressed) 84.dp else 68.dp,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 420f),
        label = "lyrics_play_width"
    )
    val corner by animateDpAsState(
        targetValue = if (pressed) 22.dp else 34.dp,
        label = "lyrics_play_corner"
    )
    FilledIconButton(
        onClick = {
            clicks++
            onClick()
        },
        interactionSource = interaction,
        shape = RoundedCornerShape(corner),
        modifier = modifier
            .graphicsLayer { alpha = buttonAlpha }
            .width(width)
            .height(68.dp)
    ) {
        Icon(
            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = stringResource(R.string.play_pause_desc),
            modifier = Modifier.size(36.dp)
        )
    }
}
