package adnsson.musicplayer.ui.components.home

import adnsson.musicplayer.R
import adnsson.musicplayer.model.TopAlbumItem
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest

@Composable
fun TopAlbumCard(item: TopAlbumItem, onClick: () -> Unit) {
    val context = LocalContext.current
    val album = item.album
    val subLabel = if (item.totalPlays > 0) {
        stringResource(R.string.album_artist_plays_format, album.artist, item.totalPlays)
    } else {
        album.artist
    }
    Column(
        modifier = Modifier
            .width(128.dp)
            .clip(RoundedCornerShape(Dimens.Space18))
            .clickable { onClick() }
            .padding(bottom = Dimens.Space8)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(128.dp)
                .clip(RoundedCornerShape(Dimens.Space20))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            Icon(
                imageVector = Icons.Rounded.Album,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.size(36.dp)
            )
            AsyncImage(
                model = remember(album.coverUri) {
                    ImageRequest.Builder(context)
                        .data(album.coverUri)
                        .size(256)
                        .crossfade(false)
                        .build()
                },
                contentDescription = album.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(Modifier.height(Dimens.Space8))
        Text(
            text = album.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(Dimens.Space2))
        Text(
            text = subLabel,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
