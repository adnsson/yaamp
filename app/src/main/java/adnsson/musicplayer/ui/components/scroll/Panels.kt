package adnsson.musicplayer.ui.components.scroll

import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.core.*
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp

@Composable
fun Modifier.scrollableRoundedPanel(
    listState: LazyListState,
    panelStartKey: Any = "panel_start",
    topCornerRadius: Dp = Dimens.Space32,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.95f)
): Modifier {
    return this.drawBehind {
        val info = listState.layoutInfo
        val panelItem = info.visibleItemsInfo.firstOrNull { it.key == panelStartKey }
        val contentTop = info.beforeContentPadding.toFloat()
        val topPx = when {
            panelItem != null -> (panelItem.offset + contentTop).coerceAtLeast(0f)
            listState.firstVisibleItemIndex == 0 -> size.height
            else -> 0f
        }
        if (topPx < size.height) {
            val radiusPx = topCornerRadius.toPx()
            val path = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = 0f,
                        top = topPx,
                        right = size.width,
                        bottom = size.height + radiusPx,
                        topLeftCornerRadius = CornerRadius(radiusPx, radiusPx),
                        topRightCornerRadius = CornerRadius(radiusPx, radiusPx)
                    )
                )
            }
            drawPath(path = path, color = containerColor)
        }
    }
}
