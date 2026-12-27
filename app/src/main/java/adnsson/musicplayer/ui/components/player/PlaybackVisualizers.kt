package adnsson.musicplayer.ui.components.player

import adnsson.musicplayer.ui.theme.Dimens
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@OptIn(UnstableApi::class)
object AudioFrequencyState {
    private val _bands = MutableStateFlow(floatArrayOf(0.22f, 0.30f, 0.28f, 0.26f, 0.24f, 0.22f, 0.21f, 0.20f, 0.18f, 0.18f))
    val bands: StateFlow<FloatArray> = _bands.asStateFlow()

    @Volatile
    private var lastUpdateMs = 0L

    val hasLiveSignal: Boolean
        get() = (SystemClock.elapsedRealtime() - lastUpdateMs) < 500L

    // Pusat frekuensi 10 band
    private val targetFreqs = floatArrayOf(60f, 180f, 375f, 550f, 1000f, 2000f, 3500f, 5000f, 7000f, 11000f)
    private val bandGains = floatArrayOf(1.1f, 1.3f, 1.5f, 1.6f, 1.9f, 2.2f, 2.5f, 2.8f, 3.0f, 3.4f)

    private val reusableMono = FloatArray(256)
    private val reusableNext = FloatArray(10)

    fun analyzePcm(
        buffer: ByteBuffer,
        sampleRateHz: Int,
        channelCount: Int,
        encoding: Int
    ) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastUpdateMs < 32L) return

        val bytesPerSample = when (encoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_24BIT -> 3
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 4
            else -> return
        }
        val channels = channelCount.coerceAtLeast(1)
        val frameSize = bytesPerSample * channels
        val totalFrames = buffer.remaining() / frameSize
        if (totalFrames < 64) return

        val n = totalFrames.coerceAtMost(256)
        val startPos = buffer.position()
        val mono = reusableMono

        for (i in 0 until n) {
            val offset = startPos + i * frameSize
            mono[i] = when (encoding) {
                C.ENCODING_PCM_16BIT -> buffer.getShort(offset) / 32768f
                C.ENCODING_PCM_24BIT -> {
                    val b0 = buffer.get(offset).toInt() and 0xFF
                    val b1 = buffer.get(offset + 1).toInt() and 0xFF
                    val b2 = buffer.get(offset + 2).toInt()
                    (b0 or (b1 shl 8) or (b2 shl 16)) / 8388608f
                }
                C.ENCODING_PCM_32BIT -> buffer.getInt(offset) / 2147483648f
                C.ENCODING_PCM_FLOAT -> buffer.getFloat(offset).coerceIn(-1f, 1f)
                else -> 0f
            }
        }

        val sr = sampleRateHz.coerceAtLeast(8000).toFloat()
        val prev = _bands.value
        val next = reusableNext
        var anyEnergy = false

        for (b in 0 until 10) {
            val mag = goertzelMagnitude(mono, n, targetFreqs[b], sr)
            if (mag > 0.002f) anyEnergy = true
            val scaled = (ln(1f + mag * bandGains[b] * 18f) / 3.4f).coerceIn(0.18f, 1.0f)
            val alpha = if (scaled > prev[b]) 0.70f else 0.32f
            next[b] = prev[b] + (scaled - prev[b]) * alpha
        }

        if (anyEnergy) {
            lastUpdateMs = now
            _bands.value = next.copyOf()
        }
    }

    private fun goertzelMagnitude(samples: FloatArray, n: Int, targetHz: Float, sampleRate: Float): Float {
        val k = (0.5f + (n * targetHz) / sampleRate).toInt()
        val omega = (2.0 * PI * k / n).toFloat()
        val coeff = 2f * cos(omega)
        var q0: Float
        var q1 = 0f
        var q2 = 0f
        for (i in 0 until n) {
            q0 = coeff * q1 - q2 + samples[i]
            q2 = q1
            q1 = q0
        }
        val power = q1 * q1 + q2 * q2 - q1 * q2 * coeff
        return sqrt(power.coerceAtLeast(0f)) / n
    }
}

