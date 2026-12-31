package adnsson.musicplayer.ui.screens.settings

import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.mutableFloatStateOf
import adnsson.musicplayer.ui.components.settings.SettingsSpotlight
import adnsson.musicplayer.ui.components.settings.LibraryTabsChipCard
import adnsson.musicplayer.model.LibraryTab
import androidx.compose.material.icons.rounded.Security
import adnsson.musicplayer.ui.components.settings.PermissionSettingsCards
import androidx.compose.runtime.collectAsState
import adnsson.musicplayer.player.audio.UsbAudioEngineState
import adnsson.musicplayer.data.backup.BackupCategory
import adnsson.musicplayer.R
import adnsson.musicplayer.model.LyricAlignment
import adnsson.musicplayer.model.LyricSettings
import adnsson.musicplayer.player.audio.BitPerfectStatus
import adnsson.musicplayer.player.audio.EqualizerUiState
import adnsson.musicplayer.ui.components.buttons.TopBarActionButton
import adnsson.musicplayer.ui.components.settings.BackupRestoreCard
import adnsson.musicplayer.ui.components.settings.CollapsibleCategoryCard
import adnsson.musicplayer.ui.components.settings.LauncherIconCard
import adnsson.musicplayer.ui.components.settings.SettingsSegmentedOptionCard
import adnsson.musicplayer.ui.components.settings.SettingsSwitchCard
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.GroupPosition
import adnsson.musicplayer.util.groupCardShape
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

enum class SettingsCategory {
    APPEARANCE,
    PLAYBACK,
    GESTURE,
    STORAGE,
    EQUALIZER,
    LYRICS,
    LIBRARY_TABS,
    BACKUP_RESTORE
}

