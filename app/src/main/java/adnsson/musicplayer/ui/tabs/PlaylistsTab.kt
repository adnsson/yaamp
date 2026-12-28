package adnsson.musicplayer.ui.tabs

import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import adnsson.musicplayer.ui.components.sheet.NameInputSheet
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.CheckCircle
import adnsson.musicplayer.ui.components.sheet.SheetMenuAction
import adnsson.musicplayer.ui.components.sheet.ExpressiveActionBottomSheet
import androidx.compose.foundation.lazy.grid.itemsIndexed as lazyGridItemsIndexed
import adnsson.musicplayer.R
import adnsson.musicplayer.data.prefs.rememberPersistedBoolean
import adnsson.musicplayer.data.prefs.rememberPersistedEnum
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.components.buttons.LibraryCoupledActionButtons
import adnsson.musicplayer.ui.components.feedback.ScallopEmptyStateBadge
import adnsson.musicplayer.ui.components.library.ExpressivePlaylistNameDialog
import adnsson.musicplayer.ui.components.library.InlineLibrarySearchBar
import adnsson.musicplayer.ui.components.library.PlaylistGridCard
import adnsson.musicplayer.ui.components.library.PlaylistListCard
import adnsson.musicplayer.ui.components.library.PlaylistSortOption
import adnsson.musicplayer.ui.components.library.PlaylistsToolbarHeader
import adnsson.musicplayer.ui.components.library.SearchReveal
import adnsson.musicplayer.ui.components.library.SelectionMenuAction
import adnsson.musicplayer.ui.components.library.SelectionMenuPopup
import adnsson.musicplayer.ui.components.library.SelectionReveal
import adnsson.musicplayer.ui.components.library.rememberHeaderEntrance
import adnsson.musicplayer.ui.dialogs.ExpressiveConfirmDeleteSheet
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.GroupPosition
import adnsson.musicplayer.util.NaturalTitleComparator
import adnsson.musicplayer.util.formatDuration
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun playlistGroupPosition(index: Int, size: Int): GroupPosition = when {
    size <= 1 -> GroupPosition.SINGLE
    index == 0 -> GroupPosition.TOP
    index == size - 1 -> GroupPosition.BOTTOM
    else -> GroupPosition.MIDDLE
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlaylistsTabContent(
    playlists: List<PlaylistEntity>,
    allSongsMap: Map<Long, Song>,
    playlistProgressMap: Map<Long, Pair<Int, Long>> = emptyMap(),
    pinnedPlaylistIds: Set<Long> = emptySet(),
    onCreatePlaylist: (String) -> Unit = {},
    onRenamePlaylist: (PlaylistEntity, String) -> Unit = { _, _ -> },
    onPinPlaylistsToHome: (List<PlaylistEntity>) -> Unit = {},
    onImportM3u: () -> Unit = {},
    onExportPlaylists: (List<PlaylistEntity>) -> Unit,
    onDeletePlaylists: (List<PlaylistEntity>) -> Unit,
    onSelectPlaylist: (PlaylistEntity) -> Unit,
    gridState: LazyGridState,
    isFilterOpen: Boolean = false,
    onCloseFilter: () -> Unit = {},
    hasMiniPlayer: Boolean = false,
    isTabSelected: Boolean = true
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val viewPrefs = remember(context) {
        context.getSharedPreferences("library_view_prefs", Context.MODE_PRIVATE)
    }
    var isGridView by rememberSaveable("playlists_is_grid_view") {
        mutableStateOf(viewPrefs.getBoolean("playlists_is_grid_view", true))
    }
    val listState = rememberLazyListState()

    val toggleBtnScale = remember { Animatable(1f) }
    val header = rememberHeaderEntrance(isTabSelected)
    val headerOffsetDp = header.offsetDp
    val headerAlpha = header.alpha

    val selectedIds = remember { mutableStateListOf<Long>() }
    val isSelectionMode = selectedIds.isNotEmpty()
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var optionsPlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }
    var playlistToRename by remember { mutableStateOf<PlaylistEntity?>(null) }
    var playlistsToDelete by remember { mutableStateOf<List<PlaylistEntity>?>(null) }

    var localFilterQuery by rememberSaveable("playlists_local_filter") { mutableStateOf("") }
    var sortOption by rememberPersistedEnum(
        "sort_playlists", PlaylistSortOption.NAME, PlaylistSortOption.entries.toTypedArray()
    )
    var isSortAscending by rememberPersistedBoolean("sort_playlists_asc", true)
    var isFirstSortEffect by rememberSaveable("playlists_sort_init") { mutableStateOf(true) }

    LaunchedEffect(isFilterOpen) {
        if (!isFilterOpen && localFilterQuery.isNotEmpty()) {
            localFilterQuery = ""
        }
    }

    val sortedPlaylists = remember(playlists, allSongsMap, sortOption, isSortAscending) {
        val comparator: Comparator<PlaylistEntity> = when (sortOption) {
            PlaylistSortOption.NAME -> Comparator { a, b -> NaturalTitleComparator.compare(a.name, b.name) }
            PlaylistSortOption.SONG_COUNT -> compareBy { it.trackIds.size }
            PlaylistSortOption.DURATION -> compareBy { pl ->
                pl.trackIds.sumOf { allSongsMap[it]?.durationMs ?: 0L }
            }
            PlaylistSortOption.DATE_ADDED -> compareBy { it.id }
        }
        val base = playlists.sortedWith(comparator)
        if (isSortAscending) base else base.asReversed()
    }

    val filteredPlaylists = remember(sortedPlaylists, localFilterQuery) {
        val q = localFilterQuery.trim()
        if (q.isEmpty()) {
            sortedPlaylists
        } else {
            sortedPlaylists.filter { playlist ->
                playlist.name.contains(q, ignoreCase = true)
            }
        }
    }

    LaunchedEffect(sortOption, isSortAscending) {
        if (isFirstSortEffect) {
            isFirstSortEffect = false
        } else {
            gridState.scrollToItem(0)
        }
    }

    BackHandler(enabled = isFilterOpen && !isSelectionMode) {
        localFilterQuery = ""
        onCloseFilter()
    }
    BackHandler(enabled = isSelectionMode) {
        selectedIds.clear()
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listBottomPadding = navBottom + if (hasMiniPlayer) 172.dp else 96.dp

    val onToggleViewMode: () -> Unit = {
        val next = !isGridView
        isGridView = next
        viewPrefs.edit().putBoolean("playlists_is_grid_view", next).apply()
        scope.launch {
            toggleBtnScale.animateTo(0.8f, tween(90, easing = FastOutSlowInEasing))
            toggleBtnScale.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 500f))
        }
    }

    val onSelectSortOption: (PlaylistSortOption) -> Unit = { chosen ->
        if (sortOption == chosen) {
            isSortAscending = !isSortAscending
        } else {
            sortOption = chosen
            isSortAscending = chosen == PlaylistSortOption.NAME
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SearchReveal(isFilterOpen) {
            Column {
                InlineLibrarySearchBar(
                    searchQuery = localFilterQuery,
                    onSearchQueryChange = { localFilterQuery = it },
                )
                Spacer(modifier = Modifier.height(Dimens.Space12))
            }
        }
        BoxWithConstraints(modifier = Modifier.weight(1f)) {
            // Sama dengan tab Album agar posisi empty state sejajar.
            val emptyStateHeight = ((maxHeight - Dimens.Space4 - listBottomPadding) * 0.75f)
                .coerceAtLeast(280.dp)
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(if (isGridView) 2 else 1),
                contentPadding = PaddingValues(
                    start = if (isGridView) Dimens.Space16 else 0.dp,
                    end = if (isGridView) Dimens.Space16 else 0.dp,
                    top = Dimens.Space4,
                    bottom = listBottomPadding
                ),
                horizontalArrangement = Arrangement.spacedBy(if (isGridView) Dimens.Space12 else 0.dp),
                verticalArrangement = Arrangement.spacedBy(if (isGridView) Dimens.Space14 else 0.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // Search dan header digabung: item kosong di grid tetap kena jarak antar item.
                item(
                    key = "playlists_grid_header",
                    span = { GridItemSpan(maxLineSpan) }
                ) {
                    Column {
                        PlaylistsToolbarHeader(
                            isSelectionMode = isSelectionMode,
                            filteredCount = filteredPlaylists.size,
                            isGridView = isGridView,
                            toggleBtnScale = toggleBtnScale.value,
                            headerOffsetDp = headerOffsetDp.value,
                            headerAlpha = headerAlpha.value,
                            sortOption = sortOption,
                            isSortAscending = isSortAscending,
                            horizontalPadding = if (isGridView) 0.dp else Dimens.Space16,
                            onOpenCreateDialog = { showCreatePlaylistDialog = true },
                            onImportM3u = onImportM3u,
                            onToggleViewMode = onToggleViewMode,
                            onSelectSort = onSelectSortOption
                        )
                        // Tanpa daftar, jarak ini hanya menggeser empty state ke bawah.
                        if (!isGridView && filteredPlaylists.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(Dimens.Space12))
                        }
                    }
                }

                if (filteredPlaylists.isEmpty()) {
                    item(
                        key = "playlists_grid_empty",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        val trimmedQuery = localFilterQuery.trim()
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                // Grid menambah jarak 14dp di bawah header; samakan dengan tab Songs/Artists.
                                // Saat search terbuka, kompensasi jarak tambahan di bawah kolom search.
                                .offset(y = (if (isGridView) (-8).dp else 6.dp) - (if (isFilterOpen) 8.dp else 0.dp))
                                .height(emptyStateHeight)
                        ) {
                            ScallopEmptyStateBadge(
                                message = if (trimmedQuery.isNotEmpty()) {
                                    stringResource(R.string.home_search_no_results, trimmedQuery)
                                } else {
                                    stringResource(R.string.no_playlists_yet)
                                },
                                icon = if (trimmedQuery.isNotEmpty()) {
                                    Icons.Rounded.Search
                                } else {
                                    Icons.AutoMirrored.Rounded.QueueMusic
                                }
                            )
                        }
                    }
                }

                lazyGridItemsIndexed(
                    items = filteredPlaylists,
                    key = { _, playlist -> "pl_${playlist.id}" }
                ) { idx, playlist ->
                    val isSelected = selectedIds.contains(playlist.id)
                    val isPinned = pinnedPlaylistIds.contains(playlist.id)
                    val firstSongCover = playlist.coverUri?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                        ?: playlist.trackIds.firstOrNull()?.let { allSongsMap[it]?.albumArtUri }

                    val totalSongs = playlist.trackIds.size
                    val totalDurationMs = remember(playlist.trackIds, allSongsMap) {
                        playlist.trackIds.sumOf { allSongsMap[it]?.durationMs ?: 0L }
                    }
                    val detailText = "$totalSongs • ${formatDuration(totalDurationMs)}"

                    Box(modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)) {
                        if (isGridView) {
                            PlaylistGridCard(
                                playlist = playlist,
                                coverUri = firstSongCover,
                                totalSongs = totalSongs,
                                detailText = detailText,
                                isSelected = isSelected,
                                isPinned = isPinned,
                                isSelectionMode = isSelectionMode,
                                onClick = {
                                    if (isSelectionMode) {
                                        if (isSelected) selectedIds.remove(playlist.id)
                                        else selectedIds.add(playlist.id)
                                    } else {
                                        onSelectPlaylist(playlist)
                                    }
                                },
                                onLongClick = {
                                    if (!isSelectionMode) optionsPlaylist = playlist
                                    else if (!isSelected) selectedIds.add(playlist.id)
                                }
                            )
                        } else {
                            PlaylistListCard(
                                playlist = playlist,
                                coverUri = firstSongCover,
                                detailText = detailText,
                                position = playlistGroupPosition(idx, filteredPlaylists.size),
                                isSelected = isSelected,
                                isPinned = isPinned,
                                isSelectionMode = isSelectionMode,
                                onClick = {
                                    if (isSelectionMode) {
                                        if (isSelected) selectedIds.remove(playlist.id)
                                        else selectedIds.add(playlist.id)
                                    } else {
                                        onSelectPlaylist(playlist)
                                    }
                                },
                                onLongClick = {
                                    if (!isSelectionMode) optionsPlaylist = playlist
                                    else if (!isSelected) selectedIds.add(playlist.id)
                                }
                            )
                        }
                    }
                }
            }

            SelectionReveal(
                visible = isSelectionMode,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = Dimens.Space16)
                    .padding(bottom = if (hasMiniPlayer) 184.dp else 110.dp)
            ) {
                val selectedPlaylists = filteredPlaylists.filter { selectedIds.contains(it.id) }
                val selectionActions = listOf(
                    SelectionMenuAction(
                        icon = Icons.Rounded.IosShare,
                        label = stringResource(R.string.export_action),
                        onClick = {
                            onExportPlaylists(selectedPlaylists)
                            selectedIds.clear()
                        }
                    ),
                    SelectionMenuAction(
                        icon = Icons.Rounded.DeleteOutline,
                        label = stringResource(R.string.btn_delete),
                        isDestructive = true,
                        onClick = {
                            playlistsToDelete = selectedPlaylists
                        }
                    )
                )

                SelectionMenuPopup(
                    selectedCount = selectedPlaylists.size,
                    totalCount = filteredPlaylists.size,
                    onSelectAll = {
                        selectedIds.clear()
                        selectedIds.addAll(filteredPlaylists.map { it.id })
                    },
                    onDeselectAll = { selectedIds.clear() },
                    onClearSelection = { selectedIds.clear() },
                    actions = selectionActions
                )
            }
        }
    }

    if (showCreatePlaylistDialog) {
        ExpressivePlaylistNameDialog(
            title = stringResource(R.string.create_playlist_dialog_title),
            confirmLabel = stringResource(R.string.btn_create),
            icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
            initialName = "",
            onDismiss = { showCreatePlaylistDialog = false },
            onConfirm = { trimmed ->
                if (trimmed.isEmpty()) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.playlist_name_empty),
                        Toast.LENGTH_SHORT
                    ).show()
                } else if (playlists.any { it.name.equals(trimmed, ignoreCase = true) }) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.playlist_name_exists, trimmed),
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    onCreatePlaylist(trimmed)
                    Toast.makeText(
                        context,
                        context.getString(R.string.toast_playlist_created, trimmed),
                        Toast.LENGTH_SHORT
                    ).show()
                    showCreatePlaylistDialog = false
                }
            }
        )
    }

    optionsPlaylist?.let { playlist ->
        val pinLabel = stringResource(
            if (playlist.id in pinnedPlaylistIds) R.string.unpin_from_home_action
            else R.string.pin_to_home_action
        )
        ExpressiveActionBottomSheet(
            title = playlist.name,
            actions = listOf(
                SheetMenuAction(stringResource(R.string.select_action), Icons.Rounded.CheckCircle) {
                    selectedIds.add(playlist.id)
                },
                SheetMenuAction(stringResource(R.string.rename_action), Icons.Rounded.Edit) {
                    playlistToRename = playlist
                },
                SheetMenuAction(pinLabel, Icons.Rounded.PushPin) {
                    onPinPlaylistsToHome(listOf(playlist))
                },
                SheetMenuAction(stringResource(R.string.export_action), Icons.Rounded.IosShare) {
                    onExportPlaylists(listOf(playlist))
                },
                SheetMenuAction(
                    label = stringResource(R.string.delete_playlist_action),
                    icon = Icons.Rounded.DeleteOutline,
                    isDestructive = true
                ) {
                    playlistsToDelete = listOf(playlist)
                }
            ),
            onDismiss = { optionsPlaylist = null }
        )
    }

    playlistToRename?.let { playlist ->
        val existingNames = remember(playlists, playlist.id) {
            playlists
                .filter { it.id != playlist.id }
                .map { it.name.lowercase(Locale.ROOT) }
                .toSet()
        }
        RenamePlaylistDialog(
            playlist = playlist,
            existingNames = existingNames,
            onDismiss = { playlistToRename = null },
            onConfirm = { trimmed ->
                onRenamePlaylist(playlist, trimmed)
                Toast.makeText(
                    context,
                    context.getString(R.string.toast_playlist_renamed, trimmed),
                    Toast.LENGTH_SHORT
                ).show()
                playlistToRename = null
            }
        )
    }

    playlistsToDelete?.let { chosenPlaylists ->
        ExpressiveConfirmDeleteSheet(
            title = stringResource(R.string.delete_playlist_dialog_title),
            message = stringResource(R.string.delete_playlist_dialog_message, chosenPlaylists.size),
            onDismiss = { playlistsToDelete = null },
            onConfirm = {
                onDeletePlaylists(chosenPlaylists)
                playlistsToDelete = null
                selectedIds.clear()
            }
        )
    }
}

@Composable
private fun RenamePlaylistDialog(
    playlist: PlaylistEntity,
    existingNames: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember(playlist.id) { mutableStateOf(playlist.name) }

    val trimmed = name.trim()
    val isDuplicate = trimmed.isNotEmpty() &&
        !trimmed.equals(playlist.name, ignoreCase = true) &&
        trimmed.lowercase(Locale.ROOT) in existingNames
    val errorText = if (isDuplicate) {
        stringResource(R.string.playlist_name_exists, trimmed)
    } else {
        null
    }
    val canSave = trimmed.isNotEmpty() && trimmed != playlist.name && errorText == null

    NameInputSheet(
        title = stringResource(R.string.rename_playlist_dialog_title),
        icon = Icons.Rounded.DriveFileRenameOutline,
        label = stringResource(R.string.playlist_name_label),
        value = name,
        onValueChange = { name = it },
        onDismiss = onDismiss,
        onConfirm = { if (canSave) onConfirm(trimmed) },
        subtitle = playlist.name,
        errorText = errorText,
        canSave = canSave,
        showClear = true
    )
}
