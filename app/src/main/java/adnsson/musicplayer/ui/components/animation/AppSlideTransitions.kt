package adnsson.musicplayer.ui.components.animation

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

object AppSlideTokens {
    val EmphasizedDecelerateEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val EmphasizedAccelerateEasing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    val OverlayEnterEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)
    val OverlayExitEasing = CubicBezierEasing(0.4f, 0.0f, 1.0f, 1.0f)

    const val CONTENT_ENTER_DURATION_MS = 380
    const val CONTENT_EXIT_DURATION_MS = 340

    const val OVERLAY_ENTER_DURATION_MS = 210
    const val OVERLAY_EXIT_DURATION_MS = 180
    const val CANCEL_DURATION_MS = 150

    const val ENTER_SLIDE_FRACTION = 0.42f
    const val EXIT_PARALLAX_FRACTION = 0.25f
    const val POP_EXIT_SLIDE_FRACTION = 0.45f

    const val FOREGROUND_INITIAL_SCALE = 0.94f
    const val BACKGROUND_PARALLAX_SCALE = 0.95f
}

fun appSlideEnterTransition(): EnterTransition =
    slideInHorizontally(
        animationSpec = tween(
            durationMillis = AppSlideTokens.CONTENT_ENTER_DURATION_MS,
            easing = AppSlideTokens.EmphasizedDecelerateEasing
        ),
        initialOffsetX = { (it * AppSlideTokens.ENTER_SLIDE_FRACTION).toInt() }
    ) + scaleIn(
        animationSpec = tween(
            durationMillis = AppSlideTokens.CONTENT_ENTER_DURATION_MS,
            easing = AppSlideTokens.EmphasizedDecelerateEasing
        ),
        initialScale = AppSlideTokens.FOREGROUND_INITIAL_SCALE,
        transformOrigin = TransformOrigin(0.5f, 0.5f)
    ) + fadeIn(
        animationSpec = tween(
            durationMillis = AppSlideTokens.CONTENT_ENTER_DURATION_MS / 2,
            easing = AppSlideTokens.EmphasizedDecelerateEasing
        )
    )

fun appSlideExitTransition(): ExitTransition =
    slideOutHorizontally(
        animationSpec = tween(
            durationMillis = AppSlideTokens.CONTENT_ENTER_DURATION_MS,
            easing = AppSlideTokens.EmphasizedAccelerateEasing
        ),
        targetOffsetX = { -(it * AppSlideTokens.EXIT_PARALLAX_FRACTION).toInt() }
    ) + fadeOut(
        animationSpec = tween(
            durationMillis = AppSlideTokens.CONTENT_ENTER_DURATION_MS / 2,
            easing = AppSlideTokens.EmphasizedAccelerateEasing
        )
    )

fun appSlidePopEnterTransition(): EnterTransition =
    slideInHorizontally(
        animationSpec = tween(
            durationMillis = AppSlideTokens.CONTENT_EXIT_DURATION_MS,
            easing = AppSlideTokens.EmphasizedDecelerateEasing
        ),
        initialOffsetX = { -(it * AppSlideTokens.EXIT_PARALLAX_FRACTION).toInt() }
    ) + scaleIn(
        animationSpec = tween(
            durationMillis = AppSlideTokens.CONTENT_EXIT_DURATION_MS,
            easing = AppSlideTokens.EmphasizedDecelerateEasing
        ),
        initialScale = AppSlideTokens.BACKGROUND_PARALLAX_SCALE
    ) + fadeIn(
        animationSpec = tween(
            durationMillis = AppSlideTokens.CONTENT_EXIT_DURATION_MS / 2,
            easing = AppSlideTokens.EmphasizedDecelerateEasing
        )
    )

fun appSlidePopExitTransition(): ExitTransition =
    slideOutHorizontally(
        animationSpec = tween(
            durationMillis = AppSlideTokens.CONTENT_EXIT_DURATION_MS,
            easing = AppSlideTokens.EmphasizedAccelerateEasing
        ),
        targetOffsetX = { (it * AppSlideTokens.POP_EXIT_SLIDE_FRACTION).toInt() }
    ) + scaleOut(
        animationSpec = tween(
            durationMillis = AppSlideTokens.CONTENT_EXIT_DURATION_MS,
            easing = AppSlideTokens.EmphasizedAccelerateEasing
        ),
        targetScale = AppSlideTokens.FOREGROUND_INITIAL_SCALE,
        transformOrigin = TransformOrigin(0.5f, 0.5f)
    ) + fadeOut(
        animationSpec = tween(
            durationMillis = AppSlideTokens.CONTENT_EXIT_DURATION_MS / 2,
            easing = AppSlideTokens.EmphasizedAccelerateEasing
        )
    )

