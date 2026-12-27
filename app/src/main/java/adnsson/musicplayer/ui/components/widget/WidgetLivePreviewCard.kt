package adnsson.musicplayer.ui.components.widget

import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.widget.WidgetPaletteColors
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun WidgetLivePreviewCard(
    title: String,
    artist: String,
    artBitmap: Bitmap?,
    isPlaying: Boolean,
    showArtist: Boolean,
    palette: WidgetPaletteColors
) {
    val containerBg by animateColorAsState(palette.containerBg, label = "containerBg")
    val artBg by animateColorAsState(palette.artContainerBg, label = "artBg")
    val pillBg by animateColorAsState(palette.pillGroupBg, label = "pillBg")
    val playBg by animateColorAsState(palette.playButtonBg, label = "playBg")
    val onPlay by animateColorAsState(palette.onPlayButton, label = "onPlay")
    val onSurface by animateColorAsState(palette.onSurface, label = "onSurface")
    val onSurfaceVariant by animateColorAsState(palette.onSurfaceVariant, label = "onSurfaceVariant")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.Space24))
            .background(containerBg)
            .border(1.dp, palette.outlineVariant, RoundedCornerShape(Dimens.Space24))
            .padding(Dimens.Space14),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(132.dp)
                .clip(RoundedCornerShape(Dimens.Space20))
                .background(artBg),
            contentAlignment = Alignment.Center
        ) {
            if (artBitmap != null) {
                Image(
                    bitmap = artBitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = onSurface.copy(alpha = 0.85f),
                    modifier = Modifier.size(44.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(Dimens.Space20))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = title,
                color = onSurface,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            AnimatedVisibility(visible = showArtist) {
                Text(
                    text = artist,
                    color = onSurfaceVariant,
                    fontSize = 13.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }

            LinearProgressIndicator(
                progress = { 0.2f },
                color = playBg,
                trackColor = palette.outlineVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Dimens.Space8)
                    .height(4.dp)
            )

            Spacer(modifier = Modifier.height(Dimens.Space8))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(pillBg)
                    .padding(horizontal = Dimens.Space6, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = null,
                        tint = onSurface,
                        modifier = Modifier.size(Dimens.Space20)
                    )
                }

                Box(
                    modifier = Modifier
                        .padding(horizontal = Dimens.Space4)
                        .width(1.dp)
                        .height(Dimens.Space20)
                        .background(palette.outlineVariant)
                )

                Box(
                    modifier = Modifier
                        .weight(1.25f)
                        .height(44.dp)
                        .clip(CircleShape)
                        .background(playBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = onPlay,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .padding(horizontal = Dimens.Space4)
                        .width(1.dp)
                        .height(Dimens.Space20)
                        .background(palette.outlineVariant)
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = null,
                        tint = onSurface,
                        modifier = Modifier.size(Dimens.Space20)
                    )
                }
            }
        }
    }
}
