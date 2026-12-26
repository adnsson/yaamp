package adnsson.musicplayer.ui.components.sheet

import adnsson.musicplayer.R
import adnsson.musicplayer.ui.components.sheet.ExpressiveActionBottomSheet
import adnsson.musicplayer.ui.components.sheet.SheetMenuAction
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource

@Composable
internal fun PlaylistOptionsSheet(
    title: String,
    isPinnedToHome: Boolean,
    onEdit: (() -> Unit)?,
    onTogglePin: (() -> Unit)?,
    onExport: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val pinLabel = stringResource(
        if (isPinnedToHome) R.string.unpin_from_home_action
        else R.string.pin_to_home_action
    )
    val sheetActions = buildList {
        if (onEdit != null) {
            add(
                SheetMenuAction(
                    label = stringResource(R.string.action_edit),
                    icon = Icons.Rounded.Edit,
                    onClick = onEdit
                )
            )
        }
        if (onTogglePin != null) {
            add(
                SheetMenuAction(
                    label = pinLabel,
                    icon = Icons.Rounded.PushPin,
                    onClick = onTogglePin
                )
            )
        }
        add(
            SheetMenuAction(
                label = stringResource(R.string.export_action),
                icon = Icons.Rounded.IosShare,
                onClick = onExport
            )
        )
        add(
            SheetMenuAction(
                label = stringResource(R.string.delete_playlist_action),
                icon = Icons.Rounded.Delete,
                isDestructive = true,
                onClick = { onDelete() }
            )
        )
    }
    ExpressiveActionBottomSheet(
        title = title,
        actions = sheetActions,
        onDismiss = onDismiss
    )
}
