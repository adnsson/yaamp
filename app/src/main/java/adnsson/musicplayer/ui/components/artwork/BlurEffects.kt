package adnsson.musicplayer.ui.components.artwork

import android.net.Uri
import android.os.Build
import androidx.compose.animation.core.*
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage

val LocalBlurEnabled = compositionLocalOf { true }

@Composable
fun Modifier.appBlur(radius: Dp): Modifier {
    val enabled = LocalBlurEnabled.current
    return if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) this.blur(radius) else this
}

@Composable
fun BlurredCoverBackground(
    imageUri: Uri?,
    modifier: Modifier = Modifier
) {
    val bgColor = MaterialTheme.colorScheme.background
    val blurEnabled = LocalBlurEnabled.current
    Box(modifier = modifier.fillMaxSize()) {
        if (!blurEnabled) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.65f)
                    .background(
                        Brush.verticalGradient(
                            0.0f to MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            1.0f to Color.Transparent
                        )
                    )
            )
        } else if (imageUri != null) {
            AsyncImage(
                model = imageUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.65f)
                    .graphicsLayer { alpha = 0.42f }
                    .appBlur(56.dp)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to bgColor.copy(alpha = 0.35f),
                        0.45f to bgColor.copy(alpha = 0.85f),
                        0.72f to bgColor
                    )
                )
        )
    }
}
