package adnsson.musicplayer.ui.dialogs

import adnsson.musicplayer.R
import adnsson.musicplayer.ui.components.sheet.NameInputSheet
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

@Composable
fun SaveQueueAsPlaylistSheet(
    playlistName: String,
    onPlaylistNameChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    NameInputSheet(
        title = stringResource(R.string.save_queue_dialog_title),
        icon = Icons.Rounded.PlaylistAdd,
        label = stringResource(R.string.playlist_name_label),
        value = playlistName,
        onValueChange = onPlaylistNameChange,
        onDismiss = onDismiss,
        onConfirm = onConfirm
    )
}
