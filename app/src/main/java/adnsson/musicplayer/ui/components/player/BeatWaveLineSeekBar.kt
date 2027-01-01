package adnsson.musicplayer.ui.components.player

import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun BeatWaveLineSeekBar(
    progress: Float,
    isPlaying: Boolean,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    seekable: Boolean = true
) {
    val liveBands by AudioFrequencyState.bands.collectAsState()
    val useRealPcm = isPlaying && AudioFrequencyState.hasLiveSignal

    val playFactor by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "beat_ribbon_play"
    )

    // Normalisasi rentang AudioFrequencyState (0.18..1.0 -> 0.0..1.0) & boost sensitivitas
    fun boostSensitivity(raw: Float): Float {
        val norm = ((raw - 0.18f) / 0.82f).coerceIn(0f, 1f)
        return norm.pow(0.72f)
    }

    val rawPunch = if (useRealPcm && liveBands.size >= 4) {
        boostSensitivity(liveBands[0]) * 0.45f +
            boostSensitivity(liveBands[1]) * 0.30f +
            boostSensitivity(liveBands[2]) * 0.15f +
            boostSensitivity(liveBands[3]) * 0.10f
    } else if (isPlaying) {
        0.35f
    } else {
        0f
    }

    val punch by animateFloatAsState(
        targetValue = rawPunch,
        animationSpec = tween(durationMillis = 45, easing = LinearEasing),
        label = "beat_ribbon_punch"
    )

    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.surfaceVariant
    val currentOnSeek by rememberUpdatedState(onSeek)
    var dragProgress by remember { mutableStateOf<Float?>(null) }
    val shownProgress = (dragProgress ?: progress).coerceIn(0f, 1f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(Dimens.Space32)
            .then(
                if (!seekable) Modifier else Modifier
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            currentOnSeek((offset.x / size.width).coerceIn(0f, 1f))
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                dragProgress = (offset.x / size.width).coerceIn(0f, 1f)
                            },
                            onDragEnd = {
                                dragProgress?.let { currentOnSeek(it) }
                                dragProgress = null
                            },
                            onDragCancel = { dragProgress = null },
                            onDrag = { change, _ ->
                                change.consume()
                                dragProgress = (change.position.x / size.width).coerceIn(0f, 1f)
                            }
                        )
                    }
            )
    ) {
        val w = size.width
        if (w <= 0f) return@Canvas

        val centerY = size.height / 2f
        val activeX = w * shownProgress
        val trackHeight = 8.dp.toPx()
        val baseHalf = trackHeight / 2f
        val maxHalf = (size.height / 2f - 2.dp.toPx()).coerceAtLeast(baseHalf)
        val extraHalf = (maxHalf - baseHalf).coerceAtLeast(0f)
        val step = 1.5.dp.toPx()

        fun sampleBand(fraction: Float): Float {
            if (!useRealPcm || liveBands.isEmpty()) return 0.3f
            val pos = fraction.coerceIn(0f, 1f) * (liveBands.size - 1)
            val i0 = pos.toInt()
            val i1 = (i0 + 1).coerceAtMost(liveBands.lastIndex)
            val t = pos - i0
            val raw = liveBands[i0] + (liveBands[i1] - liveBands[i0]) * t
            return boostSensitivity(raw)
        }

        // Hitung tinggi setengah pita, termasuk kurva setengah lingkaran di ujung kiri & kanan
        fun halfHeightAt(x: Float): Float {
            val frac = (x / w).coerceIn(0f, 1f)
            val edgeEnvelope = sin(frac * PI.toFloat()).coerceAtLeast(0f).pow(0.55f)
            val band = sampleBand(frac)
            val energy = (band * 0.70f + punch * 0.45f).coerceIn(0f, 1f)
            val rawHalf = baseHalf + extraHalf * energy * edgeEnvelope * playFactor

            // Rounded cap di kedua ujung selebar baseHalf (4dp)
            val distFromEdge = minOf(x, w - x)
            return if (distFromEdge < baseHalf) {
                val dx = baseHalf - distFromEdge
                val capHalf = sqrt((baseHalf * baseHalf - dx * dx).coerceAtLeast(0f))
                minOf(rawHalf, capHalf)
            } else {
                rawHalf
            }
        }

        // Bangun satu Path pita simetris atas-bawah dengan ujung rounded
        val ribbonPath = Path().apply {
            var x = 0f
            moveTo(0f, centerY - halfHeightAt(0f))
            while (x < w) {
                x = minOf(x + step, w)
                lineTo(x, centerY - halfHeightAt(x))
            }
            while (x >= 0f) {
                lineTo(x, centerY + halfHeightAt(x))
                if (x == 0f) break
                x = maxOf(x - step, 0f)
            }
            close()
        }

        val trackCorner = CornerRadius(baseHalf, baseHalf)
        val capsuleBounds = Path().apply {
            addRoundRect(
                RoundRect(
                    left = 0f,
                    top = 0f,
                    right = w,
                    bottom = size.height,
                    cornerRadius = CornerRadius(baseHalf, baseHalf)
                )
            )
        }

        clipPath(capsuleBounds) {
            // Sisi belum diputar (kanan)
            clipRect(left = activeX, top = 0f, right = w, bottom = size.height) {
                drawRoundRect(
                    color = inactiveColor,
                    topLeft = Offset(0f, centerY - baseHalf),
                    size = Size(w, trackHeight),
                    cornerRadius = trackCorner
                )
                drawPath(
                    path = ribbonPath,
                    color = inactiveColor.copy(alpha = 0.75f)
                )
            }

            // Sisi progres aktif (kiri)
            clipRect(left = 0f, top = 0f, right = activeX, bottom = size.height) {
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(0f, centerY - baseHalf),
                    size = Size(w, trackHeight),
                    cornerRadius = trackCorner
                )
                drawPath(
                    path = ribbonPath,
                    color = activeColor
                )
            }
        }

        // Thumb vertikal ramping & rounded di atas track 8dp
        val thumbWidth = 4.dp.toPx()
        val thumbHeight = (trackHeight + 12.dp.toPx()).coerceAtMost(size.height)
        drawRoundRect(
            color = activeColor,
            topLeft = Offset(
                (activeX - thumbWidth / 2f).coerceIn(0f, w - thumbWidth),
                centerY - thumbHeight / 2f
            ),
            size = Size(thumbWidth, thumbHeight),
            cornerRadius = CornerRadius(thumbWidth / 2f, thumbWidth / 2f)
        )
    }
}
