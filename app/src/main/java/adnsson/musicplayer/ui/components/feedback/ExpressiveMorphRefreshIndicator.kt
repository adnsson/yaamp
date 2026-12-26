package adnsson.musicplayer.ui.components.feedback

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.floor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExpressiveMorphRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    topInsetPadding: Dp,
    indicatorSize: Dp,
    activeColor: Color,
    modifier: Modifier = Modifier
) {
    val pullProgress = if (isRefreshing) 1f else state.distanceFraction.coerceIn(0f, 1.35f)
    if (pullProgress <= 0.01f && !isRefreshing) return

    val isTriggered = isRefreshing || pullProgress >= 1f
    val density = LocalDensity.current
    val maxTravelPx = with(density) { (topInsetPadding + 62.dp).toPx() }
    val hiddenOffsetPx = with(density) { (-46).dp.toPx() }

    val animatedScale by animateFloatAsState(
        targetValue = when {
            isRefreshing -> 1.05f
            pullProgress >= 1f -> 1.14f
            else -> 0.42f + 0.58f * pullProgress.coerceIn(0f, 1f)
        },
        animationSpec = spring(
            dampingRatio = 0.56f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "refresh_badge_scale"
    )

    val shapeColor by animateColorAsState(
        targetValue = if (isTriggered) {
            activeColor
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
        },
        animationSpec = tween(durationMillis = 220),
        label = "refresh_shape_color"
    )

    var currentShapeIdx by remember { mutableIntStateOf(0) }
    var targetShapeIdx by remember { mutableIntStateOf(0) }
    val morphProgress = remember { Animatable(1f) }
    val stepRotation = remember { Animatable(0f) }

    LaunchedEffect(isRefreshing) {
        if (!isRefreshing) return@LaunchedEffect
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

    val infiniteTransition = rememberInfiniteTransition(label = "refresh_morph_transition")
    val ambientSpin by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "refresh_active_spin"
    )
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 720, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "refresh_morph_pulse"
    )

    val shapeRotation = if (isRefreshing) {
        stepRotation.value + ambientSpin
    } else {
        pullProgress * 220f
    }

    val pullMorphPhase = (pullProgress * 3.0f).coerceIn(0f, (EXPRESSIVE_SHAPE_COUNT - 1).toFloat())
    val idxA = if (isRefreshing) currentShapeIdx else floor(pullMorphPhase).toInt()
    val idxB = if (isRefreshing) targetShapeIdx else (idxA + 1) % EXPRESSIVE_SHAPE_COUNT
    val blend = if (isRefreshing) morphProgress.value else (pullMorphPhase - floor(pullMorphPhase))

    val morphPath = remember { Path() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(indicatorSize)
            .graphicsLayer {
                val clamped = pullProgress.coerceIn(0f, 1.25f)
                translationY = hiddenOffsetPx + (maxTravelPx - hiddenOffsetPx) * clamped
                val activePulse = if (isRefreshing) pulseScale else 1f
                scaleX = animatedScale * activePulse
                scaleY = animatedScale * activePulse
                alpha = (pullProgress * 1.5f).coerceIn(0f, 1f)
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val baseRadius = size.minDimension * 0.46f

            buildExpressiveMorphPath(
                path = morphPath,
                cx = cx,
                cy = cy,
                baseRadius = baseRadius,
                idxA = idxA,
                idxB = idxB,
                blend = blend
            )

            rotate(degrees = shapeRotation) {
                translate(left = 0f, top = 2.5.dp.toPx()) {
                    drawPath(
                        path = morphPath,
                        color = Color.Black.copy(alpha = 0.14f)
                    )
                }
                drawPath(path = morphPath, color = shapeColor)
            }
        }
    }
}
