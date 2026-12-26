package adnsson.musicplayer.ui.components.detail

import adnsson.musicplayer.R
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.sheet.ExpressiveActionBottomSheet
import adnsson.musicplayer.ui.components.sheet.SheetMenuAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

@Composable
internal fun ArtistOptionsSheet(
    artistName: String,
    artistSongs: List<Song>,
    isPinnedToHome: Boolean,
    onTogglePinArtistToHome: (() -> Unit)?,
    onPlayNext: (List<Song>) -> Unit,
    onAddToQueue: (List<Song>) -> Unit,
    onRequestPlaylist: (List<Song>) -> Unit,
    onRequestDelete: (List<Song>) -> Unit,
    onDismiss: () -> Unit
) {
    val pinLabel = stringResource(
        if (isPinnedToHome) R.string.unpin_from_home_action
        else R.string.pin_to_home_action
    )
    val sheetActions = buildList {
        add(
            SheetMenuAction(
                label = stringResource(R.string.play_next_action),
                icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                onClick = { onPlayNext(artistSongs) }
            )
        )
        add(
            SheetMenuAction(
                label = stringResource(R.string.add_to_queue_action),
                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                onClick = { onAddToQueue(artistSongs) }
            )
        )
        add(
            SheetMenuAction(
                label = stringResource(R.string.add_to_playlist_action),
                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                onClick = { onRequestPlaylist(artistSongs) }
            )
        )
        if (onTogglePinArtistToHome != null) {
            add(
                SheetMenuAction(
                    label = pinLabel,
                    icon = Icons.Rounded.PushPin,
                    onClick = onTogglePinArtistToHome
                )
            )
        }
        add(
            SheetMenuAction(
                label = stringResource(R.string.delete_from_device_action),
                icon = Icons.Rounded.DeleteForever,
                isDestructive = true,
                onClick = { onRequestDelete(artistSongs) }
            )
        )
    }
    ExpressiveActionBottomSheet(
        title = artistName,
        actions = sheetActions,
        onDismiss = onDismiss
    )
}
