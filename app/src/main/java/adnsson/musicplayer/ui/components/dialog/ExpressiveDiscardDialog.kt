package adnsson.musicplayer.ui.components.dialog

import adnsson.musicplayer.R
import adnsson.musicplayer.ui.dialogs.ExpressiveConfirmDeleteSheet
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

@Composable
fun ExpressiveDiscardDialog(
    count: Int,
    onDiscard: () -> Unit,
    onKeepEditing: () -> Unit
) {
    ExpressiveConfirmDeleteSheet(
        title = stringResource(R.string.tag_discard_title),
        message = stringResource(R.string.tag_discard_message, count),
        confirmLabel = stringResource(R.string.tag_discard),
        cancelLabel = stringResource(R.string.tag_keep_editing),
        icon = Icons.Rounded.DeleteOutline,
        confirmIcon = Icons.Rounded.DeleteOutline,
        onDismiss = onKeepEditing,
        onConfirm = onDiscard
    )
}
