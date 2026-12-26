package adnsson.musicplayer.ui.components.home

import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun CoupledQsRow(
    leftEnabled: Boolean,
    rightEnabled: Boolean,
    onLeftAction: () -> Unit,
    onRightAction: () -> Unit,
    leftContent: @Composable (Modifier, MutableInteractionSource, () -> Unit) -> Unit,
    rightContent: @Composable (Modifier, MutableInteractionSource, () -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    val leftInteraction = remember { MutableInteractionSource() }
    val rightInteraction = remember { MutableInteractionSource() }
    val leftPressed by leftInteraction.collectIsPressedAsState()
    val rightPressed by rightInteraction.collectIsPressedAsState()

    // -1 = kiri, 1 = kanan, 0 = netral
    var activePulse by remember { mutableIntStateOf(0) }
    var isNavigating by remember { mutableStateOf(false) }

    val triggerClick: (Int, () -> Unit) -> Unit = { side, action ->
        if (!isNavigating) {
            isNavigating = true
            scope.launch {
                activePulse = side
                delay(80L)
                activePulse = 0
                delay(20L)
                action()
                isNavigating = false
            }
        }
    }

    val isLeftExpanded = (leftPressed || activePulse == -1) && leftEnabled
    val isRightExpanded = (rightPressed || activePulse == 1) && rightEnabled

    val targetLeftWeight = when {
        isLeftExpanded && !isRightExpanded -> 1.15f
        isRightExpanded && !isLeftExpanded -> 0.85f
        else -> 1f
    }
    val targetRightWeight = when {
        isRightExpanded && !isLeftExpanded -> 1.15f
        isLeftExpanded && !isRightExpanded -> 0.85f
        else -> 1f
    }

    val weightSpec = spring<Float>(
        dampingRatio = 0.62f,
        stiffness = 420f
    )
    val leftWeight by animateFloatAsState(
        targetValue = targetLeftWeight,
        animationSpec = weightSpec,
        label = "qs_left_weight"
    )
    val rightWeight by animateFloatAsState(
        targetValue = targetRightWeight,
        animationSpec = weightSpec,
        label = "qs_right_weight"
    )

    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Space10)) {
        leftContent(Modifier.weight(leftWeight), leftInteraction) {
            if (leftEnabled) triggerClick(-1, onLeftAction)
        }
        rightContent(Modifier.weight(rightWeight), rightInteraction) {
            if (rightEnabled) triggerClick(1, onRightAction)
        }
    }
}