@Composable
fun MiniEqualizerVisualizer(
    isPlaying: Boolean,
    barColor: Color,
    modifier: Modifier = Modifier,
    barWidth: Dp = 2.5.dp,
    barSpacing: Dp = 2.dp,
    barCount: Int = 5
) {
    val liveBands by AudioFrequencyState.bands.collectAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "mini_eq_visualizer_5")
    val fallbackPhases = listOf(
        infiniteTransition.animateFloat(
            initialValue = 0.22f,
            targetValue = 0.92f,
            animationSpec = infiniteRepeatable(tween(460, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "fb_band_0"
        ),
        infiniteTransition.animateFloat(
            initialValue = 0.88f,
            targetValue = 0.26f,
            animationSpec = infiniteRepeatable(tween(360, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "fb_band_1"
        ),
        infiniteTransition.animateFloat(
            initialValue = 0.32f,
            targetValue = 0.96f,
            animationSpec = infiniteRepeatable(tween(310, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "fb_band_2"
        ),
        infiniteTransition.animateFloat(
            initialValue = 0.82f,
            targetValue = 0.24f,
            animationSpec = infiniteRepeatable(tween(390, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "fb_band_3"
        ),
        infiniteTransition.animateFloat(
            initialValue = 0.20f,
            targetValue = 0.80f,
            animationSpec = infiniteRepeatable(tween(290, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "fb_band_4"
        )
    )

    val idleHeights = floatArrayOf(0.24f, 0.38f, 0.50f, 0.34f, 0.22f)
    // Versi 5 bar memakai band 60, 180, 550 Hz, 2 kHz, dan 7 kHz
    val bandIndices = if (barCount == 5) intArrayOf(0, 1, 3, 5, 8) else IntArray(barCount) { it }
    val useRealPcm = isPlaying && AudioFrequencyState.hasLiveSignal

    val animatedHeights = (0 until barCount).map { idx ->
        val target = when {
            !isPlaying -> idleHeights[idx % 5]
            useRealPcm -> liveBands.getOrElse(bandIndices[idx]) { idleHeights[idx % 5] }
            idx < 5 -> fallbackPhases[idx].value
            else -> 1.14f - fallbackPhases[(idx * 2) % 5].value
        }
        val heightFraction by animateFloatAsState(
            targetValue = target,
            animationSpec = tween(durationMillis = if (useRealPcm) 75 else 180),
            label = "eq_bar_height_$idx"
        )
        heightFraction
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(barSpacing),
        modifier = modifier.height(Dimens.Space16)
    ) {
        animatedHeights.forEach { fraction ->
            Box(
                modifier = Modifier
                    .width(barWidth)
                    .fillMaxHeight(fraction.coerceIn(0.18f, 1f))
                    .clip(CircleShape)
                    .background(barColor)
            )
        }
    }
}

@Composable
fun WavyProgressBar(
    progress: Float,
    isPlaying: Boolean,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "wave_phase")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_shift"
    )
    val activeColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val amplitudeFactor by animateFloatAsState(if (isPlaying) 1f else 0f, label = "wave_amp")

    // pointerInput(Unit) tidak restart saat onSeek berubah; tanpa ini lambda pertama
    // (dengan durasi lagu lama) terus dipakai untuk semua lagu berikutnya.
    val currentOnSeek by rememberUpdatedState(onSeek)
    // Selama drag, tampilkan posisi jari; seek sebenarnya hanya dikirim saat jari diangkat.
    var dragProgress by remember { mutableStateOf<Float?>(null) }
    val shownProgress = dragProgress ?: progress

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(Dimens.Space32)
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
    ) {
        val centerY = size.height / 2f
        val activeX = size.width * shownProgress.coerceIn(0f, 1f)

        drawLine(
            color = trackColor,
            start = Offset(activeX, centerY),
            end = Offset(size.width, centerY),
            strokeWidth = 4.dp.toPx(),
            cap = StrokeCap.Round
        )

        if (activeX > 0f) {
            val path = Path()
            val amplitude = 2.6.dp.toPx() * amplitudeFactor
            val frequency = 0.042f
            path.moveTo(0f, centerY)
            var x = 0f
            while (x <= activeX) {
                val y = centerY + sin(x * frequency + phase) * amplitude
                path.lineTo(x, y)
                x += 3f
            }
            drawPath(
                path = path,
                color = activeColor,
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        drawCircle(
            color = activeColor,
            radius = 7.dp.toPx(),
            center = Offset(activeX, centerY)
        )
    }
}
