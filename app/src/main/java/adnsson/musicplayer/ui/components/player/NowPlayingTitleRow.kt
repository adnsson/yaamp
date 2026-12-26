package adnsson.musicplayer.ui.components.player

import adnsson.musicplayer.R
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.animation.playerSharedElement
import adnsson.musicplayer.ui.components.buttons.SpinningIconButton
import adnsson.musicplayer.ui.components.library.LocalOpenSongDetail
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NowPlayingTitleRow(
    song: Song,
    colors: NowPlayingControlColors,
    isFavorite: Boolean,
    onToggleFavorite: (() -> Unit)?,
    onOpenArtist: (String) -> Unit
) {
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val primaryColor = MaterialTheme.colorScheme.primary
    val openSongDetail = LocalOpenSongDetail.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = onSurfaceColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                modifier = Modifier
                    .playerSharedElement("player_title_${song.id}")
                    .clip(RoundedCornerShape(Dimens.Space8))
                    .clickable(enabled = openSongDetail != null) { openSongDetail?.invoke(song) }
                    .basicMarquee(
                        iterations = Int.MAX_VALUE,
                        initialDelayMillis = 1500,
                        repeatDelayMillis = 1500,
                        velocity = 36.dp
                    )
            )
            Spacer(modifier = Modifier.height(Dimens.Space4))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Dimens.Space8),
                verticalArrangement = Arrangement.spacedBy(Dimens.Space2)
            ) {
                song.artistNames.forEachIndexed { index, artistName ->
                    Text(
                        text = artistName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .then(if (index == 0) Modifier.playerSharedElement("player_artist_${song.id}") else Modifier)
                            .clip(RoundedCornerShape(Dimens.Space8))
                            .clickable { onOpenArtist(artistName) }
                            .padding(vertical = Dimens.Space2)
                    )
                }
            }
        }

        if (onToggleFavorite != null) {
            Spacer(modifier = Modifier.width(Dimens.Space8))
            Surface(
                shape = CircleShape,
                color = if (isFavorite) colors.activeBg else colors.inactiveBg
            ) {
                SpinningIconButton(
                    icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = stringResource(
                        if (isFavorite) R.string.unfavorite_action else R.string.favorite_action
                    ),
                    onClick = onToggleFavorite,
                    tint = if (isFavorite) colors.activeTint else colors.inactiveTint
                )
            }
        }
    }
}
