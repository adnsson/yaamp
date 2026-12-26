package adnsson.musicplayer.ui.components.lyrics

import adnsson.musicplayer.data.lyrics.LyricLine
import adnsson.musicplayer.model.LyricAlignment
import adnsson.musicplayer.model.LyricSettings
import adnsson.musicplayer.ui.components.artwork.appBlur
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

@Composable
fun SyncedLyricsList(
    songId: Any,
    lines: List<LyricLine>,
    isSynced: Boolean,
    activeLineIndex: Int,
    positionProvider: () -> Long,
    lyricSettings: LyricSettings,
    onSeekMs: (Long) -> Unit
) {
    val listState = rememberLazyListState()
    val configuration = LocalConfiguration.current
    val textColor = MaterialTheme.colorScheme.onSurface
    val lyricTextAlign = when (lyricSettings.alignment) {
        LyricAlignment.LEFT -> TextAlign.Start
        LyricAlignment.CENTER -> TextAlign.Center
        LyricAlignment.RIGHT -> TextAlign.End
    }
    val pivotX = when (lyricSettings.alignment) {
        LyricAlignment.LEFT -> 0f
        LyricAlignment.CENTER -> 0.5f
        LyricAlignment.RIGHT -> 1f
    }
    val fallbackHalfViewportDp = (configuration.screenHeightDp * 0.42f).dp

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val viewportHeightPx = constraints.maxHeight
        val halfViewportDp = if (viewportHeightPx > 0) {
            with(density) { (viewportHeightPx / 2f).toDp() }
        } else {
            fallbackHalfViewportDp
        }

        LaunchedEffect(activeLineIndex, viewportHeightPx) {
            if (activeLineIndex !in lines.indices || viewportHeightPx <= 0) {
                return@LaunchedEffect
            }
            fun activeInfo() = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.index == activeLineIndex }

            if (activeInfo() == null) {
                listState.scrollToItem(activeLineIndex)
            }
            val info = withTimeoutOrNull(500L) {
                snapshotFlow { activeInfo() }.filterNotNull().first()
            } ?: return@LaunchedEffect

            val layoutInfo = listState.layoutInfo
            val viewportCenter =
                (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
            val itemCenter = info.offset + info.size / 2f
            val delta = itemCenter - viewportCenter
            if (abs(delta) > 0.5f) {
                listState.animateScrollBy(
                    value = delta,
                    animationSpec = tween(
                        durationMillis = 520,
                        easing = FastOutSlowInEasing
                    )
                )
            }
        }

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                top = halfViewportDp,
                bottom = halfViewportDp
            ),
            verticalArrangement = Arrangement.spacedBy(Dimens.Space24),
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(
                items = lines,
                key = { index, line -> "${songId}_${index}_${line.timestampMs ?: -1L}" }
            ) { index, line ->
                val isActive = !isSynced || index == activeLineIndex
                val alpha by animateFloatAsState(
                    targetValue = if (isActive) 1f else 0.30f,
                    animationSpec = tween(240),
                    label = "lyric_alpha"
                )
                val lineScale by animateFloatAsState(
                    targetValue = if (isSynced && index == activeLineIndex) 1.04f else 0.96f,
                    animationSpec = tween(240),
                    label = "lyric_scale"
                )

                val lineStartMs = line.timestampMs ?: 0L
                val nextLineStartMs = lines.getOrNull(index + 1)?.timestampMs
                    ?: (lineStartMs + 4000L)

                val effectiveWords = remember(line.text, line.words, lineStartMs, nextLineStartMs) {
                    if (line.words.isNotEmpty()) {
                        line.words
                    } else {
                        buildSynthesizedWordTimings(line.text, lineStartMs, nextLineStartMs)
                    }
                }

                if (isSynced && index == activeLineIndex && effectiveWords.isNotEmpty()) {
                    KaraokeLyricText(
                        words = effectiveWords,
                        lineEndMs = nextLineStartMs,
                        positionProvider = positionProvider,
                        fontSizeSp = lyricSettings.fontSizeSp,
                        textAlign = lyricTextAlign,
                        inactiveColor = textColor.copy(alpha = 0.32f),
                        litColor = textColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                scaleX = lineScale
                                scaleY = lineScale
                                transformOrigin = TransformOrigin(pivotX, 0.5f)
                            }
                            .clickable(enabled = line.timestampMs != null) {
                                line.timestampMs?.let { onSeekMs(it) }
                            }
                    )
                } else {
                    Text(
                        text = line.text,
                        fontSize = lyricSettings.fontSizeSp.sp,
                        lineHeight = (lyricSettings.fontSizeSp * 1.38f).sp,
                        textAlign = lyricTextAlign,
                        fontWeight = FontWeight.Bold,
                        color = textColor.copy(alpha = alpha),
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                scaleX = lineScale
                                scaleY = lineScale
                                transformOrigin = TransformOrigin(pivotX, 0.5f)
                            }
                            .then(if (!isActive) Modifier.appBlur(3.2.dp) else Modifier)
                            .clickable(enabled = line.timestampMs != null) {
                                line.timestampMs?.let { onSeekMs(it) }
                            }
                    )
                }
            }
        }
    }
}
