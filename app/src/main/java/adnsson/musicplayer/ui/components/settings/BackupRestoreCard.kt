package adnsson.musicplayer.ui.components.settings

import androidx.compose.runtime.saveable.rememberSaveable
import adnsson.musicplayer.ui.dialogs.BackupOptionsSheet
import adnsson.musicplayer.data.backup.BackupCategory
import adnsson.musicplayer.R
import adnsson.musicplayer.data.backup.BackupRestoreManager
import adnsson.musicplayer.ui.dialogs.RestoreBackupConfirmSheet
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.GroupPosition
import adnsson.musicplayer.util.groupCardShape
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight

@Composable
internal fun BackupRestoreCard(
    isBusy: Boolean,
    statusText: String?,
    onExportToUri: (Uri, Set<BackupCategory>) -> Unit,
    onRestoreFromUri: (Uri) -> Unit,
    position: GroupPosition
) {
    val context = LocalContext.current
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }

    val pendingFileName = remember(pendingRestoreUri) {
        val uri = pendingRestoreUri ?: return@remember null
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull() ?: uri.lastPathSegment
    }

    // Disimpan sebagai nama agar bertahan saat activity dibuat ulang di balik pemilih file.
    var selectedNames by rememberSaveable { mutableStateOf(BackupCategory.entries.map { it.name }) }
    var showOptions by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) onExportToUri(uri, selectedNames.map { BackupCategory.valueOf(it) }.toSet())
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) pendingRestoreUri = uri
    }

    if (showOptions) {
        BackupOptionsSheet(
            selected = selectedNames.map { BackupCategory.valueOf(it) }.toSet(),
            onToggle = { category ->
                selectedNames = if (category.name in selectedNames) {
                    selectedNames - category.name
                } else {
                    selectedNames + category.name
                }
            },
            onConfirm = {
                showOptions = false
                exportLauncher.launch(BackupRestoreManager.defaultFileName())
            },
            onDismiss = { showOptions = false }
        )
    }

    if (pendingRestoreUri != null) {
        RestoreBackupConfirmSheet(
            fileName = pendingFileName,
            onDismiss = { pendingRestoreUri = null },
            onConfirm = {
                val target = pendingRestoreUri ?: return@RestoreBackupConfirmSheet
                pendingRestoreUri = null
                onRestoreFromUri(target)
            }
        )
    }

    Surface(
        shape = groupCardShape(position),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(Dimens.Space16),
            verticalArrangement = Arrangement.spacedBy(Dimens.Space12)
        ) {
            Text(
                text = stringResource(R.string.settings_backup_restore_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = stringResource(R.string.settings_backup_restore_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.Space10)
            ) {
                FilledTonalButton(
                    onClick = { showOptions = true },
                    enabled = !isBusy,
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.UploadFile,
                        contentDescription = null,
                        modifier = Modifier.size(Dimens.Space18)
                    )
                    Spacer(Modifier.width(Dimens.Space8))
                    Text(stringResource(R.string.backup_action))
                }
                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("application/zip", "application/json", "*/*")) },
                    enabled = !isBusy,
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Restore,
                        contentDescription = null,
                        modifier = Modifier.size(Dimens.Space18)
                    )
                    Spacer(Modifier.width(Dimens.Space8))
                    Text(stringResource(R.string.restore_action))
                }
            }
            if (isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            statusText?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
