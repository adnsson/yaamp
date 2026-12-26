package adnsson.musicplayer.ui.overlays

import adnsson.musicplayer.ui.components.library.LocalOpenSongDetail
import adnsson.musicplayer.ui.components.library.SelectionMenuAction
import adnsson.musicplayer.ui.dialogs.ExpressiveConfirmDeleteSheet
import adnsson.musicplayer.ui.components.library.SelectionMenuPopup
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material3.IconButton
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.GridCells
import adnsson.musicplayer.ui.components.scroll.GridPillScrollbar
import adnsson.musicplayer.ui.components.home.PinnedListRow
import adnsson.musicplayer.ui.components.home.PinnedGridCard
import adnsson.musicplayer.data.prefs.rememberPersistedBoolean
import adnsson.musicplayer.R
import adnsson.musicplayer.model.HomePinnedFavoriteItem
import adnsson.musicplayer.model.HomePinnedItemType
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.buttons.TopBarActionButton
import adnsson.musicplayer.ui.components.feedback.ScallopEmptyStateBadge
import adnsson.musicplayer.ui.components.home.CollapsibleCategoryHeader
import adnsson.musicplayer.ui.components.home.FavoriteSongSingleMenuRow
import adnsson.musicplayer.ui.components.home.HorizontalMediaSquareCard
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.GroupPosition
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private fun groupPositionOfItem(index: Int, size: Int): GroupPosition = when {
    size == 1 -> GroupPosition.SINGLE
    index == 0 -> GroupPosition.TOP
    index == size - 1 -> GroupPosition.BOTTOM
    else -> GroupPosition.MIDDLE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PinnedOrFavoriteDetailOverlay(
    title: String,
    items: List<HomePinnedFavoriteItem>,
    emptyText: String,
    emptyIcon: ImageVector = if (
        title.contains("pin", ignoreCase = true) ||
        title.contains("semat", ignoreCase = true)
    ) {
        Icons.Rounded.PushPin
    } else {
        Icons.Rounded.Favorite
    },
    currentSongId: Long? = null,
    isPlaying: Boolean = false,
    onTogglePlayPause: (() -> Unit)? = null,
    onUnpinItems: ((List<HomePinnedFavoriteItem>) -> Unit)? = null,
    onUnfavoriteSongs: ((List<Song>) -> Unit)? = null,
    onSelectItem: (HomePinnedFavoriteItem) -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onClose: () -> Unit
) {
    val gridState = rememberLazyGridState()
    val openSongDetail = LocalOpenSongDetail.current
    var isGridView by rememberPersistedBoolean("pinned_favorites_grid_view", true)
    val isPinnedMode = remember(title, emptyIcon) {
        emptyIcon == Icons.Rounded.PushPin ||
            title.contains("pin", ignoreCase = true) ||
            title.contains("semat", ignoreCase = true)
    }

    val playlistItems = remember(items) {
        items.filter { it.type == HomePinnedItemType.PLAYLIST }
    }
    val artistItems = remember(items) {
        items.filter { it.type == HomePinnedItemType.ARTIST }
    }
    val albumItems = remember(items) {
        items.filter { it.type == HomePinnedItemType.ALBUM }
    }
    val songItems = remember(items) {
        items.filter { it.type == HomePinnedItemType.SONG }
    }
    val playableSongs = remember(songItems) {
        songItems.flatMap { it.songs }
    }

    val visibleTotalCount = remember(isPinnedMode, playlistItems, artistItems, albumItems, playableSongs) {
        if (isPinnedMode) {
            playlistItems.size + artistItems.size + albumItems.size
        } else {
            playableSongs.size
        }
    }

    var isPlaylistsCollapsed by remember { mutableStateOf(false) }
    var isArtistsCollapsed by remember { mutableStateOf(false) }
    var isAlbumsCollapsed by remember { mutableStateOf(false) }
    var isSongsCollapsed by remember { mutableStateOf(false) }

    val unpinLabel = stringResource(R.string.unpin_from_home_action)
    val unfavoriteLabel = stringResource(R.string.remove_from_favorites_action)
    val sections = if (isPinnedMode) {
        listOf(
            PinnedSection(
                "playlists", stringResource(R.string.tab_playlists), Icons.AutoMirrored.Rounded.QueueMusic,
                playlistItems, isPlaylistsCollapsed
            ) { isPlaylistsCollapsed = !isPlaylistsCollapsed },
            PinnedSection(
                "artists", stringResource(R.string.tab_artists), Icons.Rounded.Person,
                artistItems, isArtistsCollapsed
            ) { isArtistsCollapsed = !isArtistsCollapsed },
            PinnedSection(
                "albums", stringResource(R.string.tab_albums), Icons.Rounded.Album,
                albumItems, isAlbumsCollapsed
            ) { isAlbumsCollapsed = !isAlbumsCollapsed }
        ).filter { it.items.isNotEmpty() }
    } else {
        emptyList()
    }
    val songsTitle = stringResource(R.string.tab_songs)

    // Kunci seleksi: id item pada mode sematan, id lagu pada mode favorit.
    val selectedKeys = remember { mutableStateListOf<String>() }
    var showRemoveConfirm by remember { mutableStateOf(false) }
    val allKeys = if (isPinnedMode) {
        sections.flatMap { section -> section.items.map { it.id } }
    } else {
        playableSongs.map { it.id.toString() }.distinct()
    }
    val selectedCount = allKeys.count { it in selectedKeys }
    val isSelectionMode = selectedCount > 0
    fun toggleSelected(key: String) {
        if (!selectedKeys.remove(key)) selectedKeys.add(key)
    }
    fun removeSelected() {
        if (isPinnedMode) {
            onUnpinItems?.invoke((playlistItems + artistItems + albumItems).filter { it.id in selectedKeys })
        } else {
            onUnfavoriteSongs?.invoke(
                playableSongs.filter { it.id.toString() in selectedKeys }.distinctBy { it.id }
            )
        }
        selectedKeys.clear()
    }
    BackHandler(enabled = isSelectionMode) { selectedKeys.clear() }
    // Satu label per item grid (termasuk header) agar posisi scrollbar sejajar.
    val scrollbarLabels = if (isPinnedMode) {
        sections.flatMap { section ->
            listOf(section.title) + if (section.isCollapsed) emptyList() else section.items.map { it.title }
        }
    } else {
        listOf(songsTitle) + if (isSongsCollapsed) emptyList() else playableSongs.map { it.title }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = title,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (visibleTotalCount > 0) {
                            Spacer(modifier = Modifier.width(Dimens.Space10))
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = visibleTotalCount.toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = Dimens.Space10, vertical = 3.dp)
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    Box(modifier = Modifier.padding(start = Dimens.Space12, end = Dimens.Space8)) {
                        TopBarActionButton(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.back_desc),
                            onClick = onClose,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                actions = {
                    Box(modifier = Modifier.padding(end = Dimens.Space12)) {
                        TopBarActionButton(
                            icon = if (isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                            contentDescription = stringResource(
                                if (isGridView) R.string.cd_list_view else R.string.cd_grid_view
                            ),
                            onClick = { if (!isSelectionMode) isGridView = !isGridView },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        if (visibleTotalCount == 0) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = Dimens.Space24)
            ) {
                ScallopEmptyStateBadge(
                    message = emptyText,
                    icon = emptyIcon,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(if (isGridView) 2 else 1),
                    state = gridState,
                    contentPadding = PaddingValues(
                        top = innerPadding.calculateTopPadding() + Dimens.Space4,
                        bottom = innerPadding.calculateBottomPadding() + if (isSelectionMode) 240.dp else 120.dp
                    ),
                    modifier = Modifier.fillMaxSize()
                ) {
                    sections.forEach { section ->
                        item(key = "header_${section.key}", span = { GridItemSpan(maxLineSpan) }) {
                            CollapsibleCategoryHeader(
                                title = section.title,
                                icon = section.icon,
                                count = section.items.size,
                                isCollapsed = section.isCollapsed,
                                onToggleCollapse = { if (!isSelectionMode) section.onToggle() }
                            )
                        }
                        if (!section.isCollapsed) {
                            itemsIndexed(
                                items = section.items,
                                key = { _, item -> "${section.key}_${item.id}" }
                            ) { index, item ->
                                val isArtist = item.type == HomePinnedItemType.ARTIST
                                val onRemove: (() -> Unit)? = onUnpinItems?.let { unpin -> { unpin(listOf(item)) } }
                                val isSelected = item.id in selectedKeys
                                val onItemClick: () -> Unit = {
                                    if (isSelectionMode) toggleSelected(item.id) else onSelectItem(item)
                                }
                                if (isGridView) {
                                    PinnedGridCard(
                                        title = item.title,
                                        subtitle = item.subtitle,
                                        coverUri = item.coverUri,
                                        fallbackIcon = section.icon,
                                        isCircular = isArtist,
                                        removeLabel = unpinLabel,
                                        onRemove = onRemove,
                                        onClick = onItemClick,
                                        onSelect = { toggleSelected(item.id) },
                                        isSelectionMode = isSelectionMode,
                                        isSelected = isSelected,
                                        modifier = Modifier
                                            .animateItem(fadeInSpec = null, fadeOutSpec = null)
                                            .padding(horizontal = Dimens.Space8, vertical = Dimens.Space6)
                                    )
                                } else {
                                    PinnedListRow(
                                        title = item.title,
                                        subtitle = item.subtitle,
                                        coverUri = item.coverUri,
                                        fallbackIcon = section.icon,
                                        isCircular = isArtist,
                                        position = groupPositionOfItem(index, section.items.size),
                                        removeLabel = unpinLabel,
                                        onRemove = onRemove,
                                        onClick = onItemClick,
                                        onSelect = { toggleSelected(item.id) },
                                        isSelectionMode = isSelectionMode,
                                        isSelected = isSelected,
                                        modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)
                                    )
                                }
                            }
                        }
                    }

                    if (!isPinnedMode && playableSongs.isNotEmpty()) {
                        item(key = "section_songs_header", span = { GridItemSpan(maxLineSpan) }) {
                            CollapsibleCategoryHeader(
                                title = songsTitle,
                                icon = Icons.Rounded.MusicNote,
                                count = playableSongs.size,
                                isCollapsed = isSongsCollapsed,
                                onToggleCollapse = { if (!isSelectionMode) isSongsCollapsed = !isSongsCollapsed }
                            )
                        }

                        if (!isSongsCollapsed) {
                            itemsIndexed(
                                items = playableSongs,
                                key = { idx, song -> "pf_song_${idx}_${song.id}" }
                            ) { index, song ->
                                val onRemove: (() -> Unit)? = onUnfavoriteSongs?.let { unfav -> { unfav(listOf(song)) } }
                                val key = song.id.toString()
                                val isSelected = key in selectedKeys
                                val onSongClick: () -> Unit = {
                                    if (isSelectionMode) toggleSelected(key) else onPlaySongs(playableSongs, index)
                                }
                                val isCurrent = song.id == currentSongId
                                if (isGridView) {
                                    PinnedGridCard(
                                        title = song.title,
                                        subtitle = song.artist,
                                        coverUri = song.albumArtUri,
                                        fallbackIcon = Icons.Rounded.MusicNote,
                                        isCircular = false,
                                        removeLabel = unfavoriteLabel,
                                        removeIcon = Icons.Rounded.FavoriteBorder,
                                        onRemove = onRemove,
                                        onClick = {
                                            if (!isSelectionMode && openSongDetail != null) openSongDetail(song)
                                            else onSongClick()
                                        },
                                        onPlay = {
                                            if (isCurrent && onTogglePlayPause != null) onTogglePlayPause()
                                            else onSongClick()
                                        },
                                        showPause = isCurrent && isPlaying,
                                        onSelect = { toggleSelected(key) },
                                        isSelectionMode = isSelectionMode,
                                        isSelected = isSelected,
                                        modifier = Modifier
                                            .animateItem(fadeInSpec = null, fadeOutSpec = null)
                                            .padding(horizontal = Dimens.Space8, vertical = Dimens.Space6)
                                    )
                                } else {
                                    FavoriteSongSingleMenuRow(
                                        song = song,
                                        position = groupPositionOfItem(index, playableSongs.size),
                                        isCurrent = isCurrent,
                                        isPlaying = isPlaying,
                                        onTogglePlayPause = onTogglePlayPause,
                                        onUnfavorite = onRemove,
                                        onSelect = { toggleSelected(key) },
                                        isSelectionMode = isSelectionMode,
                                        isSelected = isSelected,
                                        onClick = onSongClick
                                    )
                                }
                            }
                        }
                    }
                }

                GridPillScrollbar(
                    gridState = gridState,
                    itemLabels = scrollbarLabels,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(top = innerPadding.calculateTopPadding())
                )
            }
        }
    }

    if (isSelectionMode) {
        val removeLabel = if (isPinnedMode) unpinLabel else unfavoriteLabel
        val removeIcon = if (isPinnedMode) Icons.Rounded.PushPin else Icons.Rounded.FavoriteBorder
        SelectionMenuPopup(
            selectedCount = selectedCount,
            totalCount = allKeys.size,
            onSelectAll = {
                selectedKeys.clear()
                selectedKeys.addAll(allKeys)
            },
            onClearSelection = { selectedKeys.clear() },
            actions = listOf(
                SelectionMenuAction(
                    icon = removeIcon,
                    label = removeLabel,
                    onClick = { if (selectedCount > 1) showRemoveConfirm = true else removeSelected() }
                )
            )
        )
    }

    if (showRemoveConfirm) {
        val removeIcon = if (isPinnedMode) Icons.Rounded.PushPin else Icons.Rounded.FavoriteBorder
        ExpressiveConfirmDeleteSheet(
            title = stringResource(
                if (isPinnedMode) R.string.unpin_confirm_title else R.string.unfavorite_confirm_title
            ),
            message = stringResource(
                if (isPinnedMode) R.string.unpin_confirm_message else R.string.unfavorite_confirm_message,
                selectedCount
            ),
            confirmLabel = stringResource(if (isPinnedMode) R.string.unpin_action else R.string.unfavorite_action),
            icon = removeIcon,
            confirmIcon = removeIcon,
            onDismiss = { showRemoveConfirm = false },
            onConfirm = {
                showRemoveConfirm = false
                removeSelected()
            }
        )
    }
}

private class PinnedSection(
    val key: String,
    val title: String,
    val icon: ImageVector,
    val items: List<HomePinnedFavoriteItem>,
    val isCollapsed: Boolean,
    val onToggle: () -> Unit
)
