package adnsson.musicplayer.ui.components.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import adnsson.musicplayer.data.storage.StorageKind
import adnsson.musicplayer.ui.components.buttons.LibraryCoupledActionButtons
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.foundation.layout.offset
import adnsson.musicplayer.R
import adnsson.musicplayer.model.LibraryTab
import adnsson.musicplayer.ui.components.sheet.ExpressiveActionBottomSheet
import adnsson.musicplayer.ui.components.sheet.SheetMenuAction
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow

@Composable
fun LibraryTopTabHeader(
    selectedTab: LibraryTab,
    tabs: List<LibraryTab>,
    onSelectTab: (LibraryTab) -> Unit,
    trailingActions: @Composable RowScope.() -> Unit,
    onOpenTabSettings: () -> Unit,
    storageKinds: List<StorageKind>,
    storageFilter: StorageKind?,
    onSelectStorage: (StorageKind?) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTitle = stringResource(selectedTab.labelRes())
    val hasShownTab = remember { booleanArrayOf(false) }
    val entrance = remember(selectedTab) {
        Animatable(if (hasShownTab[0]) 0f else 1f).also { hasShownTab[0] = true }
    }
    LaunchedEffect(entrance) {
        entrance.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 380f))
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = Dimens.Space20, end = Dimens.Space16, top = Dimens.Space12, bottom = Dimens.Space16)
    ) {
        Column(
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier.graphicsLayer {
                    translationX = -(1f - entrance.value) * 56.dp.toPx()
                    alpha = entrance.value.coerceIn(0f, 1f)
                }
            ) {
                LibraryTabTitleMenu(
                    title = activeTitle,
                    selectedTab = selectedTab,
                    tabs = tabs,
                    onSelectTab = onSelectTab,
                    onOpenTabSettings = onOpenTabSettings,
                    storageKinds = storageKinds,
                    storageFilter = storageFilter,
                    onSelectStorage = onSelectStorage
                )
            }

            Spacer(modifier = Modifier.height(Dimens.Space8))

            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.Space8),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val dotWidth by animateDpAsState(
                        targetValue = if (isSelected) Dimens.Space18 else Dimens.Space6,
                        animationSpec = tween(durationMillis = 220),
                        label = "tab_dot_width"
                    )
                    val dotColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        },
                        animationSpec = tween(durationMillis = 180),
                        label = "tab_dot_color"
                    )

                    Box(
                        modifier = Modifier
                            .width(dotWidth)
                            .height(Dimens.Space6)
                            .clip(CircleShape)
                            .background(dotColor)
                            .clickable { onSelectTab(tab) }
                    )
                }
            }
        }

        // Naikkan setengah tinggi area titik tab agar tombol sejajar dengan judul.
        Row(
            horizontalArrangement = Arrangement.spacedBy(Dimens.Space8),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .offset(y = -(Dimens.Space8 + Dimens.Space6) / 2)
                .graphicsLayer {
                    translationX = (1f - entrance.value) * 56.dp.toPx()
                    alpha = entrance.value.coerceIn(0f, 1f)
                },
            content = trailingActions
        )
    }
}

@Composable
private fun LibraryTabTitleMenu(
    title: String,
    selectedTab: LibraryTab,
    tabs: List<LibraryTab>,
    onSelectTab: (LibraryTab) -> Unit,
    onOpenTabSettings: () -> Unit,
    storageKinds: List<StorageKind>,
    storageFilter: StorageKind?,
    onSelectStorage: (StorageKind?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(Dimens.Space12))
                .clickable { expanded = true }
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
        }

        if (expanded) {
            LibraryMenuSheet(
                selectedTab = selectedTab,
                tabs = tabs,
                onSelectTab = onSelectTab,
                onOpenTabSettings = onOpenTabSettings,
                storageKinds = storageKinds,
                storageFilter = storageFilter,
                onSelectStorage = onSelectStorage,
                onDismiss = { expanded = false }
            )
        }
    }
}

