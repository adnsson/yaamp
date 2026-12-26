package adnsson.musicplayer.ui.components.detail

import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import adnsson.musicplayer.R
import adnsson.musicplayer.ui.components.sheet.ExpressiveActionBottomSheet
import adnsson.musicplayer.ui.components.sheet.SheetMenuAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

@Composable
internal fun SongAddActionsSheet(
    title: String,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onPlayNext: (() -> Unit)?,
    onAddToQueue: (() -> Unit)?,
    onAddToPlaylist: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val addActions = buildList {
        add(
            SheetMenuAction(
                label = stringResource(
                    if (isFavorite) R.string.remove_from_favorites_action else R.string.add_to_favorites_action
                ),
                icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                onClick = onToggleFavorite
            )
        )
        if (onPlayNext != null) {
            add(
                SheetMenuAction(
                    label = stringResource(R.string.play_next_action),
                    icon = Icons.Rounded.SkipNext,
                    onClick = onPlayNext
                )
            )
        }
        if (onAddToQueue != null) {
            add(
                SheetMenuAction(
                    label = stringResource(R.string.add_to_queue_action),
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    onClick = onAddToQueue
                )
            )
        }
        if (onAddToPlaylist != null) {
            add(
                SheetMenuAction(
                    label = stringResource(R.string.add_to_playlist_action),
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    onClick = onAddToPlaylist
                )
            )
        }
    }
    ExpressiveActionBottomSheet(
        actions = addActions,
        title = title,
        onDismiss = onDismiss
    )
}

@Composable
internal fun SongMoreActionsSheet(
    title: String,
    canDelete: Boolean,
    onRequestDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val moreActions = buildList {
        if (canDelete) {
            add(
                SheetMenuAction(
                    label = stringResource(R.string.btn_delete),
                    icon = Icons.Rounded.DeleteOutline,
                    isDestructive = true,
                    onClick = {
                        onDismiss()
                        onRequestDelete()
                    }
                )
            )
        }
    }
    if (moreActions.isNotEmpty()) {
        ExpressiveActionBottomSheet(
            actions = moreActions,
            title = title,
            onDismiss = onDismiss
        )
    } else {
        onDismiss()
    }
}
