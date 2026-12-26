package adnsson.musicplayer.ui.components.home

import adnsson.musicplayer.ui.components.buttons.GalleryEditButton
import adnsson.musicplayer.R
import adnsson.musicplayer.ui.components.artwork.LocalBlurEnabled
import adnsson.musicplayer.ui.components.artwork.appBlur
import adnsson.musicplayer.ui.theme.Dimens
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import java.util.Calendar

@Composable
internal fun GreetingBannerCard(
    userName: String,
    avatarUri: Uri?,
    bannerArtUri: Uri?,
    hasCustomBanner: Boolean = false,
    collapseProgress: Float = 0f,
    onEditProfile: () -> Unit,
    onAvatarClick: (() -> Unit)? = null,
    onBannerClick: (() -> Unit)? = null,
    showEditButton: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val blurEnabled = LocalBlurEnabled.current
    val greetingRes = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when (hour) {
            in 5..11 -> R.string.greeting_morning
            in 12..16 -> R.string.greeting_afternoon
            in 17..20 -> R.string.greeting_evening
            else -> R.string.greeting_night
        }
    }

    val morphFactor = collapseProgress.coerceIn(0f, 1f)

    Surface(
        shape = RoundedCornerShape(Dimens.Space28),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .height(198.dp)
            .then(
                if (onBannerClick != null) {
                    Modifier
                        .clip(RoundedCornerShape(Dimens.Space28))
                        .clickable(onClick = onBannerClick)
                } else {
                    Modifier
                }
            )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (bannerArtUri != null && (hasCustomBanner || blurEnabled)) {
                AsyncImage(
                    model = remember(bannerArtUri, hasCustomBanner) {
                        ImageRequest.Builder(context)
                            .data(bannerArtUri)
                            .size(if (hasCustomBanner) 720 else 180)
                            .crossfade(false)
                            .build()
                    },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (!hasCustomBanner && blurEnabled) Modifier.appBlur(26.dp) else Modifier
                        )
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.tertiaryContainer
                                )
                            )
                        )
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.22f),
                                Color.Black.copy(alpha = 0.68f)
                            )
                        )
                    )
            )

            if (showEditButton) {
                GalleryEditButton(
                    contentDescription = stringResource(R.string.profile_edit_title),
                    onClick = onEditProfile,
                    modifier = Modifier.align(Alignment.TopEnd)
                )
            }

            Column(
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(Dimens.Space20)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .size(68.dp)
                        .graphicsLayer {
                            alpha = (1f - morphFactor * 1.3f).coerceIn(0f, 1f)
                            val s = 1f - 0.35f * morphFactor
                            scaleX = s
                            scaleY = s
                            translationY = -28.dp.toPx() * morphFactor
                            translationX = 40.dp.toPx() * morphFactor
                        }
                        .border(Dimens.Space2, Color.White.copy(alpha = 0.72f), CircleShape)
                        .clip(CircleShape)
                        .clickable(onClick = onAvatarClick ?: onEditProfile)
                ) {
                    if (avatarUri != null) {
                        AsyncImage(
                            model = remember(avatarUri) {
                                ImageRequest.Builder(context)
                                    .data(avatarUri)
                                    .size(200)
                                    .crossfade(false)
                                    .build()
                            },
                            contentDescription = stringResource(R.string.profile_desc),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Face,
                                contentDescription = stringResource(R.string.profile_desc),
                                modifier = Modifier.size(38.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.graphicsLayer {
                        alpha = (1f - morphFactor * 1.25f).coerceIn(0f, 1f)
                        translationY = -22.dp.toPx() * morphFactor
                    }
                ) {
                    Text(
                        text = stringResource(greetingRes),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                    Text(
                        text = userName,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
