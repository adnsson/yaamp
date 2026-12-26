package adnsson.musicplayer.ui.components.home

import adnsson.musicplayer.R
import adnsson.musicplayer.model.TopArtistItem
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.foundation.background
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest

@Composable
fun TopArtistCard(artistItem: TopArtistItem, onClick: () -> Unit) {
    val context = LocalContext.current
    val artUri = artistItem.songs.firstOrNull()?.albumArtUri
    val subtitleText = if (artistItem.totalPlays > 0) {
        stringResource(R.string.plays_count_format, artistItem.totalPlays)
    } else {
        stringResource(R.string.songs_count_format, artistItem.songs.size)
    }
    Column(
        modifier = Modifier
            .width(108.dp)
            .clip(RoundedCornerShape(Dimens.Space16))
            .clickable { onClick() }
            .padding(bottom = Dimens.Space4),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(100.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.size(Dimens.Space32)
            )
            if (artUri != null) {
                AsyncImage(
                    model = remember(artUri) {
                        ImageRequest.Builder(context)
                            .data(artUri)
                            .size(200)
                            .crossfade(false)
                            .build()
                    },
                    contentDescription = artistItem.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Spacer(Modifier.height(Dimens.Space8))
        Text(
            text = artistItem.name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(Dimens.Space2))
        Text(
            text = subtitleText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}
