package adnsson.musicplayer.ui.components.settings

import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import kotlinx.coroutines.ensureActive
import adnsson.musicplayer.R
import adnsson.musicplayer.data.storage.StorageKind
import adnsson.musicplayer.data.storage.isInStorage
import adnsson.musicplayer.data.storage.mountedStorageRoots
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.text.font.FontWeight
import adnsson.musicplayer.ui.components.animation.appSlideContentTransform
import adnsson.musicplayer.util.GroupPosition
import adnsson.musicplayer.util.groupCardShape
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import adnsson.musicplayer.data.storage.StorageRoot
import adnsson.musicplayer.model.FolderSortOption
import adnsson.musicplayer.ui.components.library.FoldersPathBar
import androidx.compose.animation.core.Animatable
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Penjelajah folder untuk memilih folder yang dikecualikan. Perubahan diterapkan saat "OK". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FolderExcludePicker(
    excluded: Set<String>,
    songFolders: Map<String, Int>,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val volumes = remember { mountedStorageRoots(context) }
    // Satu penyimpanan: langsung ke isinya. Lebih dari satu: mulai dari daftar penyimpanan (null).
    val start = volumes.singleOrNull()?.path
    var current by remember { mutableStateOf(start) }
    var selected by remember { mutableStateOf(excluded) }

    val scope = rememberCoroutineScope()
    // Isi folder dimuat sebelum pindah, supaya halaman yang bergeser masuk tidak kosong dulu.
    val cache = remember { mutableStateMapOf<String, List<String>>() }
    var navigation by remember { mutableStateOf<Job?>(null) }

    fun listChildren(path: String): List<String> {
        val onDisk = File(path).listFiles()
            ?.filter { it.isDirectory && !it.name.startsWith(".") && it.name != "Android" }
            ?.map { it.absolutePath }
            .orEmpty()
        // Gabungkan dengan folder berisi lagu, untuk berjaga bila disk tidak bisa dibaca.
        val fromLibrary = songFolders.keys
            .filter { it.startsWith("$path/") }
            .map { "$path/" + it.removePrefix("$path/").substringBefore('/') }
        return (onDisk + fromLibrary).distinct().sortedBy { it.lowercase() }
    }

    fun open(path: String?) {
        navigation?.cancel()
        navigation = scope.launch {
            if (path != null) cache[path] = withContext(Dispatchers.IO) { listChildren(path) }
            current = path
        }
    }

    LaunchedEffect(Unit) { start?.let { open(it) } }

    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    // Indeks seluruh folder, dibuat sekali saat pencarian pertama kali dibuka.
    var allFolders by remember { mutableStateOf<List<String>?>(null) }

    LaunchedEffect(searchOpen) {
        if (!searchOpen || allFolders != null) return@LaunchedEffect
        allFolders = withContext(Dispatchers.IO) {
            val found = mutableSetOf<String>()
            volumes.forEach { volume ->
                File(volume.path).walkTopDown()
                    .onEnter { it.path == volume.path || (!it.name.startsWith(".") && it.name != "Android") }
                    .forEach {
                        ensureActive()
                        if (it.path != volume.path && it.isDirectory) found.add(it.absolutePath)
                    }
                // Folder berisi lagu beserta induknya, bila disk tidak bisa dibaca.
                songFolders.keys.filter { it.startsWith("${volume.path}/") }.forEach { folder ->
                    var path: String? = folder
                    while (path != null && path != volume.path) {
                        found.add(path)
                        path = File(path).parent
                    }
                }
            }
            found.sortedBy { File(it).name.lowercase() }
        }
    }

    fun closeSearch() {
        searchOpen = false
        query = ""
    }

    val term = query.trim()
    val results = remember(allFolders, term) {
        if (term.isEmpty()) emptyList()
        else allFolders.orEmpty().filter { File(it).name.contains(term, ignoreCase = true) }
    }

    fun goUp() {
        val path = current ?: return
        open(if (volumes.any { it.path == path }) null else File(path).parent)
    }

    fun songCountIn(path: String): Int =
        songFolders.entries.sumOf { if (it.key.isInStorage(path)) it.value else 0 }

    val folderCard: @Composable (String, String, GroupPosition, () -> Unit) -> Unit =
        { path, subtitle, position, onOpen ->
            val inherited = selected.any { it != path && path.isInStorage(it) }
            PickerCard(
                title = File(path).name,
                subtitle = subtitle,
                icon = Icons.Rounded.Folder,
                position = position,
                onOpen = onOpen
            ) {
                Checkbox(
                    checked = inherited || path in selected,
                    enabled = !inherited,
                    onCheckedChange = { checked ->
                        selected = if (checked) selected + path else selected - path
                    }
                )
            }
        }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
            )
        }
    ) {
        // Back naik satu folder dulu; di awal, sheet ditutup. Handler harus didaftarkan
        // ke dispatcher jendela sheet, bukan dispatcher Activity.
        val sheetBackOwner = LocalView.current.findViewTreeOnBackPressedDispatcherOwner()
        if (sheetBackOwner != null) {
            CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides sheetBackOwner) {
                BackHandler {
                    when {
                        searchOpen -> closeSearch()
                        current != start -> goUp()
                        else -> onDismiss()
                    }
                }
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = Dimens.Space16)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = Dimens.Space16)
            ) {
                Text(
                    stringResource(R.string.scan_exclude_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalIconButton(onClick = { if (searchOpen) closeSearch() else searchOpen = true }) {
                    Icon(
                        if (searchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = stringResource(
                            if (searchOpen) R.string.scan_exclude_search_close else R.string.scan_exclude_search_hint
                        )
                    )
                }
            }
            Spacer(Modifier.height(Dimens.Space12))
            // Sama dengan path bar di tab Folder, dan selalu tampil supaya daftar tidak bergeser naik turun.
            val rootPath = start ?: "/storage"
            val headerOffset = remember { Animatable(0f) }
            val headerAlpha = remember { Animatable(1f) }
            if (searchOpen) {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.scan_exclude_search_hint)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Dimens.Space16)
                        .focusRequester(focus)
                )
            } else {
                FoldersPathBar(
                    rootPath = rootPath,
                    currentPath = current ?: rootPath,
                    storageLabels = volumes.associate { it.path to volumeLabel(it) },
                    isSelectionMode = false,
                    songCount = 0,
                    sortOption = FolderSortOption.NAME,
                    isSortAscending = true,
                    onChangeSort = {},
                    onNavigateBack = { open(if (it == "/storage") null else it) },
                    headerOffsetDp = headerOffset,
                    headerAlpha = headerAlpha,
                    showTrailing = false
                )
            }
            Spacer(Modifier.height(Dimens.Space12))

            if (term.isNotEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = Dimens.Space16)
                ) {
                    when {
                        allFolders == null -> CircularProgressIndicator()
                        results.isEmpty() -> Text(
                            stringResource(R.string.scan_exclude_no_match),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        else -> LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(results, key = { _, it -> it }) { index, path ->
                                folderCard(path, path.removePrefix("/storage/emulated/0/"), positionOf(index, results.size)) {
                                    closeSearch()
                                    open(path)
                                }
                            }
                        }
                    }
                }
            } else {
                AnimatedContent(
                    targetState = current,
                    transitionSpec = {
                        val forward = (targetState?.length ?: 0) > (initialState?.length ?: 0)
                        appSlideContentTransform(forward = forward, clipSize = true)
                    },
                    label = "ExcludeFolderNavigation",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = Dimens.Space16)
                        .clipToBounds()
                ) { page ->
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (page == null) {
                            itemsIndexed(volumes, key = { _, it -> it.path }) { index, volume ->
                                PickerCard(
                                    title = volumeLabel(volume),
                                    subtitle = volume.path,
                                    icon = when (volume.kind) {
                                        StorageKind.INTERNAL -> Icons.Rounded.Storage
                                        StorageKind.SD_CARD -> Icons.Rounded.SdCard
                                        StorageKind.USB -> Icons.Rounded.Usb
                                    },
                                    position = positionOf(index, volumes.size),
                                    onOpen = { open(volume.path) }
                                )
                            }
                        } else {
                            val children = cache[page].orEmpty()
                            itemsIndexed(children, key = { _, it -> it }) { index, path ->
                                folderCard(
                                    path,
                                    stringResource(R.string.songs_count_format, songCountIn(path)),
                                    positionOf(index, children.size)
                                ) { open(path) }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(Dimens.Space12))
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.Space12),
                modifier = Modifier.padding(horizontal = Dimens.Space16)
            ) {
                FilledTonalButton(
                    onClick = onDismiss,
                    shape = CircleShape,
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.btn_cancel)) }
                Button(
                    onClick = { onConfirm(selected) },
                    shape = CircleShape,
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.btn_save)) }
            }
        }
    }
}

@Composable
private fun volumeLabel(volume: StorageRoot): String {
    val fallback = stringResource(
        when (volume.kind) {
            StorageKind.INTERNAL -> R.string.internal_storage
            StorageKind.SD_CARD -> R.string.sd_card_storage
            StorageKind.USB -> R.string.usb_storage
        }
    )
    return if (volume.kind == StorageKind.INTERNAL) fallback else volume.description.ifEmpty { fallback }
}

private fun positionOf(index: Int, size: Int): GroupPosition = when {
    size == 1 -> GroupPosition.SINGLE
    index == 0 -> GroupPosition.TOP
    index == size - 1 -> GroupPosition.BOTTOM
    else -> GroupPosition.MIDDLE
}

/** Card folder, gayanya sama dengan daftar folder di dialog tambah lagu ke playlist. */
@Composable
private fun PickerCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    position: GroupPosition,
    onOpen: () -> Unit,
    trailing: @Composable () -> Unit = {}
) {
    Surface(
        onClick = onOpen,
        shape = groupCardShape(position),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = Dimens.Space14, vertical = 7.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(Dimens.Space12))
                    .background(MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(Dimens.Space14))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            trailing()
        }
    }
}
