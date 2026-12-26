package adnsson.musicplayer.ui.components.library

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

// Menghindari batas minDimension pada RoundedCornerShape agar radius kiri 21.dp tetap utuh saat lebar 32.dp
internal data class PillEndShape(
    private val startRadius: Dp,
    private val endRadius: Dp
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val s = with(density) { startRadius.toPx() }.coerceIn(0f, size.height / 2f)
        val e = with(density) { endRadius.toPx() }.coerceIn(0f, size.height / 2f)
        val tl: Float
        val tr: Float
        val br: Float
        val bl: Float
        if (layoutDirection == LayoutDirection.Rtl) {
            tl = e
            tr = s
            br = s
            bl = e
        } else {
            tl = s
            tr = e
            br = e
            bl = s
        }
        val topSum = tl + tr
        val bottomSum = bl + br
        val scale = minOf(
            if (topSum > size.width && topSum > 0f) size.width / topSum else 1f,
            if (bottomSum > size.width && bottomSum > 0f) size.width / bottomSum else 1f
        )
        return Outline.Rounded(
            RoundRect(
                left = 0f,
                top = 0f,
                right = size.width,
                bottom = size.height,
                topLeftCornerRadius = CornerRadius(tl * scale),
                topRightCornerRadius = CornerRadius(tr * scale),
                bottomRightCornerRadius = CornerRadius(br * scale),
                bottomLeftCornerRadius = CornerRadius(bl * scale)
            )
        )
    }
}
