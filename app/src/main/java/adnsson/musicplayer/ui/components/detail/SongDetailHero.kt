package adnsson.musicplayer.ui.components.detail

import adnsson.musicplayer.R
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.artwork.LocalArtworkRevision
import adnsson.musicplayer.ui.components.artwork.withArtworkRevision
import adnsson.musicplayer.ui.components.detail.SongDetailCoupledActionRow
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SongDetailHero(
    song: Song,
    formatSummary: String,
    collapseFraction: Float,
    onOpenArtist: ((String) -> Unit)?,
    onEdit: () -> Unit,
    onPlay: () -> Unit,
    onAdd: () -> Unit
) {
    val context = LocalContext.current
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val heroScale = 1f - 0.10f * collapseFraction
    val heroAlpha = (1f - collapseFraction * 0.90f).coerceIn(0f, 1f)
    val heroTranslationY = collapseFraction * 36f
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Dimens.Space8, bottom = Dimens.Space8)
            .graphicsLayer {
                scaleX = heroScale
                scaleY = heroScale
                alpha = heroAlpha
                translationY = heroTranslationY
            }
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            tonalElevation = 4.dp,
            shadowElevation = 10.dp,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.size(224.dp)
        ) {
            val artRevision = LocalArtworkRevision.current
            AsyncImage(
                model = remember(song.albumArtUri, artRevision) {
                    val artUri = song.albumArtUri.withArtworkRevision(artRevision)
                    ImageRequest.Builder(context)
                        .data(artUri)
                        .size(720)
                        .crossfade(false)
                        .placeholderMemoryCacheKey(artUri.toString())
                        .memoryCacheKey(artUri.toString())
                        .build()
                },
                contentDescription = song.album,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.height(Dimens.Space20))

        Text(
            text = song.title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = onSurfaceColor,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = Dimens.Space8)
        )

        Spacer(modifier = Modifier.height(Dimens.Space6))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalArrangement = Arrangement.spacedBy(Dimens.Space2)
        ) {
            song.artistNames.forEach { artistName ->
                Text(
                    text = artistName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(Dimens.Space8))
                        .then(
                            if (onOpenArtist != null) Modifier.clickable { onOpenArtist(artistName) }
                            else Modifier
                        )
                        .padding(horizontal = Dimens.Space8, vertical = Dimens.Space2)
                )
            }
        }

        Spacer(modifier = Modifier.height(Dimens.Space2))

        Text(
            text = song.album,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(Dimens.Space8))

        Text(
            text = formatSummary,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(Dimens.Space20))

        SongDetailCoupledActionRow(
            playLabel = stringResource(R.string.play_action),
            editDescription = stringResource(R.string.tag_edit_action),
            addDescription = stringResource(R.string.add_to_playlist_action),
            onEditClick = { onEdit() },
            onPlayClick = onPlay,
            onAddClick = { onAdd() }
        )
    }
}
