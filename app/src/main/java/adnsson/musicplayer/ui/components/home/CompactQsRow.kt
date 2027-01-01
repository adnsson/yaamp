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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal class CompactQsItem(
    val icon: ImageVector,
    val contentDescription: String,
    val label: String = contentDescription,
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

    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Space8)) {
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
        targetValue = when {
            isPressed && item.enabled -> Dimens.Space16
            !item.isHighlighted -> 36.dp // tidak aktif: bulat / kapsul
            else -> 20.dp                // aktif: rounded square
        },
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 420f),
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
            .height(72.dp)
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
                .padding(horizontal = Dimens.Space6)
        ) {
            Icon(
                item.icon,
                contentDescription = item.contentDescription,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}
