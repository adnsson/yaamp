package adnsson.musicplayer.ui.components.buttons

import androidx.compose.animation.core.*
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IconTooltipWrapper(
    tooltipText: String?,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    if (!enabled || tooltipText.isNullOrBlank()) {
        content()
    } else {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
            tooltip = {
                PlainTooltip(shape = CircleShape) {
                    Text(
                        text = tooltipText,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            },
            state = rememberTooltipState()
        ) {
            content()
        }
    }
}
