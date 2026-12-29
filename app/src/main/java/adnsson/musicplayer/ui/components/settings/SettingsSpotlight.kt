package adnsson.musicplayer.ui.components.settings

import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SETTLE_DELAY_MS = 420L
private const val SCROLL_MS = 600
private const val BLINK_COUNT = 3
private const val BLINK_HALF_MS = 260
private const val BLINK_ALPHA = 0.24f

/** Membuka halaman di posisi pengaturan yang dituju lalu mengedipkannya, seperti hasil pencarian di Setelan Android. */
@Composable
internal fun SettingsSpotlight(
    active: Boolean,
    scrollState: ScrollState,
    viewportTopPx: () -> Float,
    collapseTopBar: suspend (AnimationSpec<Float>) -> Unit,
    onDone: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    var topPx by remember { mutableFloatStateOf(0f) }
    val glow = remember { Animatable(0f) }
    val color = MaterialTheme.colorScheme.primary
    val topGapPx = with(LocalDensity.current) { Dimens.Space12.toPx() }

    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        // Tunggu halaman selesai masuk, baru meluncur ke tujuan.
        delay(SETTLE_DELAY_MS)
        // Jarak dihitung di dalam konten, jadi tidak berubah saat top bar mengecil.
        val target = (scrollState.value + topPx - viewportTopPx() - topGapPx).roundToInt().coerceAtLeast(0)
        val motion = tween<Float>(SCROLL_MS, easing = FastOutSlowInEasing)
        coroutineScope {
            launch { collapseTopBar(motion) }
            scrollState.animateScrollTo(target, motion)
        }
        repeat(BLINK_COUNT) {
            glow.animateTo(BLINK_ALPHA, tween(BLINK_HALF_MS))
            glow.animateTo(0f, tween(BLINK_HALF_MS))
        }
        onDone()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { topPx = it.positionInRoot().y }
            .drawWithContent {
                drawContent()
                drawRoundRect(color.copy(alpha = glow.value), cornerRadius = CornerRadius(8.dp.toPx()))
            },
        content = content
    )
}
