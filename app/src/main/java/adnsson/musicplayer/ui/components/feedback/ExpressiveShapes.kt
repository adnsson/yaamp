package adnsson.musicplayer.ui.components.feedback

import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal const val EXPRESSIVE_SHAPE_COUNT = 7

/**
 * Menghitung faktor radius polar ternormalisasi untuk 7 bentuk M3 Expressive
 * sesuai urutan animasi: Pentagon -> Oval -> Cookie -> Clover -> Oval -> SoftBurst -> Scallop.
 */
private fun sampleExpressiveShapeFactor(shapeIndex: Int, theta: Double): Double {
    return when (((shapeIndex % EXPRESSIVE_SHAPE_COUNT) + EXPRESSIVE_SHAPE_COUNT) % EXPRESSIVE_SHAPE_COUNT) {
        0 -> {
            0.92 + 0.08 * cos(5.0 * theta) + 0.012 * cos(10.0 * theta)
        }
        1 -> {
            val a = 0.78
            val b = 1.06
            val c = cos(theta)
            val s = sin(theta)
            val ell = (a * b) / kotlin.math.sqrt((b * c) * (b * c) + (a * s) * (a * s))
            ell.coerceIn(0.62, 1.12)
        }
        2 -> {
            0.94 + 0.085 * cos(9.0 * theta)
        }
        3 -> {
            val base = 0.81 + 0.23 * cos(4.0 * theta)
            val pinch = 0.02 * cos(8.0 * theta)
            (base - pinch).coerceIn(0.52, 1.08)
        }
        4 -> {
            val a = 1.06
            val b = 0.74
            val c = cos(theta)
            val s = sin(theta)
            val ell = (a * b) / kotlin.math.sqrt((b * c) * (b * c) + (a * s) * (a * s))
            ell.coerceIn(0.60, 1.12)
        }
        5 -> {
            0.90 + 0.125 * cos(12.0 * theta)
        }
        else -> {
            0.95 + 0.062 * cos(9.0 * theta)
        }
    }
}

internal fun buildExpressiveMorphPath(
    path: Path,
    cx: Float,
    cy: Float,
    baseRadius: Float,
    idxA: Int,
    idxB: Int,
    blend: Float
) {
    val steps = 180 // Kelipatan 4, 5, 9, dan 12 agar simetris
    val xs = FloatArray(steps)
    val ys = FloatArray(steps)

    for (i in 0 until steps) {
        val theta = (2.0 * PI * i) / steps
        val factorA = sampleExpressiveShapeFactor(idxA, theta)
        val factorB = sampleExpressiveShapeFactor(idxB, theta)
        val r = baseRadius * (factorA + (factorB - factorA) * blend)
        xs[i] = (cx + r * cos(theta)).toFloat()
        ys[i] = (cy + r * sin(theta)).toFloat()
    }

    path.reset()
    path.moveTo(xs[0], ys[0])
    val tension = 1f / 6f
    for (i in 0 until steps) {
        val p0 = (i - 1 + steps) % steps
        val p1 = i
        val p2 = (i + 1) % steps
        val p3 = (i + 2) % steps

        val cp1x = xs[p1] + (xs[p2] - xs[p0]) * tension
        val cp1y = ys[p1] + (ys[p2] - ys[p0]) * tension
        val cp2x = xs[p2] - (xs[p3] - xs[p1]) * tension
        val cp2y = ys[p2] - (ys[p3] - ys[p1]) * tension

        path.cubicTo(cp1x, cp1y, cp2x, cp2y, xs[p2], ys[p2])
    }
    path.close()
}
