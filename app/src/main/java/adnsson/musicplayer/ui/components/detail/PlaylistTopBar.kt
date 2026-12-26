package adnsson.musicplayer.ui.components.detail

import adnsson.musicplayer.R
import adnsson.musicplayer.ui.components.buttons.TopBarActionButton
import adnsson.musicplayer.ui.components.detail.DetailTopBar
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource

@Composable
internal fun BoxScope.PlaylistTopBar(
    title: String,
    subtitle: String,
    topBarAlpha: Float,
    isEditMode: Boolean,
    canSave: Boolean,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
    onMenu: () -> Unit,
    locked: Boolean = false
) {
    DetailTopBar(
        title = title,
        subtitle = subtitle,
        alpha = topBarAlpha,
        showTitle = !isEditMode,
        locked = locked,
        navigation = {
            if (isEditMode) {
                TopBarActionButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.btn_cancel),
                    onClick = onCancel,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
                        alpha = 0.78f + (0.22f * topBarAlpha)
                    ),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            } else {
                TopBarActionButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.back_desc),
                    onClick = {
                        onBack()
                    },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
                        alpha = 0.78f + (0.22f * topBarAlpha)
                    ),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        actions = {
            if (isEditMode) {
                TopBarActionButton(
                    icon = Icons.Rounded.Check,
                    contentDescription = stringResource(R.string.btn_save),
                    onClick = { if (canSave) onSave() },
                    containerColor = if (canSave) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    tint = if (canSave) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    }
                )
            } else {
                TopBarActionButton(
                    icon = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.more_options_desc),
                    onClick = { onMenu() },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
                        alpha = 0.78f + (0.22f * topBarAlpha)
                    ),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    )
}