enum class HomeSectionType {
    GREETING,
    SHORTCUTS,
    PINNED_FAVORITES,
    SUGGESTIONS,
    TOP_ARTISTS,
    TOP_ALBUMS,
    MIXES
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    initialCategory: SettingsCategory? = null,
    blurEffectsEnabled: Boolean = true,
    onToggleBlurEffects: (Boolean) -> Unit = {},
    coverArtThemeEnabled: Boolean = false,
    onToggleCoverArtTheme: (Boolean) -> Unit = {},
    hiddenLibraryTabs: Set<LibraryTab> = emptySet(),
    onUpdateHiddenLibraryTabs: (Set<LibraryTab>) -> Unit = {},
    miniPlayerRootOnly: Boolean = false,
    onSelectMiniPlayerRootOnly: (Boolean) -> Unit = {},
    miniPlayerSwipeEnabled: Boolean = true,
    onToggleMiniPlayerSwipe: (Boolean) -> Unit = {},
    nowPlayingCoverSwipeTrack: Boolean = false,
    onToggleNowPlayingCoverSwipeTrack: (Boolean) -> Unit = {},
    usbBitPerfectEnabled: Boolean,
    onToggleUsbBitPerfect: (Boolean) -> Unit,
    hasAllFilesAccess: Boolean = true,
    onOpenStorageAccess: () -> Unit = {},
    bitPerfectStatus: BitPerfectStatus,
    onChangeDacVolume: (Int) -> Unit = {},
    eqState: EqualizerUiState,
    onToggleEqEnabled: (Boolean) -> Unit,
    onOpenFullEqualizer: () -> Unit,
    lyricSettings: LyricSettings,
    visibleHomeSections: Set<HomeSectionType> = HomeSectionType.entries.toSet(),
    onToggleHomeSection: (HomeSectionType) -> Unit = {},
    onUpdateLyricSettings: (LyricSettings) -> Unit,
    isBackupRestoreBusy: Boolean = false,
    backupRestoreStatus: String? = null,
    onExportBackup: (Uri, Set<BackupCategory>) -> Unit = { _, _ -> },
    onRestoreBackup: (Uri) -> Unit = {},
    onBack: () -> Unit,
    libraryContent: @Composable () -> Unit = {}
) {
    val scrollState = rememberScrollState()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(
        rememberTopAppBarState()
    )

    var appearanceExpanded by remember {
        mutableStateOf(
            initialCategory == SettingsCategory.LYRICS
        )
    }
    var playbackExpanded by remember { mutableStateOf(false) }
    var gestureExpanded by remember { mutableStateOf(false) }
    var libraryExpanded by remember { mutableStateOf(initialCategory == SettingsCategory.LIBRARY_TABS) }
    var storageExpanded by remember { mutableStateOf(false) }
    var backupRestoreExpanded by remember { mutableStateOf(false) }
    var showAbout by rememberSaveable { mutableStateOf(false) }
    var spotlight by remember(initialCategory) { mutableStateOf(initialCategory) }
    var viewportTopPx by remember { mutableFloatStateOf(0f) }
    val collapseTopBar: suspend (AnimationSpec<Float>) -> Unit = { motion ->
        animate(
            initialValue = scrollBehavior.state.heightOffset,
            targetValue = scrollBehavior.state.heightOffsetLimit,
            animationSpec = motion
        ) { value, _ -> scrollBehavior.state.heightOffset = value }
    }

    LaunchedEffect(initialCategory) {
        when (initialCategory) {
            SettingsCategory.APPEARANCE, SettingsCategory.LYRICS -> {
                appearanceExpanded = true
            }
            SettingsCategory.LIBRARY_TABS -> {
                libraryExpanded = true
            }
            SettingsCategory.PLAYBACK, SettingsCategory.EQUALIZER -> {
                playbackExpanded = true
            }
            SettingsCategory.GESTURE -> {
                gestureExpanded = true
            }
            SettingsCategory.STORAGE -> {
                storageExpanded = true
            }
            SettingsCategory.BACKUP_RESTORE -> {
                backupRestoreExpanded = true
            }
            null -> Unit
        }
    }

    Box(Modifier.fillMaxSize()) {
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_title),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    Box(modifier = Modifier.padding(start = Dimens.Space12, end = Dimens.Space8)) {
                        TopBarActionButton(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.back_desc),
                            onClick = onBack,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                scrollBehavior = scrollBehavior
            )
        }
    ) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(Dimens.Space4),
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .onGloballyPositioned { viewportTopPx = it.positionInRoot().y }
                .verticalScroll(scrollState)
                .padding(horizontal = Dimens.Space16, vertical = Dimens.Space8)
        ) {
            CollapsibleCategoryCard(
                title = stringResource(R.string.settings_category_appearance),
                summary = stringResource(R.string.settings_category_appearance_summary),
                icon = Icons.Rounded.Palette,
                position = GroupPosition.TOP,
                expanded = appearanceExpanded,
                onToggleExpand = { appearanceExpanded = !appearanceExpanded }
            ) {
                LauncherIconCard(position = GroupPosition.MIDDLE)

                Spacer(modifier = Modifier.height(Dimens.Space2))

                SettingsSwitchCard(
                    title = stringResource(R.string.setting_blur_title),
                    subtitle = stringResource(R.string.setting_blur_desc),
                    checked = blurEffectsEnabled,
                    onCheckedChange = onToggleBlurEffects,
                    position = GroupPosition.MIDDLE
                )

                Spacer(modifier = Modifier.height(Dimens.Space2))

                SettingsSwitchCard(
                    title = stringResource(R.string.setting_cover_theme_title),
                    subtitle = stringResource(R.string.setting_cover_theme_desc),
                    checked = coverArtThemeEnabled,
                    onCheckedChange = onToggleCoverArtTheme,
                    position = GroupPosition.MIDDLE
                )

                Spacer(modifier = Modifier.height(Dimens.Space2))

                SettingsSegmentedOptionCard(
                    title = stringResource(R.string.setting_miniplayer_visibility_title),
                    subtitle = stringResource(R.string.setting_miniplayer_visibility_desc),
                    options = listOf(
                        Triple(true, stringResource(R.string.setting_miniplayer_visibility_root), Icons.Rounded.Home),
                        Triple(false, stringResource(R.string.setting_miniplayer_visibility_all), Icons.Rounded.Layers)
                    ),
                    selectedValue = miniPlayerRootOnly,
                    onSelectValue = onSelectMiniPlayerRootOnly,
                    position = GroupPosition.MIDDLE
                )

                Spacer(modifier = Modifier.height(Dimens.Space2))

                SettingsSpotlight(
                    active = spotlight == SettingsCategory.LYRICS,
                    scrollState = scrollState,
                    viewportTopPx = { viewportTopPx },
                    collapseTopBar = collapseTopBar,
                    onDone = { spotlight = null }
                ) {
                    Surface(
                        shape = groupCardShape(GroupPosition.MIDDLE),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(Dimens.Space16)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = stringResource(R.string.setting_lyric_size_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${lyricSettings.fontSizeSp.roundToInt()} sp",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Spacer(modifier = Modifier.height(Dimens.Space6))
                            Slider(
                                value = lyricSettings.fontSizeSp,
                                onValueChange = { onUpdateLyricSettings(lyricSettings.copy(fontSizeSp = it)) },
                                valueRange = 14f..32f
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(Dimens.Space2))

                    SettingsSegmentedOptionCard(
                        title = stringResource(R.string.setting_lyric_align_title),
                        subtitle = stringResource(R.string.setting_lyric_align_desc),
                        options = listOf(
                            Triple(LyricAlignment.LEFT, stringResource(R.string.setting_lyric_align_left), Icons.AutoMirrored.Rounded.FormatAlignLeft),
                            Triple(LyricAlignment.CENTER, stringResource(R.string.setting_lyric_align_center), Icons.Rounded.FormatAlignCenter),
                            Triple(LyricAlignment.RIGHT, stringResource(R.string.setting_lyric_align_right), Icons.AutoMirrored.Rounded.FormatAlignRight)
                        ),
                        selectedValue = lyricSettings.alignment,
                        onSelectValue = { onUpdateLyricSettings(lyricSettings.copy(alignment = it)) },
                        position = GroupPosition.MIDDLE
                    )

                    Spacer(modifier = Modifier.height(Dimens.Space2))

                    SettingsSwitchCard(
                        title = stringResource(R.string.setting_lyric_keep_screen_title),
                        subtitle = stringResource(R.string.setting_lyric_keep_screen_desc),
                        checked = lyricSettings.keepScreenOn,
                        onCheckedChange = { onUpdateLyricSettings(lyricSettings.copy(keepScreenOn = it)) },
                        position = GroupPosition.MIDDLE
                    )

                    Spacer(modifier = Modifier.height(Dimens.Space2))

                    SettingsSwitchCard(
                        title = stringResource(R.string.setting_lyric_controls_title),
                        subtitle = stringResource(R.string.setting_lyric_controls_desc),
                        checked = lyricSettings.showPlaybackControls,
                        onCheckedChange = { onUpdateLyricSettings(lyricSettings.copy(showPlaybackControls = it)) },
                        position = GroupPosition.MIDDLE
                    )
                }
            }

            CollapsibleCategoryCard(
                title = stringResource(R.string.settings_category_playback),
                summary = stringResource(R.string.settings_category_playback_summary),
                icon = Icons.Rounded.PlayCircleOutline,
                position = GroupPosition.MIDDLE,
                expanded = playbackExpanded,
                onToggleExpand = { playbackExpanded = !playbackExpanded }
            ) {
                val usbBitPerfectSubtitle = when {
                    bitPerfectStatus.isBitPerfectActive ->
                        stringResource(
                            R.string.usb_bp_active_format,
                            bitPerfectStatus.usbDeviceName ?: "",
                            bitPerfectStatus.negotiatedSampleRateHz / 1000.0
                        )
                    usbBitPerfectEnabled && bitPerfectStatus.isUsbConnected ->
                        "${bitPerfectStatus.usbDeviceName} • ${localizedBitPerfectReason(bitPerfectStatus.statusReason)}"
                    usbBitPerfectEnabled ->
                        stringResource(R.string.usb_bp_waiting)
                    else ->
                        stringResource(R.string.usb_bp_desc)
                }
                SettingsSwitchCard(
                    title = stringResource(R.string.setting_usb_title),
                    subtitle = usbBitPerfectSubtitle,
                    subtitleColor = if (bitPerfectStatus.isBitPerfectActive) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    checked = usbBitPerfectEnabled,
                    onCheckedChange = onToggleUsbBitPerfect,
                    position = GroupPosition.MIDDLE
                )

                if (usbBitPerfectEnabled) {
                    Spacer(modifier = Modifier.height(Dimens.Space2))

                    DacVolumeCard(onChangeDacVolume)
                }

                Spacer(modifier = Modifier.height(Dimens.Space2))

                SettingsSwitchCard(
                    title = stringResource(R.string.setting_eq_enable_title),
                    subtitle = if (eqState.isLocked) stringResource(R.string.eq_unavailable_bit_perfect)
                    else stringResource(
                        R.string.setting_eq_preset_format,
                        eqState.activePresetName,
                        (if (eqState.preampDb >= 0) "+" else "") + eqState.preampDb.roundToInt()
                    ),
                    checked = eqState.isEnabled,
                    onCheckedChange = onToggleEqEnabled,
                    position = GroupPosition.MIDDLE
                )

                Spacer(modifier = Modifier.height(Dimens.Space2))

                Surface(
                    shape = groupCardShape(GroupPosition.MIDDLE),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(groupCardShape(GroupPosition.MIDDLE))
                        .clickable { onOpenFullEqualizer() }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(Dimens.Space16)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.setting_eq_open_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(Dimens.Space4))
                            Text(
                                text = stringResource(R.string.setting_eq_open_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            CollapsibleCategoryCard(
                title = stringResource(R.string.settings_category_gesture),
                summary = stringResource(R.string.settings_category_gesture_summary),
                icon = Icons.Rounded.Swipe,
                position = GroupPosition.MIDDLE,
                expanded = gestureExpanded,
                onToggleExpand = { gestureExpanded = !gestureExpanded }
            ) {
                SettingsSwitchCard(
                    title = stringResource(R.string.setting_miniplayer_swipe_title),
                    subtitle = stringResource(R.string.setting_miniplayer_swipe_desc),
                    checked = miniPlayerSwipeEnabled,
                    onCheckedChange = onToggleMiniPlayerSwipe,
                    position = GroupPosition.MIDDLE
                )

                Spacer(modifier = Modifier.height(Dimens.Space2))

                SettingsSegmentedOptionCard(
                    title = stringResource(R.string.setting_cover_swipe_title),
                    subtitle = stringResource(R.string.setting_cover_swipe_desc),
                    options = listOf(
                        Triple(false, stringResource(R.string.setting_cover_swipe_lyrics_eq), Icons.Rounded.Lyrics),
                        Triple(true, stringResource(R.string.setting_cover_swipe_track), Icons.Rounded.SkipNext)
                    ),
                    selectedValue = nowPlayingCoverSwipeTrack,
                    onSelectValue = onToggleNowPlayingCoverSwipeTrack,
                    position = GroupPosition.MIDDLE
                )
            }

            CollapsibleCategoryCard(
                title = stringResource(R.string.settings_category_library),
                summary = stringResource(R.string.settings_category_library_summary),
                icon = Icons.Rounded.LibraryMusic,
                position = GroupPosition.MIDDLE,
                expanded = libraryExpanded,
                onToggleExpand = { libraryExpanded = !libraryExpanded }
            ) {
                SettingsSpotlight(
                    active = spotlight == SettingsCategory.LIBRARY_TABS,
                    scrollState = scrollState,
                    viewportTopPx = { viewportTopPx },
                    collapseTopBar = collapseTopBar,
                    onDone = { spotlight = null }
                ) {
                    LibraryTabsChipCard(hiddenLibraryTabs, onUpdateHiddenLibraryTabs)
                }

                Spacer(modifier = Modifier.height(Dimens.Space2))

                libraryContent()
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                CollapsibleCategoryCard(
                    title = stringResource(R.string.settings_category_storage),
                    summary = stringResource(R.string.settings_category_storage_summary),
                    icon = Icons.Rounded.Security,
                    position = GroupPosition.MIDDLE,
                    expanded = storageExpanded,
                    onToggleExpand = { storageExpanded = !storageExpanded }
                ) {
                    PermissionSettingsCards(
                        hasAllFilesAccess = hasAllFilesAccess,
                        onOpenStorageAccess = onOpenStorageAccess
                    )
                }
            }

            CollapsibleCategoryCard(
                title = stringResource(R.string.settings_category_backup),
                summary = stringResource(R.string.settings_category_backup_summary),
                icon = Icons.Rounded.SettingsBackupRestore,
                position = GroupPosition.MIDDLE,
                expanded = backupRestoreExpanded,
                onToggleExpand = { backupRestoreExpanded = !backupRestoreExpanded }
            ) {
                BackupRestoreCard(
                    isBusy = isBackupRestoreBusy,
                    statusText = backupRestoreStatus,
                    onExportToUri = onExportBackup,
                    onRestoreFromUri = onRestoreBackup,
                    position = GroupPosition.MIDDLE
                )
            }

            CollapsibleCategoryCard(
                title = stringResource(R.string.settings_category_about),
                summary = stringResource(R.string.settings_category_about_summary),
                icon = Icons.Rounded.Info,
                position = GroupPosition.BOTTOM,
                expanded = false,
                onToggleExpand = { showAbout = true },
                navigates = true
            ) {}

            Spacer(modifier = Modifier.height(36.dp))
        }
    }
    AnimatedVisibility(
        visible = showAbout,
        enter = slideInHorizontally(tween(300)) { it },
        exit = slideOutHorizontally(tween(300)) { it }
    ) {
        AboutScreen(onBack = { showAbout = false })
    }
    }
}

/** Atenuasi volume keluaran USB DAC; hanya berlaku saat jalur USB bit-perfect aktif. */
@Composable
private fun DacVolumeCard(onChange: (Int) -> Unit) {
    val percent by UsbAudioEngineState.dacVolumePercent.collectAsState()
    val usbActive by UsbAudioEngineState.usbPathActive.collectAsState()

    Surface(
        shape = groupCardShape(GroupPosition.MIDDLE),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(Dimens.Space16)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.setting_dac_volume_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "$percent%",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = stringResource(
                    if (usbActive) R.string.setting_dac_volume_desc else R.string.setting_dac_volume_no_dac
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(Dimens.Space4))
            Text(
                text = stringResource(R.string.setting_dac_volume_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
            Slider(
                value = percent.toFloat(),
                onValueChange = { onChange(it.roundToInt()) },
                valueRange = 0f..100f,
                enabled = usbActive
            )
        }
    }
}

@Composable
private fun localizedBitPerfectReason(reason: String): String = when (reason) {
    "System mixer" -> stringResource(R.string.bp_reason_system_mixer)
    "USB audio output (system mixer)" -> stringResource(R.string.bp_reason_usb_mixer)
    "Default audio path (no USB DAC detected)" -> stringResource(R.string.bp_reason_no_dac)
    "USB permission needed" -> stringResource(R.string.bp_reason_permission)
    "Switching to USB driver…" -> stringResource(R.string.bp_reason_switching)
    "USB Bit-Perfect (native driver)" -> stringResource(R.string.bp_reason_active)
    "USB driver ready • waiting for playback" -> stringResource(R.string.bp_reason_ready)
    else -> reason
}
