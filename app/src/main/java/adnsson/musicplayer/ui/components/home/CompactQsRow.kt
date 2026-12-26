package adnsson.musicplayer.ui.components.home

import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal class CompactQsItem(
    val icon: ImageVector,
    val contentDescription: String,
    val enabled: Boolean = true,
    val isHighlighted: Boolean = false,
    val onClick: () -> Unit,
    val onLongClick: (() -> Unit)? = null
)

@Composable
internal fun CompactQsRow(items: List<CompactQsItem>) {
    val scope = rememberCoroutineScope()
    val interactions = remember(items.size) { List(items.size) { MutableInteractionSource() } }
    var pulse by remember { mutableIntStateOf(-1) }
    var isBusy by remember { mutableStateOf(false) }
    val pressed = interactions.map { it.collectIsPressedAsState().value }
    val active = items.indices.firstOrNull { (pressed[it] || pulse == it) && items[it].enabled }

    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Space10)) {
        items.forEachIndexed { index, item ->
            val weight by animateFloatAsState(
                targetValue = when (active) {
                    null -> 1f
                    index -> 1.3f
                    else -> 0.9f
                },
                animationSpec = spring(dampingRatio = 0.62f, stiffness = 420f),
                label = "compact_qs_weight"
            )
            CompactQsTile(
                item = item,
                interactionSource = interactions[index],
                modifier = Modifier.weight(weight),
                onClick = {
                    if (!isBusy) {
                        isBusy = true
                        scope.launch {
                            pulse = index
                            delay(80L)
                            pulse = -1
                            delay(20L)
                            item.onClick()
                            isBusy = false
                        }
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactQsTile(
    item: CompactQsItem,
    interactionSource: MutableInteractionSource,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (isPressed && item.enabled) Dimens.Space16 else Dimens.Space24,
        label = "compact_qs_corner"
    )
    val shape = RoundedCornerShape(corner)
    val colors = MaterialTheme.colorScheme

    val containerColor = when {
        !item.enabled -> colors.surfaceContainerHighest.copy(alpha = 0.5f)
        item.isHighlighted -> colors.primary
        else -> colors.surfaceContainerHighest
    }
    val contentColor = when {
        !item.enabled -> colors.onSurface.copy(alpha = 0.38f)
        item.isHighlighted -> colors.onPrimary
        else -> colors.onSurface
    }

    Surface(
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier
            .height(64.dp)
            .clip(shape)
            .combinedClickable(
                enabled = item.enabled,
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick,
                onLongClick = item.onLongClick
            )
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = Dimens.Space4)
        ) {
            Icon(item.icon, contentDescription = item.contentDescription, modifier = Modifier.size(24.dp))
        }
    }
}
