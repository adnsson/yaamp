package adnsson.musicplayer.ui.components.detail

import androidx.compose.material.icons.rounded.Checklist
import adnsson.musicplayer.R
import adnsson.musicplayer.ui.components.buttons.MultiIconPillGroup
import adnsson.musicplayer.ui.components.buttons.PillIconAction
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight

@Composable
internal fun PlaylistSongsHeader(
    isReorderLocked: Boolean,
    onAddSongs: () -> Unit,
    onShuffleOrder: () -> Unit,
    onSelect: () -> Unit,
    onToggleLock: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Dimens.Space20, end = Dimens.Space16, top = Dimens.Space16, bottom = Dimens.Space8),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.tab_songs),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        val pillActions = buildList {
            if (!isReorderLocked) {
                add(
                    PillIconAction(
                        icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = stringResource(R.string.add_songs_action),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        onClick = { onAddSongs() }
                    )
                )
                add(
                    PillIconAction(
                        icon = Icons.Rounded.Shuffle,
                        contentDescription = stringResource(R.string.shuffle_action),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        onClick = {
                            onShuffleOrder()
                        }
                    )
                )
                add(
                    PillIconAction(
                        icon = Icons.Rounded.Checklist,
                        contentDescription = stringResource(R.string.select_action),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        onClick = onSelect
                    )
                )
            }
            add(
                PillIconAction(
                    icon = if (isReorderLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                    contentDescription = if (isReorderLocked) stringResource(R.string.unlock_reorder_desc) else stringResource(R.string.lock_reorder_desc),
                    tint = if (isReorderLocked) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.primary,
                    onClick = {
                        onToggleLock()
                    }
                )
            )
        }
        MultiIconPillGroup(
            actions = pillActions,
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    }
}
