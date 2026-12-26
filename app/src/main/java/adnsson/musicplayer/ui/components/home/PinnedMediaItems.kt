package adnsson.musicplayer.ui.components.home

import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import adnsson.musicplayer.ui.components.sheet.ExpressiveActionBottomSheet
import adnsson.musicplayer.ui.components.sheet.SheetMenuAction
import adnsson.musicplayer.R
import adnsson.musicplayer.util.groupCardShape
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.GroupPosition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PushPin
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PinnedGridCard(
    title: String,
    subtitle: String,
    coverUri: Any?,
    fallbackIcon: ImageVector,
    isCircular: Boolean,
    removeLabel: String,
    onRemove: (() -> Unit)?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    removeIcon: ImageVector = Icons.Rounded.PushPin,
    onSelect: (() -> Unit)? = null,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onPlay: (() -> Unit)? = null,
    showPause: Boolean = false
) {
    var showOptions by remember { mutableStateOf(false) }
    val onLongClick: (() -> Unit)? = if (isSelectionMode) {
        null
    } else {
        onRemove?.let { { showOptions = true } }
    }
    val shape = RoundedCornerShape(Dimens.Space24)
    Surface(
        shape = shape,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (isSelected) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, shape) else Modifier
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Column(modifier = Modifier.padding(Dimens.Space8)) {
            Box {
                PinnedCover(
                    coverUri = coverUri,
                    fallbackIcon = fallbackIcon,
                    shape = if (isCircular) CircleShape else RoundedCornerShape(Dimens.Space18),
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                )
                if (isSelectionMode) {
                    SelectionMark(
                        isSelected = isSelected,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(Dimens.Space8)
                            .background(MaterialTheme.colorScheme.surface, CircleShape)
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = Dimens.Space6, top = Dimens.Space6)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    PinnedTexts(title, subtitle)
                }
                if (onPlay != null && !isSelectionMode) {
                    IconButton(onClick = onPlay, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = if (showPause) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.play_pause_desc),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(Dimens.Space26)
                        )
                    }
                }
            }
        }
    }
    if (showOptions && onRemove != null) {
        PinnedOptionsSheet(title, removeLabel, removeIcon, onSelect, onRemove) { showOptions = false }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PinnedListRow(
    title: String,
    subtitle: String,
    coverUri: Any?,
    fallbackIcon: ImageVector,
    isCircular: Boolean,
    position: GroupPosition,
    removeLabel: String,
    onRemove: (() -> Unit)?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    removeIcon: ImageVector = Icons.Rounded.PushPin,
    onSelect: (() -> Unit)? = null,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false
) {
    var showOptions by remember { mutableStateOf(false) }
    val onLongClick: (() -> Unit)? = if (isSelectionMode) {
        null
    } else {
        onRemove?.let { { showOptions = true } }
    }
    val shape = groupCardShape(position)
    Surface(
        shape = shape,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.Space16, vertical = 1.dp)
            .clip(shape)
            .then(
                if (isSelected) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, shape) else Modifier
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = Dimens.Space12, vertical = Dimens.Space8)
        ) {
            PinnedCover(
                coverUri = coverUri,
                fallbackIcon = fallbackIcon,
                shape = if (isCircular) CircleShape else RoundedCornerShape(Dimens.Space12),
                modifier = Modifier.size(52.dp)
            )
            Spacer(modifier = Modifier.width(Dimens.Space12))
            Column(modifier = Modifier.weight(1f)) {
                PinnedTexts(title, subtitle)
            }
            if (isSelectionMode) {
                SelectionMark(isSelected = isSelected, modifier = Modifier.padding(start = Dimens.Space8))
            }
        }
    }
    if (showOptions && onRemove != null) {
        PinnedOptionsSheet(title, removeLabel, removeIcon, onSelect, onRemove) { showOptions = false }
    }
}

@Composable
private fun PinnedCover(coverUri: Any?, fallbackIcon: ImageVector, shape: Shape, modifier: Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
    ) {
        Icon(
            imageVector = fallbackIcon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (coverUri != null) {
            AsyncImage(
                model = coverUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun PinnedTexts(title: String, subtitle: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
    Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun SelectionMark(isSelected: Boolean, modifier: Modifier = Modifier) {
    Icon(
        imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
        contentDescription = null,
        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
    )
}

@Composable
private fun PinnedOptionsSheet(
    title: String,
    removeLabel: String,
    removeIcon: ImageVector,
    onSelect: (() -> Unit)?,
    onRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    val selectLabel = stringResource(R.string.select_action)
    ExpressiveActionBottomSheet(
        title = title,
        actions = buildList {
            if (onSelect != null) {
                add(SheetMenuAction(selectLabel, Icons.Rounded.CheckCircle, onClick = onSelect))
            }
            add(SheetMenuAction(removeLabel, removeIcon, onClick = onRemove))
        },
        onDismiss = onDismiss
    )
}
