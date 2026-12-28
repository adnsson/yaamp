package adnsson.musicplayer.ui.components.detail

import adnsson.musicplayer.ui.components.buttons.GalleryEditButton
import adnsson.musicplayer.R
import adnsson.musicplayer.model.ArtistGroup
import adnsson.musicplayer.ui.components.buttons.LibraryCoupledActionButtons
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.formatDuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest

@Composable
internal fun ArtistDetailHero(
    artist: ArtistGroup,
    totalDurationMs: Long,
    photoModel: Any?,
    onPhotoClick: () -> Unit,
    onEditPhoto: () -> Unit,
    titleColor: Color,
    subtitleColor: Color,
    onShuffleAll: () -> Unit,
    onPlayAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = Dimens.Space24,
                end = Dimens.Space24,
                top = Dimens.Space8,
                bottom = Dimens.Space12
            )
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
                        Surface(

                            shape = RoundedCornerShape(28.dp),
                            tonalElevation = 4.dp,
                            shadowElevation = 10.dp,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(224.dp)
                        ) {
                AsyncImage(
                    model = remember(photoModel) {
                        ImageRequest.Builder(context)
                            .data(photoModel)
                            .crossfade(true)
                            .build()
                    },
                    contentDescription = artist.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(onClick = onPhotoClick)
                )
            }
            GalleryEditButton(
                contentDescription = stringResource(R.string.cd_edit_artist_cover),
                onClick = onEditPhoto,
                modifier = Modifier.align(Alignment.TopEnd)
            )
        }
        Spacer(modifier = Modifier.height(Dimens.Space20))
        Text(
            text = artist.name,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = titleColor,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = Dimens.Space8)
        )
        Spacer(modifier = Modifier.height(Dimens.Space4))
        Text(
            text = stringResource(
                R.string.artist_meta_format,
                artist.albumCount,
                artist.songCount,
                formatDuration(totalDurationMs)
            ),
            style = MaterialTheme.typography.bodySmall,
            color = subtitleColor,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(Dimens.Space20))

        LibraryCoupledActionButtons(
            primaryLabel = stringResource(R.string.play_all_action),
            primaryIcon = Icons.Rounded.PlayArrow,
            onPrimaryClick = onPlayAll,
            secondaryLabel = stringResource(R.string.shuffle_action),
            secondaryIcon = Icons.Rounded.Shuffle,
            onSecondaryClick = onShuffleAll,
            enabled = artist.songs.isNotEmpty()
        )
    }
    Spacer(modifier = Modifier.height(Dimens.Space12))
}
