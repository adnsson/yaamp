package adnsson.musicplayer.ui.components.player

import adnsson.musicplayer.R
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun CoupledUtilityControls(
    isShuffle: Boolean,
    repeatMode: Int,
    isSleepActive: Boolean,
    activeBg: Color,
    inactiveBg: Color,
    activeTint: Color,
    inactiveTint: Color,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenSleepTimer: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val shuffleInteraction = remember { MutableInteractionSource() }
    val repeatInteraction = remember { MutableInteractionSource() }
    val sleepInteraction = remember { MutableInteractionSource() }
    val shufflePressed by shuffleInteraction.collectIsPressedAsState()
    val repeatPressed by repeatInteraction.collectIsPressedAsState()
    val sleepPressed by sleepInteraction.collectIsPressedAsState()

    var activePulse by remember { mutableIntStateOf(0) }
    val triggerPulse: (Int, Boolean, () -> Unit) -> Unit = { id, delayAction, action ->
        if (delayAction) {
            scope.launch {
                activePulse = id
                delay(120L)
                activePulse = 0
                delay(60L)
                action()
            }
        } else {
            action()
            scope.launch {
                activePulse = id
                delay(140L)
                if (activePulse == id) activePulse = 0
            }
        }
    }

    val activeId = when {
        shufflePressed || activePulse == 1 -> 1
        repeatPressed || activePulse == 2 -> 2
        sleepPressed || activePulse == 3 -> 3
        else -> 0
    }

    val widthSpec = spring<Dp>(
        dampingRatio = 0.62f,
        stiffness = 420f
    )
    val shuffleWidth by animateDpAsState(
        targetValue = when (activeId) {
            1 -> 64.dp
            2, 3 -> 43.dp
            else -> 50.dp
        },
        animationSpec = widthSpec,
        label = "utility_shuffle_width"
    )
    val repeatWidth by animateDpAsState(
        targetValue = when (activeId) {
            2 -> 62.dp
            1, 3 -> 41.dp
            else -> 48.dp
        },
        animationSpec = widthSpec,
        label = "utility_repeat_width"
    )
    val sleepWidth by animateDpAsState(
        targetValue = when (activeId) {
            3 -> 64.dp
            1, 2 -> 43.dp
            else -> 50.dp
        },
        animationSpec = widthSpec,
        label = "utility_sleep_width"
    )

    val isRepeatActive = repeatMode != Player.REPEAT_MODE_OFF
    val repeatIcon = if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat

    val leftInnerCorner by animateDpAsState(
        targetValue = if (activeId == 1) 18.dp else 12.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "utility_left_corner"
    )
    val middleCorner by animateDpAsState(
        targetValue = if (activeId == 2) 21.dp else 12.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "utility_mid_corner"
    )
    val rightInnerCorner by animateDpAsState(
        targetValue = if (activeId == 3) 18.dp else 12.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "utility_right_corner"
    )

    val leftSegmentShape = RoundedCornerShape(
        topStart = CornerSize(50),
        bottomStart = CornerSize(50),
        topEnd = CornerSize(leftInnerCorner),
        bottomEnd = CornerSize(leftInnerCorner)
    )
    val middleSegmentShape = RoundedCornerShape(middleCorner)
    val rightSegmentShape = RoundedCornerShape(
        topStart = CornerSize(rightInnerCorner),
        bottomStart = CornerSize(rightInnerCorner),
        topEnd = CornerSize(50),
        bottomEnd = CornerSize(50)
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)
    ) {
        Surface(
            shape = leftSegmentShape,
            color = if (isShuffle) activeBg else inactiveBg,
            modifier = Modifier
                .width(shuffleWidth)
                .height(42.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = shuffleInteraction,
                        indication = ripple(),
                        onClick = { triggerPulse(1, false, onToggleShuffle) }
                    )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = stringResource(R.string.shuffle_action),
                    tint = if (isShuffle) activeTint else inactiveTint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Surface(
            shape = middleSegmentShape,
            color = if (isRepeatActive) activeBg else inactiveBg,
            modifier = Modifier
                .width(repeatWidth)
                .height(42.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = repeatInteraction,
                        indication = ripple(),
                        onClick = { triggerPulse(2, false, onCycleRepeat) }
                    )
            ) {
                Icon(
                    imageVector = repeatIcon,
                    contentDescription = stringResource(R.string.repeat_desc),
                    tint = if (isRepeatActive) activeTint else inactiveTint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Surface(
            shape = rightSegmentShape,
            color = if (isSleepActive) activeBg else inactiveBg,
            modifier = Modifier
                .width(sleepWidth)
                .height(42.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = sleepInteraction,
                        indication = ripple(),
                        onClick = { triggerPulse(3, true, onOpenSleepTimer) }
                    )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bedtime,
                    contentDescription = stringResource(R.string.sleep_timer),
                    tint = if (isSleepActive) activeTint else inactiveTint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
