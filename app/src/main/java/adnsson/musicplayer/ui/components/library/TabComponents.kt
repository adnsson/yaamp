package adnsson.musicplayer.ui.components.library

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.foundation.layout.Box
import adnsson.musicplayer.ui.components.feedback.lockTouches
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Stable
class HeaderEntrance(
    val offsetDp: Animatable<Float, *>,
    val alpha: Animatable<Float, *>
)

val LocalHeaderEntersFromTop = compositionLocalOf<() -> Boolean> { { true } }

@Composable
fun rememberHeaderEntrance(isTabSelected: Boolean): HeaderEntrance {
    val header = remember {
        HeaderEntrance(
            Animatable(if (isTabSelected) 0f else -28f),
            Animatable(if (isTabSelected) 1f else 0f)
        )
    }
    val entersFromTop = LocalHeaderEntersFromTop.current
    LaunchedEffect(isTabSelected) {
        header.offsetDp.snapTo(if (entersFromTop()) -28f else 28f)
        header.alpha.snapTo(0f)
        if (isTabSelected) {
            launch {
                header.offsetDp.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 460f))
            }
            header.alpha.animateTo(1f, tween(durationMillis = 180, easing = FastOutSlowInEasing))
        }
    }
    return header
}

@Composable
fun SearchReveal(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
            expandFrom = Alignment.Top
        ) + fadeIn(tween(200, easing = FastOutSlowInEasing)),
        exit = shrinkVertically(
            animationSpec = spring(dampingRatio = 0.9f, stiffness = 460f),
            shrinkTowards = Alignment.Top
        ) + fadeOut(tween(160, easing = FastOutSlowInEasing))
    ) {
        Box(modifier = Modifier.lockTouches(LocalSelectionSheetHost.current?.isActive == true)) {
            content()
        }
    }
}

@Composable
fun SelectionReveal(visible: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = ExitTransition.None,
        modifier = modifier
    ) {
        content()
    }
}

@Composable
fun rememberFabBottomPadding(hasMiniPlayer: Boolean): State<Dp> = animateDpAsState(
    targetValue = if (hasMiniPlayer) 168.dp else 92.dp,
    animationSpec = tween(240, easing = FastOutSlowInEasing),
    label = "tab_fab_bottom"
)
