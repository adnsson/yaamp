package adnsson.musicplayer.ui.components.dialog

import adnsson.musicplayer.R
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.GroupPosition
import adnsson.musicplayer.util.groupCardShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

@Composable
internal fun FolderOrGroupRow(
    group: SongBrowserGroup,
    category: AddSongBrowseCategory,
    showArtwork: Boolean,
    existingTrackIds: Set<Long>,
    selectedIds: MutableList<Long>,
    onOpen: () -> Unit,
    position: GroupPosition
) {
    val addableIds = group.songs.map { it.id }.filterNot { it in existingTrackIds }
    val selectedInGroupCount = addableIds.count { it in selectedIds }
    val isAllGroupSelected = addableIds.isNotEmpty() && selectedInGroupCount == addableIds.size

    Surface(
        shape = groupCardShape(position),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clip(groupCardShape(position))
            .clickable(onClick = onOpen)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = Dimens.Space14, vertical = 7.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(
                        if (category == AddSongBrowseCategory.ARTIST) CircleShape
                        else RoundedCornerShape(Dimens.Space12)
                    )
                    .background(MaterialTheme.colorScheme.secondaryContainer)
            ) {
                if (!showArtwork || group.coverUri == null) {
                    Icon(
                        imageVector = category.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    AsyncImage(
                        model = group.coverUri,
                        contentDescription = group.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Spacer(modifier = Modifier.width(Dimens.Space14))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = group.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (selectedInGroupCount > 0) {
                        stringResource(R.string.group_chosen_format, group.subtitle, selectedInGroupCount)
                    } else {
                        group.subtitle
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selectedInGroupCount > 0) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Checkbox(
                checked = isAllGroupSelected,
                enabled = addableIds.isNotEmpty(),
                onCheckedChange = { checked ->
                    if (checked) {
                        addableIds.forEach { id ->
                            if (id !in selectedIds) selectedIds.add(id)
                        }
                    } else {
                        selectedIds.removeAll(addableIds.toSet())
                    }
                }
            )
        }
    }
}
