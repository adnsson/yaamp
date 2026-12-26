package adnsson.musicplayer.ui.components.buttons

import adnsson.musicplayer.R
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun CoupledMatchActionButtons(
    expanded: Boolean,
    applied: Boolean,
    canApply: Boolean,
    onToggleExpanded: () -> Unit,
    onApply: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val leftInteraction = remember { MutableInteractionSource() }
    val rightInteraction = remember { MutableInteractionSource() }
    val leftPressed by leftInteraction.collectIsPressedAsState()
    val rightPressed by rightInteraction.collectIsPressedAsState()
    var activePulse by remember { mutableIntStateOf(0) }
    var animJob by remember { mutableStateOf<Job?>(null) }
    val triggerPulse: (Int, () -> Unit) -> Unit = { side, action ->
        if (activePulse == 0 && animJob?.isActive != true) {
            animJob = scope.launch {
                activePulse = side
                delay(70L)
                action()
                delay(35L)
                if (activePulse == side) activePulse = 0
            }
        }
    }
    val activeSide = when {
        activePulse != 0 -> activePulse
        leftPressed -> -1
        rightPressed && canApply && !applied -> 1
        else -> 0
    }
    val cornerSpec = spring<Dp>(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 580f)
    val padSpec = spring<Dp>(dampingRatio = 0.62f, stiffness = 600f)
    val leftInnerCorner by animateDpAsState(
        targetValue = if (activeSide == -1) 20.dp else 10.dp,
        animationSpec = cornerSpec,
        label = "match_left_corner"
    )
    val rightInnerCorner by animateDpAsState(
        targetValue = if (activeSide == 1) 20.dp else 10.dp,
        animationSpec = cornerSpec,
        label = "match_right_corner"
    )
    val leftPad by animateDpAsState(
        targetValue = if (activeSide == -1) 18.dp else 14.dp,
        animationSpec = padSpec,
        label = "match_left_pad"
    )
    val rightPad by animateDpAsState(
        targetValue = if (activeSide == 1) 18.dp else 14.dp,
        animationSpec = padSpec,
        label = "match_right_pad"
    )
    val leftShape = RoundedCornerShape(
        topStart = CornerSize(50),
        topEnd = CornerSize(leftInnerCorner),
        bottomEnd = CornerSize(leftInnerCorner),
        bottomStart = CornerSize(50)
    )
    val rightShape = RoundedCornerShape(
        topStart = CornerSize(rightInnerCorner),
        topEnd = CornerSize(50),
        bottomEnd = CornerSize(50),
        bottomStart = CornerSize(rightInnerCorner)
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            shape = leftShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier
                .weight(1f)
                .height(40.dp)
                .clip(leftShape)
                .clickable(
                    interactionSource = leftInteraction,
                    indication = ripple()
                ) {
                    triggerPulse(-1, onToggleExpanded)
                }
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = leftPad)
            ) {
                Text(
                    text = stringResource(if (expanded) R.string.tag_show_less else R.string.tag_show_more),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        val applyEnabled = canApply && !applied
        Surface(
            shape = rightShape,
            color = if (applyEnabled) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
            },
            contentColor = if (applyEnabled) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier
                .weight(1f)
                .height(40.dp)
                .clip(rightShape)
                .clickable(
                    enabled = applyEnabled,
                    interactionSource = rightInteraction,
                    indication = ripple()
                ) {
                    triggerPulse(1, onApply)
                }
        ) {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = rightPad)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(if (applied) R.string.tag_applied else R.string.tag_apply),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
