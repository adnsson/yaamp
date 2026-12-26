package adnsson.musicplayer.ui.components.onboarding

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private class CornerOrganicBlobShape(
    private val lobes: Int = 6,
    private val waveDepth: Float = 0.14f,
    private val phaseShift: Float = 0f
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path()
        val cx = size.width / 2f
        val cy = size.height / 2f
        val baseRadius = minOf(cx, cy) * (1f - waveDepth)
        val amplitude = minOf(cx, cy) * waveDepth
        val steps = 160
        for (i in 0..steps) {
            val theta = (2.0 * PI * i / steps)
            val r = baseRadius + amplitude * cos(lobes * theta + phaseShift).toFloat()
            val x = cx + r * cos(theta).toFloat()
            val y = cy + r * sin(theta).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

@Composable
internal fun CornerExpressiveShapesBackdrop() {
    val density = LocalDensity.current
    val infiniteTransition = rememberInfiniteTransition(label = "corner_expressive_shapes")

    val rotTopStart by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 36000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rot_top_start"
    )
    val rotTopEnd by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 42000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rot_top_end"
    )
    val rotBottomStart by infiniteTransition.animateFloat(
        initialValue = 120f,
        targetValue = 480f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 46000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rot_bottom_start"
    )
    val rotBottomEnd by infiniteTransition.animateFloat(
        initialValue = 240f,
        targetValue = -120f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 38000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rot_bottom_end"
    )

    val driftScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "drift_scale"
    )

    val topStartSize: Dp = 245.dp
    val topEndSize: Dp = 155.dp
    val bottomStartSize: Dp = 135.dp
    val bottomEndSize: Dp = 225.dp

    val topStartOutPx = with(density) { topStartSize.toPx() } * 0.48f
    val topEndOutPx = with(density) { topEndSize.toPx() } * 0.44f
    val bottomStartOutPx = with(density) { bottomStartSize.toPx() } * 0.42f
    val bottomEndOutPx = with(density) { bottomEndSize.toPx() } * 0.47f

    val colorTopStart = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
    val colorTopEnd = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.48f)
    val colorBottomStart = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.46f)
    val colorBottomEnd = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)

    val topStartShape = remember { CornerOrganicBlobShape(lobes = 5, waveDepth = 0.14f, phaseShift = 0.2f) }
    val topEndShape = remember { CornerOrganicBlobShape(lobes = 6, waveDepth = 0.12f, phaseShift = 1.1f) }
    val bottomStartShape = remember { CornerOrganicBlobShape(lobes = 7, waveDepth = 0.13f, phaseShift = 2.0f) }
    val bottomEndShape = remember { CornerOrganicBlobShape(lobes = 5, waveDepth = 0.15f, phaseShift = 2.9f) }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .size(topStartSize)
                .graphicsLayer {
                    translationX = -topStartOutPx
                    translationY = -topStartOutPx
                    rotationZ = rotTopStart
                    scaleX = driftScale
                    scaleY = driftScale
                }
                .clip(topStartShape)
                .background(colorTopStart)
        )

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(topEndSize)
                .graphicsLayer {
                    translationX = topEndOutPx
                    translationY = -topEndOutPx
                    rotationZ = rotTopEnd
                }
                .clip(topEndShape)
                .background(colorTopEnd)
        )

        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .size(bottomStartSize)
                .graphicsLayer {
                    translationX = -bottomStartOutPx
                    translationY = bottomStartOutPx
                    rotationZ = rotBottomStart
                }
                .clip(bottomStartShape)
                .background(colorBottomStart)
        )

        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(bottomEndSize)
                .graphicsLayer {
                    translationX = bottomEndOutPx
                    translationY = bottomEndOutPx
                    rotationZ = rotBottomEnd
                    scaleX = driftScale
                    scaleY = driftScale
                }
                .clip(bottomEndShape)
                .background(colorBottomEnd)
        )
    }
}
