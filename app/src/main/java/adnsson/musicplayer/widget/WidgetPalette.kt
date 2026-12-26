package adnsson.musicplayer.widget

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette

enum class WidgetThemeStyle(val key: String) {
    ARTWORK("artwork"),
    SYSTEM("system")
}

data class WidgetPaletteColors(
    val containerBg: Color,
    val artContainerBg: Color,
    val pillGroupBg: Color,
    val playButtonBg: Color,
    val onPlayButton: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val outlineVariant: Color
)

internal fun systemComposePalette(colorScheme: ColorScheme, isDark: Boolean): WidgetPaletteColors {
    return WidgetPaletteColors(
        containerBg = colorScheme.surfaceContainerLow,
        artContainerBg = colorScheme.secondaryContainer,
        pillGroupBg = colorScheme.surfaceContainerHigh,
        playButtonBg = colorScheme.primary,
        onPlayButton = colorScheme.onPrimary,
        onSurface = colorScheme.onSurface,
        onSurfaceVariant = colorScheme.onSurfaceVariant,
        outlineVariant = if (isDark) Color(0x26FFFFFF) else Color(0x26000000)
    )
}

internal fun defaultArtworkComposePalette() = WidgetPaletteColors(
    containerBg = Color(0xFF2B2438),
    artContainerBg = Color(0xFF3E3550),
    pillGroupBg = Color(0xFF3A314A),
    playButtonBg = Color(0xFFD5C8F2),
    onPlayButton = Color(0xFF241A38),
    onSurface = Color(0xFFF5F2FA),
    onSurfaceVariant = Color(0xFFD4CDE2),
    outlineVariant = Color(0x33FFFFFF)
)

internal fun extractArtworkComposePalette(bitmap: Bitmap): WidgetPaletteColors {
    val palette = Palette.from(bitmap).maximumColorCount(16).generate()
    val vibrantSwatch = palette.vibrantSwatch
        ?: palette.darkVibrantSwatch
        ?: palette.lightVibrantSwatch
        ?: palette.mutedSwatch
        ?: palette.dominantSwatch
    val rawBase = vibrantSwatch?.rgb ?: 0xFF352D44.toInt()
    val rawAccent = (
        palette.lightVibrantSwatch
            ?: palette.vibrantSwatch
            ?: palette.lightMutedSwatch
            ?: vibrantSwatch
    )?.rgb ?: 0xFFD5C8F2.toInt()

    var containerInt = ColorUtils.blendARGB(rawBase, AndroidColor.BLACK, 0.24f)
    while (ColorUtils.calculateContrast(AndroidColor.WHITE, containerInt) < 4.5) {
        containerInt = ColorUtils.blendARGB(containerInt, AndroidColor.BLACK, 0.14f)
    }

    val artBgInt = ColorUtils.blendARGB(containerInt, AndroidColor.WHITE, 0.12f)
    val pillBgInt = ColorUtils.blendARGB(containerInt, AndroidColor.WHITE, 0.10f)

    var playBgInt = ColorUtils.blendARGB(rawAccent, AndroidColor.WHITE, 0.28f)
    while (ColorUtils.calculateContrast(playBgInt, pillBgInt) < 3.0) {
        playBgInt = ColorUtils.blendARGB(playBgInt, AndroidColor.WHITE, 0.16f)
    }

    val onPlayInt = if (ColorUtils.calculateLuminance(playBgInt) > 0.42) {
        0xFF1A1622.toInt()
    } else {
        AndroidColor.WHITE
    }

    return WidgetPaletteColors(
        containerBg = Color(containerInt),
        artContainerBg = Color(artBgInt),
        pillGroupBg = Color(pillBgInt),
        playButtonBg = Color(playBgInt),
        onPlayButton = Color(onPlayInt),
        onSurface = Color(0xFFF7F4FC),
        onSurfaceVariant = Color(0xFFDDD6EA),
        outlineVariant = Color(0x33FFFFFF)
    )
}
