package adnsson.musicplayer.ui.components.player

import adnsson.musicplayer.R
import adnsson.musicplayer.ui.components.buttons.IconTooltipWrapper
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun CoupledTransportControls(
    isPlaying: Boolean,
    containerColor: Color,
    iconTint: Color,
    dividerColor: Color,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val prevInteraction = remember { MutableInteractionSource() }
    val playInteraction = remember { MutableInteractionSource() }
    val nextInteraction = remember { MutableInteractionSource() }
    val prevPressed by prevInteraction.collectIsPressedAsState()
    val playPressed by playInteraction.collectIsPressedAsState()
    val nextPressed by nextInteraction.collectIsPressedAsState()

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
            1 -> 72.dp
            2 -> 48.dp
            3 -> 48.dp
            else -> 56.dp
        },
        animationSpec = widthSpec,
        label = "transport_prev_width"
    )
    val playWidth by animateDpAsState(
        targetValue = when (activeId) {
            2 -> 84.dp
            1, 3 -> 60.dp
            else -> 68.dp
        },
        animationSpec = widthSpec,
        label = "transport_play_width"
    )
    val nextWidth by animateDpAsState(
        targetValue = when (activeId) {
            3 -> 72.dp
            1, 2 -> 48.dp
            else -> 56.dp
        },
        animationSpec = widthSpec,
        label = "transport_next_width"
    )
    val playCorner by animateDpAsState(
        targetValue = if (activeId == 2) 22.dp else 34.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "transport_play_corner"
    )

    Surface(
        shape = CircleShape,
        color = containerColor,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = Dimens.Space12, vertical = Dimens.Space8)
        ) {
            IconTooltipWrapper(tooltipText = stringResource(R.string.prev_desc)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(prevWidth)
                        .height(56.dp)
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
                        modifier = Modifier.size(Dimens.Space32)
                    )
                }
            }
            VerticalDivider(
                modifier = Modifier
                    .height(Dimens.Space32)
                    .padding(horizontal = Dimens.Space8),
                color = dividerColor
            )
            IconTooltipWrapper(tooltipText = stringResource(R.string.play_pause_desc)) {
                FilledIconButton(
                    onClick = { triggerPulse(2, onPlayPause) },
                    interactionSource = playInteraction,
                    shape = RoundedCornerShape(playCorner),
                    modifier = Modifier
                        .width(playWidth)
                        .height(68.dp)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.play_pause_desc),
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
            VerticalDivider(
                modifier = Modifier
                    .height(Dimens.Space32)
                    .padding(horizontal = Dimens.Space8),
                color = dividerColor
            )
            IconTooltipWrapper(tooltipText = stringResource(R.string.next_desc)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(nextWidth)
                        .height(56.dp)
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
                        modifier = Modifier.size(Dimens.Space32)
                    )
                }
            }
        }
    }
}
