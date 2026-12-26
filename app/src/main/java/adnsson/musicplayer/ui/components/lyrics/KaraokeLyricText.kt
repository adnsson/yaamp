package adnsson.musicplayer.ui.components.lyrics

import adnsson.musicplayer.data.lyrics.LyricWord
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp

private const val LAST_WORD_MAX_MS = 1600L

private class WordSpan(
    val startMs: Long,
    val endMs: Long,
    val charStart: Int,
    val charEnd: Int
)

private class KaraokeData(val text: String, val spans: List<WordSpan>)

private fun buildKaraokeData(words: List<LyricWord>, lineEndMs: Long): KaraokeData {
    val valid = words.filter { it.text.isNotEmpty() }
    val text = valid.joinToString("") { it.text }
    var cursor = 0
    val spans = ArrayList<WordSpan>(valid.size)
    valid.forEachIndexed { i, w ->
        val cs = cursor
        cursor += w.text.length
        val ce = (cs + w.text.trimEnd().length).coerceAtLeast(cs + 1).coerceAtMost(text.length)
        val rawEnd = valid.getOrNull(i + 1)?.startMs
            ?: minOf(lineEndMs, w.startMs + LAST_WORD_MAX_MS)
        spans.add(WordSpan(w.startMs, rawEnd.coerceAtLeast(w.startMs + 80L), cs, ce))
    }
    return KaraokeData(text, spans)
}

private class KaraokeMask {
    val maskPaint = Paint().apply { blendMode = BlendMode.DstIn }

    var litPath: Path? = null
    var sweepPath: Path? = null
    var sweepBounds: Rect = Rect.Zero
    var rtl = false
    var startX = 0f
    var endX = 0f

    private var cachedLayout: TextLayoutResult? = null
    private var cachedIdx = -1

    fun update(layout: TextLayoutResult, spans: List<WordSpan>, idx: Int) {
        if (layout === cachedLayout && idx == cachedIdx) return
        cachedLayout = layout
        cachedIdx = idx

        val span = spans[idx]
        val prev = spans.getOrNull(idx - 1)
        val line = layout.getLineForOffset(span.charStart)
        rtl = layout.getBidiRunDirection(span.charStart) == ResolvedTextDirection.Rtl

        val prevOnSameLine = prev != null &&
            layout.getLineForOffset(prev.charEnd - 1) == line
        val prevRtl = prev?.let {
            layout.getBidiRunDirection(it.charEnd - 1) == ResolvedTextDirection.Rtl
        }
        val continuous = prev != null && prevOnSameLine && prevRtl == rtl

        val sweepFrom = when {
            continuous -> prev.charStart
            prev != null && prevOnSameLine -> prev.charEnd
            else -> span.charStart
        }

        litPath = if (sweepFrom > 0) layout.getPathForRange(0, sweepFrom) else null
        val sweep = layout.getPathForRange(sweepFrom, span.charEnd)
        sweepPath = sweep
        sweepBounds = sweep.getBounds()

        startX = if (continuous) {
            val box = layout.getBoundingBox(prev.charEnd - 1)
            if (rtl) box.left else box.right
        } else {
            if (rtl) sweepBounds.right else sweepBounds.left
        }
        endX = if (rtl) sweepBounds.left else sweepBounds.right
    }
}

@Composable
fun KaraokeLyricText(
    words: List<LyricWord>,
    lineEndMs: Long,
    positionProvider: () -> Long,
    fontSizeSp: Float,
    textAlign: TextAlign,
    inactiveColor: Color,
    litColor: Color,
    modifier: Modifier = Modifier
) {
    val data = remember(words, lineEndMs) { buildKaraokeData(words, lineEndMs) }
    var layoutResult by remember(data) { mutableStateOf<TextLayoutResult?>(null) }
    val mask = remember(data) { KaraokeMask() }
    val fontSize = fontSizeSp.sp
    val lineHeight = (fontSizeSp * 1.38f).sp

    Box(modifier = modifier) {
        Text(
            text = data.text,
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontWeight = FontWeight.Bold,
            textAlign = textAlign,
            color = inactiveColor,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = data.text,
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontWeight = FontWeight.Bold,
            textAlign = textAlign,
            color = litColor,
            onTextLayout = { layoutResult = it },
            modifier = Modifier
                .fillMaxWidth()
                .drawWithContent {
                    val layout = layoutResult
                    val spans = data.spans
                    if (layout == null || spans.isEmpty()) return@drawWithContent

                    val pos = positionProvider()
                    var idx = -1
                    for (i in spans.indices) {
                        if (spans[i].startMs <= pos) idx = i else break
                    }
                    if (idx < 0) return@drawWithContent

                    val span = spans[idx]
                    val isLast = idx == spans.lastIndex
                    val progress = ((pos - span.startMs).toFloat() /
                        (span.endMs - span.startMs).toFloat()).coerceIn(0f, 1f)

                    if (isLast && progress >= 1f) {
                        drawContent()
                        return@drawWithContent
                    }

                    val feather = (fontSizeSp * 0.7f).sp.toPx()
                    mask.update(layout, spans, idx)
                    val sweepPath = mask.sweepPath ?: return@drawWithContent
                    val bounds = mask.sweepBounds

                    val rtl = mask.rtl
                    val dir = if (rtl) -1f else 1f
                    val from = mask.startX - dir * feather
                    val to = if (isLast) mask.endX else mask.endX - dir * feather
                    val edge = from + (to - from) * progress

                    drawIntoCanvas { canvas ->
                        val full = Rect(0f, 0f, size.width, size.height)
                        canvas.saveLayer(full, Paint())
                        drawContent()

                        canvas.saveLayer(full, mask.maskPaint)
                        mask.litPath?.let { drawPath(it, Color.Black) }
                        clipPath(sweepPath) {
                            val brush = if (!rtl) {
                                Brush.horizontalGradient(
                                    colors = listOf(Color.Black, Color.Transparent),
                                    startX = edge,
                                    endX = edge + feather
                                )
                            } else {
                                Brush.horizontalGradient(
                                    colors = listOf(Color.Transparent, Color.Black),
                                    startX = edge - feather,
                                    endX = edge
                                )
                            }
                            drawRect(
                                brush = brush,
                                topLeft = bounds.topLeft,
                                size = bounds.size
                            )
                        }
                        canvas.restore()
                        canvas.restore()
                    }
                }
        )
    }
}

internal fun buildSynthesizedWordTimings(
    text: String,
    lineStartMs: Long,
    nextLineStartMs: Long
): List<LyricWord> {
    if (text.isBlank()) return emptyList()
    val tokens = Regex("""\S+\s*""").findAll(text).map { it.value }.toList()
    if (tokens.isEmpty()) return emptyList()

    val lineDurationMs = (nextLineStartMs - lineStartMs).coerceIn(600L, 8000L)
    val activeSingWindowMs = (lineDurationMs * 0.88f).toLong().coerceAtLeast(400L)
    val totalChars = tokens.sumOf { it.trim().length.coerceAtLeast(1) }.coerceAtLeast(1)

    val result = ArrayList<LyricWord>(tokens.size)
    var accumulatedChars = 0
    for (token in tokens) {
        val fraction = accumulatedChars.toFloat() / totalChars.toFloat()
        val wordStart = lineStartMs + (activeSingWindowMs * fraction).toLong()
        result.add(LyricWord(startMs = wordStart, text = token))
        accumulatedChars += token.trim().length.coerceAtLeast(1)
    }
    return result
}
