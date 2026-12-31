package adnsson.musicplayer.ui.components.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import adnsson.musicplayer.R
import adnsson.musicplayer.model.ScanFilter
import adnsson.musicplayer.util.GroupPosition
import adnsson.musicplayer.util.groupCardShape
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

@Composable
internal fun LibraryScanSettings(
    filter: ScanFilter,
    folders: Map<String, Int>,
    songCount: Int,
    isScanning: Boolean,
    onScan: () -> Unit,
    onFilterChange: (ScanFilter) -> Unit
) {
    var showFolders by remember { mutableStateOf(false) }

    Surface(
        shape = groupCardShape(GroupPosition.MIDDLE),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
    Column(Modifier.padding(Dimens.Space16)) {
        Text(stringResource(R.string.songs_count_format, songCount), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(Dimens.Space8))
        Button(onClick = onScan, enabled = !isScanning, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(if (isScanning) R.string.scan_running else R.string.scan_now))
        }
    }
    }

    Spacer(Modifier.height(Dimens.Space2))
    Surface(
        onClick = { showFolders = true },
        shape = groupCardShape(GroupPosition.MIDDLE),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
    Column(Modifier.padding(Dimens.Space16)) {
        Text(stringResource(R.string.scan_exclude_title), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.scan_exclude_count, filter.excludedFolders.size),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val excluded = filter.excludedFolders.sorted()
        if (excluded.isNotEmpty()) Spacer(Modifier.height(Dimens.Space12))
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space2)) {
            excluded.forEachIndexed { index, path ->
                ExcludedFolderCard(
                    path = path,
                    position = when {
                        excluded.size == 1 -> GroupPosition.SINGLE
                        index == 0 -> GroupPosition.TOP
                        index == excluded.lastIndex -> GroupPosition.BOTTOM
                        else -> GroupPosition.MIDDLE
                    },
                    onRemove = { onFilterChange(filter.copy(excludedFolders = filter.excludedFolders - path)) }
                )
            }
        }
    }
    }

    Spacer(Modifier.height(Dimens.Space2))
    val off = stringResource(R.string.scan_duration_off)
    SettingsSegmentedOptionCard(
        title = stringResource(R.string.scan_duration_title),
        subtitle = stringResource(R.string.scan_duration_desc),
        options = listOf(0, 30, 60, 120).map { Triple(it, if (it == 0) off else "${it}s", null) },
        selectedValue = filter.minDurationSec,
        onSelectValue = { onFilterChange(filter.copy(minDurationSec = it)) },
        position = GroupPosition.MIDDLE
    )

    if (showFolders) {
        FolderExcludePicker(
            excluded = filter.excludedFolders,
            songFolders = folders,
            onConfirm = {
                onFilterChange(filter.copy(excludedFolders = it))
                showFolders = false
            },
            onDismiss = { showFolders = false }
        )
    }
}

@Composable
private fun ExcludedFolderCard(path: String, position: GroupPosition, onRemove: () -> Unit) {
    val internal = "/storage/emulated/0"
    val parent = path.substringBeforeLast('/')
    val location = if (parent == internal || parent.startsWith("$internal/")) {
        stringResource(R.string.internal_storage) + parent.removePrefix(internal)
    } else {
        parent.removePrefix("/storage/")
    }
    Surface(
        shape = groupCardShape(position),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = Dimens.Space14, top = Dimens.Space6, end = Dimens.Space6, bottom = Dimens.Space6)
        ) {
            Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(Dimens.Space12))
            Column(Modifier.weight(1f)) {
                Text(
                    path.substringAfterLast('/'),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    location,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Rounded.Close, stringResource(R.string.scan_exclude_remove))
            }
        }
    }
}
