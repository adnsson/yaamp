package adnsson.musicplayer.ui.components.player

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

internal data class NowPlayingControlColors(
    val inactiveBg: Color,
    val inactiveTint: Color,
    val activeBg: Color,
    val activeTint: Color
)

@Composable
internal fun rememberNowPlayingControlColors(isDarkSurface: Boolean): NowPlayingControlColors {
    val controlInactiveBg = if (!isDarkSurface) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val controlInactiveTint = if (!isDarkSurface) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val controlActiveBg = if (!isDarkSurface) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val controlActiveTint = if (!isDarkSurface) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }
    return NowPlayingControlColors(controlInactiveBg, controlInactiveTint, controlActiveBg, controlActiveTint)
}
