package adnsson.musicplayer.ui.components.sheet

import adnsson.musicplayer.R
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

@Composable
internal fun LibraryItemOptionsSheet(
    title: String,
    onSelect: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    isPinnedToHome: Boolean = false,
    onTogglePin: (() -> Unit)? = null,
    onRename: (() -> Unit)? = null
) {
    val actions = buildList {
        add(SheetMenuAction(stringResource(R.string.select_action), Icons.Rounded.CheckCircle, onClick = onSelect))
        add(SheetMenuAction(stringResource(R.string.play_next_action), Icons.AutoMirrored.Rounded.PlaylistPlay, onClick = onPlayNext))
        add(SheetMenuAction(stringResource(R.string.add_to_queue_action), Icons.AutoMirrored.Rounded.QueueMusic, onClick = onAddToQueue))
        add(SheetMenuAction(stringResource(R.string.add_to_playlist_action), Icons.AutoMirrored.Rounded.PlaylistAdd, onClick = onAddToPlaylist))
        if (onTogglePin != null) {
            val pinLabel = stringResource(
                if (isPinnedToHome) R.string.unpin_from_home_action else R.string.pin_to_home_action
            )
            add(SheetMenuAction(pinLabel, Icons.Rounded.PushPin, onClick = onTogglePin))
        }
        if (onRename != null) {
            add(SheetMenuAction(stringResource(R.string.rename_action), Icons.Rounded.DriveFileRenameOutline, onClick = onRename))
        }

        add(
            SheetMenuAction(
                label = stringResource(R.string.delete_from_device_action),
                icon = Icons.Rounded.DeleteForever,
                isDestructive = true,
                onClick = onDelete
            )
        )
    }
    ExpressiveActionBottomSheet(title = title, actions = actions, onDismiss = onDismiss)
}
