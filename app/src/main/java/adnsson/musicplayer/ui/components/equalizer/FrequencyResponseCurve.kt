package adnsson.musicplayer.ui.components.equalizer

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@Composable
internal fun FrequencyResponseCurve(
    bandLevelsDb: List<Float>,
    isEnabled: Boolean,
    primaryColor: Color,
    secondaryColor: Color,
    gridColor: Color,
    modifier: Modifier = Modifier
) {
    val animatedBands = List(10) { idx ->
        animateFloatAsState(
            targetValue = if (isEnabled) bandLevelsDb.getOrElse(idx) { 0f } else 0f,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 360f),
            label = "eq_curve_$idx"
        ).value
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val midY = h / 2f

        drawLine(
            color = gridColor.copy(alpha = 0.55f),
            start = Offset(0f, midY),
            end = Offset(w, midY),
            strokeWidth = 1.dp.toPx()
        )
        drawLine(
            color = gridColor.copy(alpha = 0.25f),
            start = Offset(0f, h * 0.2f),
            end = Offset(w, h * 0.2f),
            strokeWidth = 1.dp.toPx()
        )
        drawLine(
            color = gridColor.copy(alpha = 0.25f),
            start = Offset(0f, h * 0.8f),
            end = Offset(w, h * 0.8f),
            strokeWidth = 1.dp.toPx()
        )

        if (animatedBands.size < 2) return@Canvas

        val n = animatedBands.size
        val stepX = w / (n - 1).coerceAtLeast(1)
        val points = animatedBands.mapIndexed { i, db ->
            val norm = (db.coerceIn(-15f, 15f) / 15f)
            val y = midY - (norm * (h * 0.42f))
            Offset(i * stepX, y)
        }

        val slopes = FloatArray(n - 1) { i ->
            (points[i + 1].y - points[i].y) / stepX
        }
        val tangents = FloatArray(n)
        tangents[0] = slopes[0]
        tangents[n - 1] = slopes[n - 2]
        for (i in 1 until n - 1) {
            val s0 = slopes[i - 1]
            val s1 = slopes[i]
            tangents[i] = if (s0 * s1 <= 0f) 0f else (s0 + s1) / 2f
        }
        for (i in 0 until n - 1) {
            val s = slopes[i]
            if (s == 0f) {
                tangents[i] = 0f
                tangents[i + 1] = 0f
            } else {
                val a = tangents[i] / s
                val b = tangents[i + 1] / s
                val hyp = kotlin.math.hypot(a, b)
                if (hyp > 3f) {
                    val scale = 3f / hyp
                    tangents[i] = scale * a * s
                    tangents[i + 1] = scale * b * s
                }
            }
        }

        val strokePath = Path().apply {
            moveTo(points.first().x, points.first().y)
            val thirdStep = stepX / 3f
            for (i in 0 until n - 1) {
                val p0 = points[i]
                val p1 = points[i + 1]
                cubicTo(
                    x1 = p0.x + thirdStep,
                    y1 = p0.y + tangents[i] * thirdStep,
                    x2 = p1.x - thirdStep,
                    y2 = p1.y - tangents[i + 1] * thirdStep,
                    x3 = p1.x,
                    y3 = p1.y
                )
            }
        }

        val fillPath = Path().apply {
            addPath(strokePath)
            lineTo(points.last().x, h)
            lineTo(points.first().x, h)
            close()
        }

        val activeAlpha = if (isEnabled) 1f else 0.35f
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                listOf(
                    primaryColor.copy(alpha = 0.26f * activeAlpha),
                    Color.Transparent
                )
            )
        )

        drawPath(
            path = strokePath,
            brush = Brush.horizontalGradient(
                listOf(
                    primaryColor.copy(alpha = activeAlpha),
                    secondaryColor.copy(alpha = activeAlpha)
                )
            ),
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
        )

        points.forEach { pt ->
            drawCircle(
                color = primaryColor.copy(alpha = activeAlpha),
                radius = 3.4.dp.toPx(),
                center = pt
            )
        }
    }
}
