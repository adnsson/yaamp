package adnsson.musicplayer.ui.components.buttons

import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun LibraryCoupledActionButtons(
    primaryLabel: String,
    primaryIcon: ImageVector,
    onPrimaryClick: () -> Unit,
    secondaryLabel: String,
    secondaryIcon: ImageVector,
    onSecondaryClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primaryEnabled: Boolean = enabled,
    secondaryEnabled: Boolean = enabled,
    primaryOnEnd: Boolean = false,
    actionDelayMs: Long = PILL_PLAY_SHUFFLE_ANIM_MS,
    iconOnly: Boolean = false,
    height: Dp = 42.dp
) {
    val scope = rememberCoroutineScope()
    val leftInteraction = remember { MutableInteractionSource() }
    val rightInteraction = remember { MutableInteractionSource() }
    val leftPressed by leftInteraction.collectIsPressedAsState()
    val rightPressed by rightInteraction.collectIsPressedAsState()

    val colors = MaterialTheme.colorScheme
    val leftLabel = if (primaryOnEnd) secondaryLabel else primaryLabel
    val leftIcon = if (primaryOnEnd) secondaryIcon else primaryIcon
    val leftOnClick = if (primaryOnEnd) onSecondaryClick else onPrimaryClick
    val leftEnabled = if (primaryOnEnd) secondaryEnabled else primaryEnabled
    val leftContainerColor = if (primaryOnEnd) colors.secondaryContainer else colors.primaryContainer
    val leftContentColor = if (primaryOnEnd) colors.onSecondaryContainer else colors.onPrimaryContainer

    val rightLabel = if (primaryOnEnd) primaryLabel else secondaryLabel
    val rightIcon = if (primaryOnEnd) primaryIcon else secondaryIcon
    val rightOnClick = if (primaryOnEnd) onPrimaryClick else onSecondaryClick
    val rightEnabled = if (primaryOnEnd) primaryEnabled else secondaryEnabled
    val rightContainerColor = if (primaryOnEnd) colors.primaryContainer else colors.secondaryContainer
    val rightContentColor = if (primaryOnEnd) colors.onPrimaryContainer else colors.onSecondaryContainer

    // -1 = kiri, 1 = kanan, 0 = netral
    var activePulse by remember { mutableIntStateOf(0) }
    var animJob by remember { mutableStateOf<Job?>(null) }

    val triggerPulse: (Int, () -> Unit) -> Unit = { side, action ->
        if (activePulse == 0 && animJob?.isActive != true) {
            animJob = scope.launch {
                activePulse = side
                delay(actionDelayMs)
                action()
                delay(PILL_RELEASE_SETTLE_MS)
                if (activePulse == side) activePulse = 0
            }
        }
    }

    val activeSide = when {
        activePulse != 0 -> activePulse
        leftPressed && leftEnabled -> -1
        rightPressed && rightEnabled -> 1
        else -> 0
    }

    val padSpec = spring<Dp>(
        dampingRatio = 0.62f,
        stiffness = 600f
    )
    val cornerSpec = spring<Dp>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = 580f
    )

    val leftStartPad by animateDpAsState(
        targetValue = when (activeSide) {
            -1 -> 22.dp
            1 -> 10.dp
            else -> Dimens.Space16
        },
        animationSpec = padSpec,
        label = "coupled_left_start_pad"
    )
    val leftEndPad by animateDpAsState(
        targetValue = when (activeSide) {
            -1 -> 20.dp
            1 -> 8.dp
            else -> Dimens.Space14
        },
        animationSpec = padSpec,
        label = "coupled_left_end_pad"
    )
    val rightStartPad by animateDpAsState(
        targetValue = when (activeSide) {
            1 -> 20.dp
            -1 -> 8.dp
            else -> Dimens.Space14
        },
        animationSpec = padSpec,
        label = "coupled_right_start_pad"
    )
    val rightEndPad by animateDpAsState(
        targetValue = when (activeSide) {
            1 -> 22.dp
            -1 -> 10.dp
            else -> Dimens.Space16
        },
        animationSpec = padSpec,
        label = "coupled_right_end_pad"
    )

    val leftInnerCorner by animateDpAsState(
        targetValue = if (activeSide == -1) 20.dp else 12.dp,
        animationSpec = cornerSpec,
        label = "coupled_left_corner"
    )
    val rightInnerCorner by animateDpAsState(
        targetValue = if (activeSide == 1) 20.dp else 12.dp,
        animationSpec = cornerSpec,
        label = "coupled_right_corner"
    )

    val leftShape = RoundedCornerShape(
        topStart = CornerSize(50),
        bottomStart = CornerSize(50),
        topEnd = CornerSize(leftInnerCorner),
        bottomEnd = CornerSize(leftInnerCorner)
    )
    val rightShape = RoundedCornerShape(
        topStart = CornerSize(rightInnerCorner),
        bottomStart = CornerSize(rightInnerCorner),
        topEnd = CornerSize(50),
        bottomEnd = CornerSize(50)
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space2),
        modifier = modifier
    ) {
        Surface(
            shape = leftShape,
            color = leftContainerColor,
            tonalElevation = Dimens.Space1,
            modifier = Modifier
                .graphicsLayer { alpha = if (leftEnabled) 1f else 0.5f }
                .height(height)
                .clip(leftShape)
                .clickable(
                    enabled = leftEnabled,
                    interactionSource = leftInteraction,
                    indication = ripple()
                ) {
                    triggerPulse(-1, leftOnClick)
                }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = leftStartPad, end = leftEndPad)
            ) {
                Icon(
                    imageVector = leftIcon,
                    contentDescription = leftLabel,
                    tint = leftContentColor,
                    modifier = Modifier.size(Dimens.Space18)
                )
                if (!iconOnly) {
                    Spacer(modifier = Modifier.width(Dimens.Space6))
                    Text(
                        text = leftLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = leftContentColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Surface(
            shape = rightShape,
            color = rightContainerColor,
            tonalElevation = Dimens.Space1,
            modifier = Modifier
                .graphicsLayer { alpha = if (rightEnabled) 1f else 0.5f }
                .height(height)
                .clip(rightShape)
                .clickable(
                    enabled = rightEnabled,
                    interactionSource = rightInteraction,
                    indication = ripple()
                ) {
                    triggerPulse(1, rightOnClick)
                }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = rightStartPad, end = rightEndPad)
            ) {
                Icon(
                    imageVector = rightIcon,
                    contentDescription = rightLabel,
                    tint = rightContentColor,
                    modifier = Modifier.size(Dimens.Space18)
                )
                if (!iconOnly) {
                    Spacer(modifier = Modifier.width(Dimens.Space6))
                    Text(
                        text = rightLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = rightContentColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
