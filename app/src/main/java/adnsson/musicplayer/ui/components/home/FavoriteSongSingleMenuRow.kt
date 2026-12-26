package adnsson.musicplayer.ui.components.home

import adnsson.musicplayer.ui.components.sheet.ExpressiveActionBottomSheet
import adnsson.musicplayer.ui.components.sheet.SheetMenuAction
import adnsson.musicplayer.R
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.library.SongPreferenceCard
import adnsson.musicplayer.util.GroupPosition
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

@Composable
internal fun FavoriteSongSingleMenuRow(
    song: Song,
    position: GroupPosition,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onTogglePlayPause: (() -> Unit)?,
    onUnfavorite: (() -> Unit)?,
    onSelect: (() -> Unit)? = null,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit
) {
    var showOptions by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxWidth()) {
        SongPreferenceCard(
            song = song,
            position = position,
            isCurrent = isCurrent,
            isPlaying = isPlaying,
            isFavorite = false,
            isSelectionMode = isSelectionMode,
            isSelected = isSelected,
            onTogglePlayPause = onTogglePlayPause.takeIf { !isSelectionMode },
            onLongClick = onUnfavorite?.takeIf { !isSelectionMode }?.let { { showOptions = true } },
            detailOnClick = true,
            onClick = onClick
        )
    }

    if (showOptions && onUnfavorite != null) {
        val selectLabel = stringResource(R.string.select_action)
        val removeLabel = stringResource(R.string.remove_from_favorites_action)
        ExpressiveActionBottomSheet(
            title = song.title,
            actions = buildList {
                if (onSelect != null) {
                    add(SheetMenuAction(selectLabel, Icons.Rounded.CheckCircle, onClick = onSelect))
                }
                add(SheetMenuAction(removeLabel, Icons.Rounded.FavoriteBorder, onClick = onUnfavorite))
            },
            onDismiss = { showOptions = false }
        )
    }
}
