package adnsson.musicplayer.ui.components.buttons

import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class PillTextAction(
    val label: String,
    val icon: ImageVector,
    val isAccent: Boolean = false,
    val actionDelayMs: Long = PILL_MODAL_ACTION_ANIM_MS,
    val onClick: () -> Unit
)

@Composable
fun UnifiedTextPillGroup(
    actions: List<PillTextAction>,
    modifier: Modifier = Modifier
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

    val padSpec = spring<Dp>(
        dampingRatio = 0.62f,
        stiffness = 600f
    )
    val cornerSpec = spring<Dp>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = 580f
    )

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = Dimens.Space2,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = Dimens.Space6, vertical = Dimens.Space4)
        ) {
            actions.forEachIndexed { index, action ->
                var spinTarget by remember { mutableFloatStateOf(0f) }
                val animatedRotation by animateFloatAsState(
                    targetValue = spinTarget,
                    animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
                    label = "pill_txt_spin_$index"
                )
                val targetHorizPad = when {
                    isSingle -> Dimens.Space12
                    activeIndex == index -> 18.dp
                    activeIndex >= 0 -> 7.dp
                    else -> Dimens.Space12
                }
                val horizontalPad by animateDpAsState(
                    targetValue = targetHorizPad,
                    animationSpec = padSpec,
                    label = "pill_txt_pad_$index"
                )
                val cornerRadius by animateDpAsState(
                    targetValue = if (!isSingle && activeIndex == index) 12.dp else 20.dp,
                    animationSpec = cornerSpec,
                    label = "pill_txt_corner_$index"
                )
                val shape = RoundedCornerShape(cornerRadius)

                val bg = if (action.isAccent) MaterialTheme.colorScheme.primary else Color.Transparent
                val fg = if (action.isAccent) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface

                Surface(
                    shape = shape,
                    color = bg,
                    modifier = Modifier
                        .clip(shape)
                        .clickable(
                            interactionSource = interactions[index],
                            indication = ripple()
                        ) {
                            if (activePulseIndex >= 0 || animJob?.isActive == true) return@clickable
                            animJob = scope.launch {
                                activePulseIndex = index
                                if (isSingle) spinTarget += 360f
                                val waitMs = if (isSingle) PILL_SPIN_ANIM_SETTLE_MS else action.actionDelayMs
                                delay(waitMs)
                                action.onClick()
                                delay(PILL_RELEASE_SETTLE_MS)
                                if (activePulseIndex == index) activePulseIndex = -1
                            }
                        }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = horizontalPad, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = action.icon,
                            contentDescription = action.label,
                            tint = fg,
                            modifier = Modifier
                                .size(Dimens.Space18)
                                .graphicsLayer {
                                    if (isSingle) rotationZ = animatedRotation
                                }
                        )
                        Spacer(modifier = Modifier.width(Dimens.Space6))
                        Text(
                            text = action.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = fg,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (index < actions.lastIndex) {
                    VerticalDivider(
                        modifier = Modifier
                            .height(Dimens.Space18)
                            .padding(horizontal = Dimens.Space4),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
            }
        }
    }
}
