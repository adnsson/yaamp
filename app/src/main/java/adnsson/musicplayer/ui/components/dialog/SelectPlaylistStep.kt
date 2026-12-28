package adnsson.musicplayer.ui.components.dialog

import androidx.compose.material3.Button
import adnsson.musicplayer.R
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.feedback.ScallopEmptyStateBadge
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.GroupPosition
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private fun dialogGroupPosition(index: Int, size: Int): GroupPosition = when {
    size <= 1 -> GroupPosition.SINGLE
    index == 0 -> GroupPosition.TOP
    index == size - 1 -> GroupPosition.BOTTOM
    else -> GroupPosition.MIDDLE
}

@Composable
internal fun SelectPlaylistStep(
    songs: List<Song>,
    playlists: List<PlaylistEntity>,
    allSongsMap: Map<Long, Song>,
    onClickNewPlaylist: () -> Unit,
    onSelectPlaylist: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val incomingIds = remember(songs) { songs.map { it.id }.toSet() }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.Space20, vertical = Dimens.Space24)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(52.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(Dimens.Space24)
                )
            }
        }

        Spacer(modifier = Modifier.height(Dimens.Space14))

        Text(
            text = stringResource(R.string.playlist_add_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(Dimens.Space4))

        Text(
            text = context.resources.getQuantityString(R.plurals.playlist_songs_selected, songs.size, songs.size),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(Dimens.Space16))

        if (playlists.isEmpty()) {
            // Tanpa tinggi tetap agar teks di bawah badge tidak terpotong.
            ScallopEmptyStateBadge(
                message = stringResource(R.string.playlist_picker_empty),
                icon = Icons.AutoMirrored.Rounded.QueueMusic
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp)
            ) {
                itemsIndexed(
                    items = playlists,
                    key = { _, playlist -> "add_pl_${playlist.id}" }
                ) { idx, playlist ->
                    val coverUri = playlist.trackIds.firstOrNull()?.let { allSongsMap[it]?.albumArtUri }
                    val existingCount = remember(playlist.trackIds, incomingIds) {
                        playlist.trackIds.count { it in incomingIds }
                    }
                    val baseCountText = context.resources.getQuantityString(
                        R.plurals.home_search_songs_count,
                        playlist.trackIds.size,
                        playlist.trackIds.size
                    )
                    val subtitleText = if (existingCount > 0) {
                        context.getString(R.string.playlist_existing_count, baseCountText, existingCount)
                    } else {
                        baseCountText
                    }

                    PlaylistPickerRow(
                        name = playlist.name,
                        subtitle = subtitleText,
                        coverUri = coverUri,
                        position = dialogGroupPosition(idx, playlists.size),
                        onClick = { onSelectPlaylist(playlist.id) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(Dimens.Space18))

        Row(
            horizontalArrangement = Arrangement.spacedBy(Dimens.Space10),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
            ) {
                Text(
                    text = stringResource(R.string.btn_cancel),
                    fontWeight = FontWeight.SemiBold
                )
            }

            Button(
                onClick = onClickNewPlaylist,
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(Dimens.Space20)
                )
                Spacer(modifier = Modifier.width(Dimens.Space8))
                Text(
                    text = stringResource(R.string.new_playlist_action),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
