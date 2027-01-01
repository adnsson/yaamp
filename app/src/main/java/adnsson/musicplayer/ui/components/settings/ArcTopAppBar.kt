package adnsson.musicplayer.ui.components.settings

import adnsson.musicplayer.R
import adnsson.musicplayer.ui.components.buttons.TopBarActionButton
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private val CollapsedHeight = 64.dp
private val ExpandedHeight = 128.dp
private val TitleBoxHeight = 48.dp

/** Posisi tengah judul saat terbuka dan tertutup. */
private val ExpandedTitleStart = 16.dp
private val ExpandedTitleCenter = 92.dp
private val CollapsedTitleStart = 68.dp
private val CollapsedTitleCenter = CollapsedHeight / 2

private const val COLLAPSED_TITLE_SCALE = 0.78f

/**
 * Top bar collapsible dengan judul yang bergerak tepat di lintasan
 * seperempat lingkaran (busur 90°) mengitari tombol back.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ArcTopAppBar(
    title: String,
    onBack: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior
) {
    val limit = with(LocalDensity.current) { -(ExpandedHeight - CollapsedHeight).toPx() }
    SideEffect {
        if (scrollBehavior.state.heightOffsetLimit != limit) {
            scrollBehavior.state.heightOffsetLimit = limit
        }
    }

    val fraction = scrollBehavior.state.collapsedFraction

    // Hitung pusat busur 90° tepat dari titik awal ke titik akhir
    val startX = ExpandedTitleStart.value
    val startY = ExpandedTitleCenter.value
    val endX = CollapsedTitleStart.value
    val endY = CollapsedTitleCenter.value

    val midX = (startX + endX) / 2f
    val midY = (startY + endY) / 2f
    val dx = endX - startX
    val dy = endY - startY

    // Geser pusat tegak lurus ke arah kiri-atas (dekat tombol back) agar busur melengkung ke kanan-bawah
    val centerX = midX + dy / 2f
    val centerY = midY - dx / 2f

    val radius = hypot(startX - centerX, startY - centerY)
    val startAngle = atan2(startY - centerY, startX - centerX)
    val currentAngle = startAngle - (PI.toFloat() / 2f) * fraction

    val titleStart = (centerX + radius * cos(currentAngle)).dp
    val titleCenter = (centerY + radius * sin(currentAngle)).dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(TopAppBarDefaults.windowInsets)
            .height(lerp(ExpandedHeight, CollapsedHeight, fraction))
            .clipToBounds()
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .height(CollapsedHeight)
                .padding(start = Dimens.Space12)
        ) {
            TopBarActionButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.back_desc),
                onClick = onBack,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .offset(x = titleStart, y = titleCenter - TitleBoxHeight / 2)
                .height(TitleBoxHeight)
                .padding(end = Dimens.Space16)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer {
                    val scale = lerp(1f, COLLAPSED_TITLE_SCALE, fraction)
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
            )
        }
    }
}
