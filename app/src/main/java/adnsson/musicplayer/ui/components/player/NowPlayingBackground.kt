package adnsson.musicplayer.ui.components.player

import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.artwork.LocalBlurEnabled
import adnsson.musicplayer.ui.components.artwork.SmoothCoverImage
import adnsson.musicplayer.ui.components.artwork.appBlur
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

@Composable
internal fun NowPlayingBackground(song: Song, surfaceColor: Color, isDarkSurface: Boolean) {
    val blurEnabled = LocalBlurEnabled.current
    if (blurEnabled && song.albumArtUri != null) {
        SmoothCoverImage(
            uri = song.albumArtUri,
            sizePx = 160,
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .appBlur(64.dp)
                .graphicsLayer {
                    alpha = if (isDarkSurface) 0.75f else 0.90f
                }
        )
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = if (isDarkSurface) {
                        arrayOf(
                            0.0f to surfaceColor.copy(alpha = 0.35f),
                            0.45f to surfaceColor.copy(alpha = 0.78f),
                            1.0f to surfaceColor.copy(alpha = 0.95f)
                        )
                    } else {
                        arrayOf(
                            0.0f to surfaceColor.copy(alpha = 0.18f),
                            0.38f to surfaceColor.copy(alpha = 0.52f),
                            0.72f to surfaceColor.copy(alpha = 0.88f),
                            1.0f to surfaceColor
                        )
                    }
                )
            )
    )
}
