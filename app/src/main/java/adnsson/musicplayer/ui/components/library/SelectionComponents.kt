package adnsson.musicplayer.ui.components.library

import adnsson.musicplayer.ui.components.buttons.MultiIconPillGroup
import adnsson.musicplayer.ui.components.buttons.PillIconAction
import adnsson.musicplayer.R
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.GroupPosition
import adnsson.musicplayer.util.groupCardShape
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Deselect
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class SelectionMenuAction(
    val icon: ImageVector,
    val label: String,
    val isDestructive: Boolean = false,
    val onClick: () -> Unit
)

@Composable
fun SelectionMenuPopup(
    selectedCount: Int,
    onClearSelection: () -> Unit,
    actions: List<SelectionMenuAction>,
    modifier: Modifier = Modifier,
    totalCount: Int = 0,
    onSelectAll: (() -> Unit)? = null,
    onDeselectAll: (() -> Unit)? = null
) {
    val host = LocalSelectionSheetHost.current
    if (host != null) {
        SelectionSheetAnchor(host) {
            SelectionSheet(
                selectedCount, onClearSelection, actions, Modifier,
                totalCount, onSelectAll, onDeselectAll
            )
        }
    } else {
        SelectionSheet(
            selectedCount, onClearSelection, actions, modifier,
            totalCount, onSelectAll, onDeselectAll
        )
    }
}

@Composable
private fun SelectionSheet(
    selectedCount: Int,
    onClearSelection: () -> Unit,
    actions: List<SelectionMenuAction>,
    modifier: Modifier,
    totalCount: Int,
    onSelectAll: (() -> Unit)?,
    onDeselectAll: (() -> Unit)?
) {
    var isCollapsed by remember { mutableStateOf(false) }
    val popupShape = RoundedCornerShape(topStart = Dimens.Space28, topEnd = Dimens.Space28)

    Surface(
        shape = popupShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = Dimens.Space12,
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                var dragY = 0f
                detectVerticalDragGestures(
                    onDragStart = { dragY = 0f },
                    onVerticalDrag = { change, amount ->
                        change.consume()
                        dragY += amount
                    },
                    onDragEnd = {
                        if (dragY > 36.dp.toPx()) isCollapsed = true
                        else if (dragY < -36.dp.toPx()) isCollapsed = false
                    }
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Dimens.Space20)
                .padding(bottom = Dimens.Space24)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isCollapsed = !isCollapsed }
                    .padding(vertical = 22.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(Dimens.Space4)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.Space4)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClearSelection)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.btn_cancel),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(Dimens.Space20)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(Dimens.Space14))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { isCollapsed = !isCollapsed }
                ) {
                    Text(
                        text = stringResource(R.string.selected_count_format, selectedCount),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isCollapsed) stringResource(R.string.selection_slide_up_hint) else stringResource(R.string.selection_tap_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val pillActions = buildList {
                    if (onSelectAll != null && (totalCount <= 0 || selectedCount < totalCount)) {
                        add(
                            PillIconAction(
                                icon = Icons.Rounded.SelectAll,
                                contentDescription = stringResource(R.string.select_all_action),
                                tint = MaterialTheme.colorScheme.primary,
                                onClick = onSelectAll
                            )
                        )
                    }
                    if (selectedCount > 0) {
                        add(
                            PillIconAction(
                                icon = Icons.Rounded.Deselect,
                                contentDescription = stringResource(R.string.deselect_action),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                onClick = onDeselectAll ?: onClearSelection
                            )
                        )
                    }
                }

                if (pillActions.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(Dimens.Space8))
                    MultiIconPillGroup(
                        actions = pillActions,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                }
            }

            AnimatedVisibility(
                visible = !isCollapsed,
                enter = expandVertically(
                    animationSpec = tween(240, easing = FastOutSlowInEasing),
                    expandFrom = Alignment.Top
                ) + fadeIn(tween(180)),
                exit = shrinkVertically(
                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                    shrinkTowards = Alignment.Top
                ) + fadeOut(tween(150))
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = Dimens.Space14)
                ) {
                    actions.forEachIndexed { index, action ->
                        val pos = when {
                            actions.size == 1 -> GroupPosition.SINGLE
                            index == 0 -> GroupPosition.TOP
                            index == actions.lastIndex -> GroupPosition.BOTTOM
                            else -> GroupPosition.MIDDLE
                        }
                        val itemShape = groupCardShape(pos)

                        val rowBg = if (action.isDestructive) {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        }
                        val iconContainerBg = if (action.isDestructive) {
                            MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        }
                        val iconTint = if (action.isDestructive) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        }
                        val textTint = if (action.isDestructive) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }

                        Surface(
                            shape = itemShape,
                            color = rowBg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(itemShape)
                                .clickable(onClick = action.onClick)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Dimens.Space14, vertical = Dimens.Space12)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(iconContainerBg)
                                ) {
                                    Icon(
                                        imageVector = action.icon,
                                        contentDescription = null,
                                        tint = iconTint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(Dimens.Space14))

                                Text(
                                    text = action.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = textTint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SelectionActionPillBar(
    selectedCount: Int,
    onClearSelection: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDelete: () -> Unit,
    horizontalPadding: Dp = Dimens.Space16,
    modifier: Modifier = Modifier,
    totalCount: Int = 0,
    onSelectAll: (() -> Unit)? = null,
    onDeselectAll: (() -> Unit)? = null,
    onFavorite: (() -> Unit)? = null,
    favoriteLabel: String? = null,
    onPinToHome: (() -> Unit)? = null,
    pinLabel: String? = null,
    deleteLabel: String? = null
) {
    val actions = buildList {
        add(
            SelectionMenuAction(
                icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                label = stringResource(R.string.play_next_action),
                onClick = onPlayNext
            )
        )
        add(
            SelectionMenuAction(
                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                label = stringResource(R.string.add_to_queue_action),
                onClick = onAddToQueue
            )
        )
        add(
            SelectionMenuAction(
                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                label = stringResource(R.string.add_to_playlist_action),
                onClick = onAddToPlaylist
            )
        )
        if (onFavorite != null) {
            add(
                SelectionMenuAction(
                    icon = Icons.Rounded.Favorite,
                    label = favoriteLabel ?: stringResource(R.string.add_to_favorites_action),
                    onClick = onFavorite
                )
            )
        }
        if (onPinToHome != null) {
            add(
                SelectionMenuAction(
                    icon = Icons.Rounded.PushPin,
                    label = pinLabel ?: stringResource(R.string.pin_to_home_action),
                    onClick = onPinToHome
                )
            )
        }
        add(
            SelectionMenuAction(
                icon = Icons.Rounded.DeleteForever,
                label = deleteLabel ?: stringResource(R.string.btn_delete),
                isDestructive = true,
                onClick = onDelete
            )
        )
    }

    SelectionMenuPopup(
        selectedCount = selectedCount,
        totalCount = totalCount,
        onSelectAll = onSelectAll,
        onDeselectAll = onDeselectAll,
        onClearSelection = onClearSelection,
        modifier = modifier.padding(horizontal = horizontalPadding),
        actions = actions
    )
}
