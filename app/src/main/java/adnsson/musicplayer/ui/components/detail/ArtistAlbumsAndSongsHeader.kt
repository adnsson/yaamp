package adnsson.musicplayer.ui.components.detail

import adnsson.musicplayer.ui.components.feedback.TapLock
import adnsson.musicplayer.R
import adnsson.musicplayer.model.AlbumGroup
import adnsson.musicplayer.model.AlbumSortOption
import adnsson.musicplayer.model.SongSortOption
import adnsson.musicplayer.ui.components.buttons.MultiIconPillGroup
import adnsson.musicplayer.ui.components.buttons.PillIconAction
import adnsson.musicplayer.ui.components.buttons.SpinningIconButton
import adnsson.musicplayer.ui.components.sheet.ExpressiveSortBottomSheet
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ArtistAlbumsAndSongsHeader(
    albums: List<AlbumGroup>,
    albumRowState: LazyListState,
    albumSort: AlbumSortOption,
    albumSortAscending: Boolean,
    onAlbumSortChange: (AlbumSortOption, Boolean) -> Unit,
    selectedAlbumIds: MutableList<Long>,
    isAlbumSelectionMode: Boolean,
    onSelectAlbum: (AlbumGroup) -> Unit,
    onAlbumOptions: (AlbumGroup) -> Unit,
    isSongListCollapsed: Boolean,
    onToggleSongListCollapsed: () -> Unit,
    isSongSelectionMode: Boolean,
    songSort: SongSortOption,
    songSortAscending: Boolean,
    onSongSortChange: (SongSortOption, Boolean) -> Unit,
    sectionTitleColor: Color,
    albumTitleColor: Color,
    albumSubtitleColor: Color
) {
    var showAlbumSortSheet by remember { mutableStateOf(false) }
    var showSongSortSheet by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = Dimens.Space20,
                    end = Dimens.Space16,
                    top = Dimens.Space16,
                    bottom = Dimens.Space8
                )
        ) {
            Text(
                text = stringResource(R.string.tab_albums),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = sectionTitleColor,
                modifier = Modifier.weight(1f)
            )
            if (!isAlbumSelectionMode) {
                TapLock(locked = isSongSelectionMode) {
                    MultiIconPillGroup(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        actions = listOf(
                            PillIconAction(
                                icon = Icons.AutoMirrored.Rounded.Sort,
                                contentDescription = stringResource(R.string.sort_action),
                                tint = MaterialTheme.colorScheme.onSurface,
                                onClick = { showAlbumSortSheet = true }
                            ),
                            PillIconAction(
                                icon = if (isSongListCollapsed) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                                contentDescription = if (isSongListCollapsed) {
                                    stringResource(R.string.expand_songs_list_desc)
                                } else {
                                    stringResource(R.string.collapse_songs_list_desc)
                                },
                                tint = if (isSongListCollapsed) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                onClick = onToggleSongListCollapsed
                            )
                        )
                    )
                }
            }
        }

        LazyRow(
            state = albumRowState,
            contentPadding = PaddingValues(horizontal = Dimens.Space16),
            horizontalArrangement = Arrangement.spacedBy(Dimens.Space12)
        ) {
            items(albums, key = { "${albumSort.name}_${albumSortAscending}_${it.id}" }) { album ->
                val isAlbumSelected = selectedAlbumIds.contains(album.id)
                ArtistAlbumCarouselCard(
                    album = album,
                    titleColor = albumTitleColor,
                    subtitleColor = albumSubtitleColor,
                    isSelectionMode = isAlbumSelectionMode,
                    isSelected = isAlbumSelected,
                    enabled = !isSongSelectionMode,
                    onClick = {
                        if (isAlbumSelectionMode) {
                            if (isAlbumSelected) selectedAlbumIds.remove(album.id)
                            else selectedAlbumIds.add(album.id)
                        } else {
                            onSelectAlbum(album)
                        }
                    },
                    onLongClick = {
                        if (!isAlbumSelectionMode) {
                            onAlbumOptions(album)
                        } else if (!isAlbumSelected) {
                            selectedAlbumIds.add(album.id)
                        }
                    }
                )
            }
        }

        AnimatedVisibility(
            visible = !isSongListCollapsed,
            enter = expandVertically(
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                expandFrom = Alignment.Top
            ) + fadeIn(animationSpec = tween(durationMillis = 220)),
            exit = shrinkVertically(
                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                shrinkTowards = Alignment.Top
            ) + fadeOut(animationSpec = tween(durationMillis = 180))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = Dimens.Space20,
                        end = Dimens.Space16,
                        top = Dimens.Space18,
                        bottom = Dimens.Space4
                    )
            ) {
                Text(
                    text = stringResource(R.string.tab_songs),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = sectionTitleColor,
                    modifier = Modifier.weight(1f)
                )

                if (!isSongSelectionMode) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        tonalElevation = Dimens.Space1,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            SpinningIconButton(
                                icon = Icons.AutoMirrored.Rounded.Sort,
                                contentDescription = stringResource(R.string.sort_action),
                                onClick = { showSongSortSheet = true },
                                tint = MaterialTheme.colorScheme.onSurface,
                                iconSize = Dimens.Space20,
                                showTooltip = false
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAlbumSortSheet) {
        ExpressiveSortBottomSheet(
            sortOptions = listOf(
                AlbumSortOption.TITLE to stringResource(R.string.sort_title),
                AlbumSortOption.YEAR to stringResource(R.string.sort_year),
                AlbumSortOption.DATE_ADDED to stringResource(R.string.sort_date_added)
            ),
            selectedSort = albumSort,
            isSortAscending = albumSortAscending,
            onToggleDirection = {
                onAlbumSortChange(albumSort, !albumSortAscending)
            },
            onSelectSort = { opt ->
                val nextAsc = if (albumSort == opt) {
                    !albumSortAscending
                } else {
                    opt != AlbumSortOption.YEAR && opt != AlbumSortOption.DATE_ADDED
                }
                onAlbumSortChange(opt, nextAsc)
                showAlbumSortSheet = false
            },
            onDismiss = { showAlbumSortSheet = false }
        )
    }

    if (showSongSortSheet) {
        ExpressiveSortBottomSheet(
            sortOptions = listOf(
                SongSortOption.ALBUM to stringResource(R.string.sort_album),
                SongSortOption.TITLE to stringResource(R.string.sort_title),
                SongSortOption.DURATION to stringResource(R.string.sort_duration),
                SongSortOption.DATE_ADDED to stringResource(R.string.sort_date_added)
            ),
            selectedSort = songSort,
            isSortAscending = songSortAscending,
            onToggleDirection = {
                onSongSortChange(songSort, !songSortAscending)
            },
            onSelectSort = { opt ->
                val nextAsc = if (songSort == opt) {
                    !songSortAscending
                } else {
                    opt != SongSortOption.DATE_ADDED
                }
                onSongSortChange(opt, nextAsc)
                showSongSortSheet = false
            },
            onDismiss = { showSongSortSheet = false }
        )
    }
}
