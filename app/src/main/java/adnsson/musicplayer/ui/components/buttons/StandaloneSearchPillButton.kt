package adnsson.musicplayer.ui.components.buttons

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.ui.text.font.FontWeight
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun StandaloneSearchPillButton(
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    count: Int? = null
) {
    val scope = rememberCoroutineScope()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var pulseActive by remember { mutableStateOf(false) }
    val engaged = isPressed || pulseActive

    val containerColor by animateColorAsState(
        targetValue = if (isActive) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        },
        label = "search_pill_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (isActive) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSecondaryContainer
        },
        label = "search_pill_tint"
    )
    val cornerRadius by animateDpAsState(
        targetValue = if (engaged) 14.dp else 21.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 580f),
        label = "search_pill_corner"
    )
    val scale by animateFloatAsState(
        targetValue = if (engaged) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 600f),
        label = "search_pill_scale"
    )

    val searchButton: @Composable () -> Unit = {
        Surface(
            shape = RoundedCornerShape(cornerRadius),
            color = containerColor,
            tonalElevation = Dimens.Space2,
            modifier = Modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(Dimens.Space2)
            ) {
                SpinningIconButton(
                    icon = Icons.Rounded.Search,
                    contentDescription = contentDescription,
                    onClick = {
                        if (pulseActive) return@SpinningIconButton
                        scope.launch {
                            pulseActive = true
                            delay(PILL_MODAL_ACTION_ANIM_MS)
                            onClick()
                            delay(PILL_RELEASE_SETTLE_MS)
                            pulseActive = false
                        }
                    },
                    tint = iconTint,
                    showTooltip = contentDescription != null,
                    enableSpin = true,
                    interactionSource = interactionSource
                )
            }
        }
    }

    if (count == null) {
        Box(modifier = modifier) { searchButton() }
        return
    }

    Surface(
        shape = CircleShape,
        color = containerColor,
        tonalElevation = Dimens.Space2,
        modifier = modifier
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = iconTint,
                maxLines = 1,
                modifier = Modifier.padding(start = Dimens.Space14, end = Dimens.Space8)
            )
            VerticalDivider(
                modifier = Modifier
                    .height(Dimens.Space18)
                    .padding(end = Dimens.Space4),
                color = iconTint.copy(alpha = 0.3f)
            )
            searchButton()
        }
    }
}
