package adnsson.musicplayer.ui.components.buttons

import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SpinningIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    iconSize: Dp = Dimens.Space20,
    showTooltip: Boolean = true,
    enableSpin: Boolean = false,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() }
) {
    val scope = rememberCoroutineScope()
    val isPressed by interactionSource.collectIsPressedAsState()
    var rotationTarget by remember { mutableFloatStateOf(0f) }
    var isRunning by remember { mutableStateOf(false) }
    val animatedRotation by animateFloatAsState(
        targetValue = rotationTarget,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "icon_spin"
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed || isRunning) 0.86f else 1f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 620f),
        label = "icon_press_scale"
    )
    val isThreeDots = icon == Icons.Rounded.MoreVert || icon == Icons.Rounded.MoreHoriz

    IconTooltipWrapper(
        tooltipText = contentDescription,
        enabled = showTooltip && !isThreeDots
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .size(38.dp)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .clip(CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true, radius = 19.dp),
                    role = Role.Button,
                    onClick = {
                        if (isRunning) return@clickable
                        scope.launch {
                            isRunning = true
                            if (enableSpin) rotationTarget += 360f
                            delay(if (enableSpin) PILL_SPIN_ANIM_SETTLE_MS else PILL_MODAL_ACTION_ANIM_MS)
                            onClick()
                            delay(PILL_RELEASE_SETTLE_MS)
                            isRunning = false
                        }
                    }
                )
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier
                    .size(iconSize)
                    .graphicsLayer {
                        if (enableSpin) rotationZ = animatedRotation
                    }
            )
        }
    }
}
