package adnsson.musicplayer.ui.components.player

import adnsson.musicplayer.R
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
internal fun QueueSlideHint(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val onSurfaceVariantColor = MaterialTheme.colorScheme.onSurfaceVariant
    val slideHintTransition = rememberInfiniteTransition(label = "queue_slide_up_hint")
    val slideHintOffsetY by slideHintTransition.animateFloat(
        initialValue = 2f,
        targetValue = -4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "slide_hint_y"
    )
    val slideHintAlpha by slideHintTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "slide_hint_alpha"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = Dimens.Space16, vertical = Dimens.Space2)
    ) {
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowUp,
            contentDescription = stringResource(R.string.queue_title),
            tint = onSurfaceVariantColor,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    translationY = slideHintOffsetY.dp.toPx()
                    alpha = slideHintAlpha
                }
        )
    }
}
