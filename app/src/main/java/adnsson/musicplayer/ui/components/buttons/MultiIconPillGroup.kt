package adnsson.musicplayer.ui.components.buttons

import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class PillIconAction(
    val icon: ImageVector,
    val contentDescription: String,
    val tint: Color? = null,
    val showTooltip: Boolean = true,
    val actionDelayMs: Long = PILL_MODAL_ACTION_ANIM_MS,
    val onClick: () -> Unit
)

@Composable
fun MultiIconPillGroup(
    actions: List<PillIconAction>,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh
) {
    val isSingle = actions.size <= 1
    val scope = rememberCoroutineScope()
    val interactions = remember(actions.size) { List(actions.size) { MutableInteractionSource() } }
    val pressedStates = interactions.map { it.collectIsPressedAsState().value }
    var activePulseIndex by remember(actions.size) { mutableIntStateOf(-1) }
    var animJob by remember(actions.size) { mutableStateOf<Job?>(null) }

    val pressedIndex = pressedStates.indexOfFirst { it }
    val activeIndex = when {
        activePulseIndex >= 0 -> activePulseIndex
        pressedIndex >= 0 -> pressedIndex
        else -> -1
    }

    val widthSpec = spring<Dp>(
        dampingRatio = 0.62f,
        stiffness = 600f
    )

    Surface(
        shape = CircleShape,
        color = containerColor,
        tonalElevation = Dimens.Space2,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = Dimens.Space6, vertical = Dimens.Space2)
        ) {
            actions.forEachIndexed { index, action ->
                val targetWidth = when {
                    isSingle -> 38.dp
                    activeIndex == index -> 48.dp
                    activeIndex >= 0 -> 33.dp
                    else -> 38.dp
                }
                val animatedWidth by animateDpAsState(
                    targetValue = targetWidth,
                    animationSpec = widthSpec,
                    label = "multi_pill_width_$index"
                )

                SpinningIconButton(
                    icon = action.icon,
                    contentDescription = action.contentDescription,
                    onClick = {
                        if (activePulseIndex >= 0 || animJob?.isActive == true) return@SpinningIconButton
                        animJob = scope.launch {
                            activePulseIndex = index
                            delay(action.actionDelayMs)
                            action.onClick()
                            delay(PILL_RELEASE_SETTLE_MS)
                            if (activePulseIndex == index) activePulseIndex = -1
                        }
                    },
                    tint = action.tint ?: MaterialTheme.colorScheme.onSurfaceVariant,
                    showTooltip = action.showTooltip,
                    enableSpin = isSingle,
                    interactionSource = interactions[index],
                    modifier = Modifier.width(animatedWidth)
                )
                if (index < actions.lastIndex) {
                    VerticalDivider(
                        modifier = Modifier
                            .height(Dimens.Space18)
                            .padding(horizontal = Dimens.Space2),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
            }
        }
    }
}