fun <S> AnimatedContentTransitionScope<S>.appSlideContentTransform(
    forward: Boolean,
    clipSize: Boolean = false
): ContentTransform {
    val transform = if (forward) {
        appSlideEnterTransition() togetherWith appSlideExitTransition()
    } else {
        appSlidePopEnterTransition() togetherWith appSlidePopExitTransition()
    }
    return transform.using(SizeTransform(clip = clipSize))
}

@Composable
fun SlideInOverlay(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    isTopMost: Boolean = true,
    fromLeft: Boolean = false,
    scrimAlpha: Float = 0.25f,
    content: @Composable (requestClose: () -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    val progress = remember { Animatable(if (visible) 1f else 0f) }

    var renderOverlay by remember { mutableStateOf(visible) }
    var isClosing by remember { mutableStateOf(false) }
    var isEntering by remember { mutableStateOf(false) }
    var isGestureDragging by remember { mutableStateOf(false) }
    var effectiveTopMost by remember { mutableStateOf(isTopMost) }

    LaunchedEffect(isTopMost, isClosing) {
        if (!isClosing) effectiveTopMost = isTopMost
    }

    val closeWithAnimation: () -> Unit = remember(scope) {
        {
            if (!isClosing && renderOverlay) {
                isClosing = true
                isEntering = false
                isGestureDragging = false
                scope.launch {
                    progress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(
                            durationMillis = AppSlideTokens.OVERLAY_EXIT_DURATION_MS,
                            easing = AppSlideTokens.OverlayExitEasing
                        )
                    )
                    progress.snapTo(0f)
                    renderOverlay = false
                    isClosing = false
                    currentOnDismiss()
                }
            }
        }
    }

    LaunchedEffect(visible) {
        if (visible) {
            isClosing = false
            isGestureDragging = false
            effectiveTopMost = isTopMost
            if (!renderOverlay) {
                renderOverlay = true
                progress.snapTo(0f)
            }
            isEntering = true
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = AppSlideTokens.OVERLAY_ENTER_DURATION_MS,
                    easing = AppSlideTokens.OverlayEnterEasing
                )
            )
            isEntering = false
        } else if (renderOverlay && !isClosing) {
            closeWithAnimation()
        }
    }

    if (!renderOverlay) return

    PredictiveBackHandler(enabled = effectiveTopMost && !isClosing) { backEvents: Flow<BackEventCompat> ->
        try {
            isGestureDragging = true
            backEvents.collect { event ->
                val target = (1f - event.progress * 0.45f).coerceIn(0.45f, 1f)
                progress.snapTo(target)
            }
            isGestureDragging = false
            closeWithAnimation()
        } catch (_: CancellationException) {
            isGestureDragging = false
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = AppSlideTokens.CANCEL_DURATION_MS,
                    easing = AppSlideTokens.OverlayEnterEasing
                )
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(if (effectiveTopMost) 20f else 15f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = progress.value.coerceIn(0f, 1f)
                    alpha = (scrimAlpha * p).coerceIn(0f, 1f)
                }
                .background(Color.Black)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = effectiveTopMost && !isClosing,
                    onClick = { closeWithAnimation() }
                )
        )

        val cornerRadius = if (progress.value < 0.995f) 24.dp else 0.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = progress.value.coerceIn(0f, 1f)
                    val inv = 1f - p

                    transformOrigin = TransformOrigin(0.5f, 0.5f)

                    val slideFraction = if (isEntering) {
                        AppSlideTokens.ENTER_SLIDE_FRACTION
                    } else {
                        AppSlideTokens.POP_EXIT_SLIDE_FRACTION
                    }
                    val directionSign = if (fromLeft) -1f else 1f
                    translationX = directionSign * size.width * slideFraction * inv

                    val s = AppSlideTokens.FOREGROUND_INITIAL_SCALE +
                        (1f - AppSlideTokens.FOREGROUND_INITIAL_SCALE) * p
                    scaleX = s
                    scaleY = s

                    alpha = when {
                        isGestureDragging -> 1f
                        isEntering -> (p / 0.20f).coerceIn(0f, 1f)
                        else -> (p / 0.35f).coerceIn(0f, 1f)
                    }
                }
                .clip(RoundedCornerShape(cornerRadius))
                .background(MaterialTheme.colorScheme.background)
                .pointerInput(Unit) {}
        ) {
            content {
                closeWithAnimation()
            }
        }
    }
}
