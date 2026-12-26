package adnsson.musicplayer.ui.components.feedback

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ExpressiveLoadingIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    isContained: Boolean = false,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    isAnimating: Boolean = true
) {
    var currentShapeIdx by remember { mutableIntStateOf(0) }
    var targetShapeIdx by remember { mutableIntStateOf(0) }
    val morphProgress = remember { Animatable(1f) }
    val stepRotation = remember { Animatable(0f) }

    val infiniteTransition = rememberInfiniteTransition(label = "expressive_loader_ambient")
    val ambientRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "expressive_loader_spin"
    )

    LaunchedEffect(isAnimating) {
        if (!isAnimating) return@LaunchedEffect
        while (true) {
            delay(650L)
            currentShapeIdx = targetShapeIdx
            targetShapeIdx = (targetShapeIdx + 1) % EXPRESSIVE_SHAPE_COUNT
            morphProgress.snapTo(0f)
            val startRot = stepRotation.value
            val morphJob = launch {
                morphProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.56f,
                        stiffness = 380f
                    )
                )
            }
            val rotJob = launch {
                stepRotation.animateTo(
                    targetValue = startRot + 90f,
                    animationSpec = spring(
                        dampingRatio = 0.68f,
                        stiffness = 220f
                    )
                )
            }
            morphJob.join()
            rotJob.join()
        }
    }

    val morphPath = remember { Path() }
    val totalRotation = if (isAnimating) stepRotation.value + ambientRotation else 0f
    val shapeScale = if (isContained) 0.34f else 0.44f

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .then(
                if (isContained) {
                    Modifier
                        .clip(CircleShape)
                        .background(containerColor)
                } else {
                    Modifier
                }
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val baseRadius = this.size.minDimension * shapeScale
            buildExpressiveMorphPath(
                path = morphPath,
                cx = cx,
                cy = cy,
                baseRadius = baseRadius,
                idxA = currentShapeIdx,
                idxB = targetShapeIdx,
                blend = morphProgress.value
            )
            rotate(degrees = totalRotation) {
                drawPath(path = morphPath, color = color)
            }
        }
    }
}
