package adnsson.musicplayer.ui.components.equalizer

import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
internal fun EqBandFaderColumn(
    freqLabel: String,
    dbValue: Float,
    enabled: Boolean,
    onDbChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val trackBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val thumbSurface = MaterialTheme.colorScheme.surface
    val density = LocalDensity.current
    val trackHeightDp = 164.dp
    val trackHeightPx = with(density) { trackHeightDp.toPx() }
    val currentDb by rememberUpdatedState(dbValue)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        val rounded = dbValue.roundToInt()
        Text(
            text = if (rounded > 0) "+$rounded" else "$rounded",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (rounded != 0) FontWeight.Bold else FontWeight.Normal,
            color = if (enabled && rounded != 0) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1
        )

        Spacer(modifier = Modifier.height(Dimens.Space6))

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(26.dp)
                .height(trackHeightDp)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(
                        onDoubleTap = { onDbChange(0f) },
                        onTap = { offset ->
                            val frac = 1f - (offset.y / trackHeightPx).coerceIn(0f, 1f)
                            val newDb = ((frac * 30f) - 15f).coerceIn(-15f, 15f)
                            onDbChange((newDb * 2f).roundToInt() / 2f)
                        }
                    )
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    var dragDb = currentDb
                    detectVerticalDragGestures(
                        onDragStart = { dragDb = currentDb },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            val deltaDb = -(dragAmount / trackHeightPx) * 30f
                            dragDb = (dragDb + deltaDb).coerceIn(-15f, 15f)
                            onDbChange((dragDb * 2f).roundToInt() / 2f)
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerX = size.width / 2f
                val midY = size.height / 2f
                val norm = (dbValue.coerceIn(-15f, 15f) / 15f)
                val thumbY = midY - (norm * (midY - 8.dp.toPx()))
                val alpha = if (enabled) 1f else 0.4f

                drawLine(
                    color = trackBg,
                    start = Offset(centerX, 6.dp.toPx()),
                    end = Offset(centerX, size.height - 6.dp.toPx()),
                    strokeWidth = 5.dp.toPx(),
                    cap = StrokeCap.Round
                )

                drawLine(
                    color = primaryColor.copy(alpha = alpha),
                    start = Offset(centerX, midY),
                    end = Offset(centerX, thumbY),
                    strokeWidth = 5.dp.toPx(),
                    cap = StrokeCap.Round
                )

                drawCircle(
                    color = primaryColor.copy(alpha = alpha),
                    radius = 7.dp.toPx(),
                    center = Offset(centerX, thumbY)
                )
                drawCircle(
                    color = thumbSurface,
                    radius = 3.dp.toPx(),
                    center = Offset(centerX, thumbY)
                )
            }
        }

        Spacer(modifier = Modifier.height(Dimens.Space6))

        Text(
            text = freqLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}
