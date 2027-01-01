package adnsson.musicplayer.ui.components.player

import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.formatDuration
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.max
import kotlinx.coroutines.flow.StateFlow

@Composable
internal fun NowPlayingProgressSection(
    positionFlow: StateFlow<Long>,
    durationMs: Long,
    isPlaying: Boolean,
    specs: Triple<String, String, String>,
    isBitPerfectActive: Boolean,
    pillInactiveBg: Color,
    pillInactiveContent: Color,
    pillActiveBg: Color,
    pillActiveContent: Color,
    onSeek: (Float) -> Unit,
    onOpenDetail: () -> Unit
) {
    val positionMs by positionFlow.collectAsState()
    val progress = if (durationMs > 0) positionMs.toFloat() / durationMs else 0f
    val pillBg by animateColorAsState(
        targetValue = if (isBitPerfectActive) pillActiveBg else pillInactiveBg,
        animationSpec = tween(250),
        label = "audio_spec_pill_bg"
    )
    val pillContentColor by animateColorAsState(
        targetValue = if (isBitPerfectActive) pillActiveContent else pillInactiveContent,
        animationSpec = tween(250),
        label = "audio_spec_pill_content"
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        BeatWaveLineSeekBar(
            progress = progress,
            isPlaying = isPlaying,
            onSeek = onSeek
        )

        Layout(
            content = {
                Text(
                    text = formatDuration(positionMs),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )

                Surface(
                    onClick = onOpenDetail,
                    shape = CircleShape,
                    color = pillBg,
                    contentColor = pillContentColor
                ) {
                    Text(
                        text = "${specs.first} • ${specs.second} • ${specs.third}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = Dimens.Space12, vertical = Dimens.Space4)
                    )
                }

                Text(
                    text = formatDuration(durationMs),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Dimens.Space4)
        ) { measurables, constraints ->
            val spacingPx = Dimens.Space8.roundToPx()
            val posMeasurable = measurables[0]
            val pillMeasurable = measurables[1]
            val durMeasurable = measurables[2]

            val posPlaceable = posMeasurable.measure(constraints.copy(minWidth = 0))
            val durPlaceable = durMeasurable.measure(constraints.copy(minWidth = 0))

            val halfWidth = constraints.maxWidth / 2
            val leftUsed = posPlaceable.width + spacingPx
            val rightUsed = durPlaceable.width + spacingPx
            val maxHalfSpan = (halfWidth - max(leftUsed, rightUsed)).coerceAtLeast(0)
            val maxPillWidth = (maxHalfSpan * 2).coerceAtLeast(0)

            val pillPlaceable = pillMeasurable.measure(
                constraints.copy(minWidth = 0, maxWidth = maxPillWidth)
            )

            val layoutHeight = maxOf(posPlaceable.height, pillPlaceable.height, durPlaceable.height)
            layout(constraints.maxWidth, layoutHeight) {
                posPlaceable.placeRelative(
                    x = 0,
                    y = (layoutHeight - posPlaceable.height) / 2
                )
                pillPlaceable.placeRelative(
                    x = ((constraints.maxWidth - pillPlaceable.width) / 2).coerceAtLeast(0),
                    y = (layoutHeight - pillPlaceable.height) / 2
                )
                durPlaceable.placeRelative(
                    x = (constraints.maxWidth - durPlaceable.width).coerceAtLeast(0),
                    y = (layoutHeight - durPlaceable.height) / 2
                )
            }
        }
    }
}
