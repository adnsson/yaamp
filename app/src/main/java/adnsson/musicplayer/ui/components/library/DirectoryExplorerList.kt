package adnsson.musicplayer.ui.components.library

import adnsson.musicplayer.R
import adnsson.musicplayer.data.storage.StorageKind
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Usb
import adnsson.musicplayer.model.FolderGroup
import adnsson.musicplayer.model.FolderSortOption
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.feedback.ScallopEmptyStateBadge
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.GroupPosition
import adnsson.musicplayer.util.groupCardShape
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DirectoryExplorerList(
    foldersIsEmpty: Boolean,
    directoryContent: ExplorerDirectoryContent,
    listState: LazyListState,
    hasMiniPlayer: Boolean,
    searchQuery: String,
    sortOption: FolderSortOption,
    isSortAscending: Boolean,
    isSelectionMode: Boolean,
    selectedFolderPaths: List<String>,
    selectedSongIds: List<Long>,
    onNavigateToPath: (String) -> Unit,
    onOpenLeafFolder: (FolderGroup) -> Unit,
    onPlayAll: (List<Song>) -> Unit,
    onPlaySong: ((Song, List<Song>) -> Unit)?,
    onToggleFolderSelection: (String) -> Unit,
    onToggleSongSelection: (Long) -> Unit,
    onFolderOptions: (FolderGroup) -> Unit,
    songRow: @Composable (Song, GroupPosition) -> Unit
) {
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listBottomPadding = navBottom + if (hasMiniPlayer) 172.dp else 96.dp

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(
            top = Dimens.Space2,
            bottom = listBottomPadding
        ),
        modifier = Modifier.fillMaxSize()
    ) {
        if (foldersIsEmpty) {
            item(key = "folders_empty") {
                val trimmedQuery = searchQuery.trim()
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        // Path bar berada di luar daftar; geser turun agar sejajar dengan tab Album.
                        .padding(top = 14.dp)
                        .fillParentMaxHeight(0.75f)
                        .fillMaxWidth()
                ) {
                    ScallopEmptyStateBadge(
                        message = if (trimmedQuery.isNotEmpty()) {
                            stringResource(R.string.home_search_no_results, trimmedQuery)
                        } else {
                            stringResource(R.string.empty_folders_library)
                        },
                        icon = if (trimmedQuery.isNotEmpty()) Icons.Rounded.Search else Icons.Rounded.Folder
                    )
                }
            }
        }

        itemsIndexed(
            items = directoryContent.subFolders,
            key = { _, folder -> "dir_${sortOption.name}_${isSortAscending}_${folder.path}" }
        ) { idx, folder ->
            val pos = when {
                directoryContent.subFolders.size == 1 -> GroupPosition.SINGLE
                idx == 0 -> GroupPosition.TOP
                idx == directoryContent.subFolders.lastIndex -> GroupPosition.BOTTOM
                else -> GroupPosition.MIDDLE
            }
            val shape = groupCardShape(pos)
            val isSelected = selectedFolderPaths.contains(folder.path)
            val isLeafFolder = folder.path in directoryContent.leafFolderPaths
            val storageKind = directoryContent.storageKinds[folder.path]

            Surface(
                shape = shape,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.Space16, vertical = 1.dp)
                    .clip(shape)
                    .then(
                        if (isSelected) {
                            Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, shape)
                        } else {
                            Modifier
                        }
                    )
                    .combinedClickable(
                        onClick = {
                            if (isSelectionMode) {
                                onToggleFolderSelection(folder.path)
                            } else if (isLeafFolder) {
                                onOpenLeafFolder(folder)
                            } else {
                                onNavigateToPath(folder.path)
                            }
                        },
                        onLongClick = if (storageKind != null) null else ({
                            if (!isSelectionMode) onFolderOptions(folder)
                            else if (!isSelected) onToggleFolderSelection(folder.path)
                        })
                    )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = Dimens.Space14, vertical = Dimens.Space12)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(Dimens.Space12))
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.secondaryContainer
                            )
                    ) {
                        Icon(
                            imageVector = when (storageKind) {
                                StorageKind.INTERNAL -> Icons.Rounded.Storage
                                StorageKind.SD_CARD -> Icons.Rounded.SdCard
                                StorageKind.USB -> Icons.Rounded.Usb
                                null -> Icons.Rounded.Folder
                            },
                            contentDescription = null,
                            tint = if (isSelected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(Dimens.Space24)
                        )
                        if (folder.coverUri != null) {
                            AsyncImage(
                                model = folder.coverUri,
                                contentDescription = folder.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(Dimens.Space14))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = folder.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(Dimens.Space2))
                        Text(
                            text = stringResource(R.string.songs_count_format, folder.songCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isSelectionMode) {
                        Icon(
                            imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (directoryContent.subFolders.isNotEmpty() && directoryContent.directSongs.isNotEmpty()) {
            item(key = "explorer_spacer") {
                Spacer(modifier = Modifier.height(Dimens.Space8))
            }
        }

        itemsIndexed(
            items = directoryContent.directSongs,
            key = { _, song -> "file_${sortOption.name}_${isSortAscending}_${song.id}" }
        ) { idx, song ->
            val pos = when {
                directoryContent.directSongs.size == 1 -> GroupPosition.SINGLE
                idx == 0 -> GroupPosition.TOP
                idx == directoryContent.directSongs.lastIndex -> GroupPosition.BOTTOM
                else -> GroupPosition.MIDDLE
            }
            songRow(song, pos)
        }
    }
}
