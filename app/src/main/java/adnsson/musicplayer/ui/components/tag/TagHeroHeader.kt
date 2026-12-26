package adnsson.musicplayer.ui.components.tag

import adnsson.musicplayer.ui.components.buttons.GalleryEditButton
import adnsson.musicplayer.R
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.formatDuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagHeroHeader(
    artworkModel: Any?,
    title: String,
    artist: String,
    container: String,
    song: Song,
    songCount: Int,
    hasArtwork: Boolean,
    collapseFraction: () -> Float,
    onOpenCover: () -> Unit,
    onPickCover: () -> Unit
) {
    val context = LocalContext.current
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = Dimens.Space16,
                end = Dimens.Space16,
                top = Dimens.Space8,
                bottom = Dimens.Space20
            )
            // Dibaca di dalam graphicsLayer: scroll hanya menggambar ulang, tanpa recomposition.
            .graphicsLayer {
                val fraction = collapseFraction()
                scaleX = 1f - 0.10f * fraction
                scaleY = 1f - 0.10f * fraction
                alpha = (1f - fraction * 0.90f).coerceIn(0f, 1f)
                translationY = fraction * 36f
            }
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
            Surface(
                onClick = onOpenCover,
                shape = RoundedCornerShape(28.dp),
                tonalElevation = 4.dp,
                shadowElevation = 10.dp,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(224.dp)
            ) {
                AsyncImage(
                    model = remember(artworkModel) {
                        ImageRequest.Builder(context)
                            .data(artworkModel)
                            .size(720)
                            .crossfade(false)
                            .build()
                    },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            GalleryEditButton(
                contentDescription = stringResource(R.string.cd_edit_cover),
                onClick = onPickCover,
                modifier = Modifier.align(Alignment.TopEnd)
            )
        }
        Spacer(modifier = Modifier.height(Dimens.Space20))
        Column(
            horizontalAlignment = Alignment.Start,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = onSurfaceColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(Dimens.Space4))
            Text(
                text = artist,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(Dimens.Space12))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            InfoPill(container)
            if (songCount > 1) {
                InfoPill(stringResource(R.string.tag_status_songs, songCount))
            } else {
                bitrateLabel(song.bitrate)?.let { InfoPill(it) }
                InfoPill(formatDuration(song.durationMs))
            }
            if (hasArtwork) {
                InfoPill(stringResource(R.string.tag_chip_has_artwork))
            }
        }
    }
}

private fun bitrateLabel(raw: Int): String? {
    if (raw <= 0) return null
    val kbps = if (raw > 10_000) raw / 1000 else raw
    return "$kbps kbps"
}
