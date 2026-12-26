package adnsson.musicplayer.ui.dialogs

import adnsson.musicplayer.R
import adnsson.musicplayer.data.backup.BackupCategory
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.GroupPosition
import adnsson.musicplayer.util.groupCardShape
import adnsson.musicplayer.util.groupPositionFor
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BackupOptionsSheet(
    selected: Set<BackupCategory>,
    onToggle: (BackupCategory) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.Space24)
                .padding(bottom = Dimens.Space24)
        ) {
            Text(
                text = stringResource(R.string.backup_options_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = Dimens.Space8)
            )
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
                BackupCategory.entries.forEachIndexed { index, category ->
                    BackupOptionCard(
                        category = category,
                        checked = category in selected,
                        position = groupPositionFor(index, BackupCategory.entries.size),
                        onToggle = { onToggle(category) }
                    )
                }
            }
            Button(
                onClick = onConfirm,
                enabled = selected.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Dimens.Space12)
            ) {
                Text(stringResource(R.string.backup_action))
            }
        }
    }
}

@Composable
private fun BackupOptionCard(
    category: BackupCategory,
    checked: Boolean,
    position: GroupPosition,
    onToggle: () -> Unit
) {
    val shape = groupCardShape(position)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() })
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.Space12),
            modifier = Modifier.padding(Dimens.Space16)
        ) {
            Checkbox(checked = checked, onCheckedChange = null)
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(category.titleRes), style = MaterialTheme.typography.titleSmall)
                Text(
                    text = stringResource(category.descRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
