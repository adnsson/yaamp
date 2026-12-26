package adnsson.musicplayer.ui.components.library

import adnsson.musicplayer.R
import adnsson.musicplayer.ui.components.sheet.NameInputSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource

@Composable
internal fun ExpressivePlaylistNameDialog(
    title: String,
    confirmLabel: String,
    icon: ImageVector,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var textValue by remember(initialName) { mutableStateOf(initialName) }

    NameInputSheet(
        title = title,
        icon = icon,
        label = stringResource(R.string.playlist_name_label),
        value = textValue,
        onValueChange = { textValue = it },
        onDismiss = onDismiss,
        onConfirm = { onConfirm(textValue.trim()) },
        showClear = true,
        confirmLabel = confirmLabel
    )
}