/** Menu tujuan Library; dipakai oleh judul tab dan tekan lama tab Library di bawah. */
@Composable
fun LibraryMenuSheet(
    selectedTab: LibraryTab?,
    tabs: List<LibraryTab>,
    onSelectTab: (LibraryTab) -> Unit,
    onOpenTabSettings: () -> Unit,
    storageKinds: List<StorageKind>,
    storageFilter: StorageKind?,
    onSelectStorage: (StorageKind?) -> Unit,
    onDismiss: () -> Unit
) {
    var pickingStorage by remember { mutableStateOf(false) }

    if (pickingStorage) {
        val options: List<StorageKind?> = listOf<StorageKind?>(null) + storageKinds
        ExpressiveActionBottomSheet(
            title = stringResource(R.string.storage_filter_title),
            actions = options.map { kind ->
                SheetMenuAction(
                    label = stringResource(kind.filterLabelRes()),
                    icon = kind.filterIcon(),
                    isSelected = kind == storageFilter,
                    onClick = { onSelectStorage(kind) }
                )
            },
            onDismiss = onDismiss
        )
    } else {
        val openSettings = {
            onDismiss()
            onOpenTabSettings()
        }
        ExpressiveActionBottomSheet(
            title = stringResource(R.string.nav_library),
            actions = tabs.map { tab ->
                SheetMenuAction(
                    label = stringResource(tab.labelRes()),
                    icon = tab.menuIcon(),
                    isSelected = tab == selectedTab,
                    onClick = { onSelectTab(tab) }
                )
            },
            titleAction = {
                if (storageKinds.size > 1) {
                    LibraryCoupledActionButtons(
                        primaryLabel = stringResource(R.string.storage_filter_title),
                        primaryIcon = storageFilter.filterIcon(),
                        onPrimaryClick = { pickingStorage = true },
                        secondaryLabel = stringResource(R.string.settings_title),
                        secondaryIcon = Icons.Rounded.Settings,
                        onSecondaryClick = openSettings,
                        iconOnly = true,
                        height = 38.dp
                    )
                } else {
                    Surface(
                        onClick = openSettings,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = stringResource(R.string.settings_title),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(Dimens.Space20)
                            )
                        }
                    }
                }
            },
            onDismiss = onDismiss
        )
    }
}

private fun StorageKind?.filterLabelRes(): Int = when (this) {
    null -> R.string.storage_filter_all
    StorageKind.INTERNAL -> R.string.internal_storage
    StorageKind.SD_CARD -> R.string.sd_card_storage
    StorageKind.USB -> R.string.usb_storage
}

private fun StorageKind?.filterIcon(): ImageVector = when (this) {
    null -> Icons.Rounded.AllInclusive
    StorageKind.INTERNAL -> Icons.Rounded.Storage
    StorageKind.SD_CARD -> Icons.Rounded.SdCard
    StorageKind.USB -> Icons.Rounded.Usb
}

internal fun LibraryTab.labelRes(): Int = when (this) {
    LibraryTab.SONGS -> R.string.tab_songs
    LibraryTab.ARTISTS -> R.string.tab_artists
    LibraryTab.ALBUMS -> R.string.tab_albums
    LibraryTab.FOLDERS -> R.string.tab_folders
    LibraryTab.PLAYLISTS -> R.string.tab_playlists
    LibraryTab.GENRES -> R.string.tab_genres
    LibraryTab.YEARS -> R.string.tab_years
    LibraryTab.SEARCH -> R.string.nav_search
}

internal fun LibraryTab.menuIcon(): ImageVector = when (this) {
    LibraryTab.SONGS -> Icons.Rounded.MusicNote
    LibraryTab.ARTISTS -> Icons.Rounded.Person
    LibraryTab.ALBUMS -> Icons.Rounded.Album
    LibraryTab.FOLDERS -> Icons.Rounded.Folder
    LibraryTab.PLAYLISTS -> Icons.AutoMirrored.Rounded.QueueMusic
    LibraryTab.GENRES -> Icons.Rounded.Category
    LibraryTab.YEARS -> Icons.Rounded.CalendarMonth
    LibraryTab.SEARCH -> Icons.Rounded.Search
}
