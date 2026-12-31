package adnsson.musicplayer.app

import adnsson.musicplayer.ui.components.settings.LibraryScanSettings
import adnsson.musicplayer.R
import adnsson.musicplayer.data.backup.BackupRestoreManager
import adnsson.musicplayer.model.RootTab
import adnsson.musicplayer.state.AppController
import adnsson.musicplayer.state.AppData
import adnsson.musicplayer.ui.screens.settings.SettingsCategory
import adnsson.musicplayer.ui.screens.settings.SettingsScreen
import adnsson.musicplayer.util.openAllFilesAccessSettings
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.launch

@Composable
fun AppSettingsScreen(
    app: AppController,
    data: AppData,
    initialCategory: SettingsCategory? = null,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = app.settings
    val nav = app.nav
    val player = app.player
    val playback = data.playback
    val latestAllSongs by rememberUpdatedState(data.allSongs)
    val latestSongsById by rememberUpdatedState(data.songsById)

    val settingsTabOrdinal = RootTab.SETTINGS.ordinal
    val isSettingsTabActive = app.pagers.activeRootTab == RootTab.SETTINGS &&
        app.pagers.root.targetPage == settingsTabOrdinal
    val hasAnyOverlayOpen = nav.hasOverlayOnTop || nav.newPlaylistForSongs != null

    val handleBack: () -> Unit = if (isSettingsTabActive && !hasAnyOverlayOpen) {
        {
            app.scope.launch {
                app.pagers.root.animateScrollToPage(RootTab.LIBRARY.ordinal)
            }
        }
    } else {
        onBack
    }

    BackHandler(enabled = isSettingsTabActive && !hasAnyOverlayOpen) {
        handleBack()
    }
    
    var hasAllFilesAccess by remember { mutableStateOf(app.repository.hasAllFilesAccess()) }
    DisposableEffect(context) {
        val owner = context as? LifecycleOwner
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAllFilesAccess = app.repository.hasAllFilesAccess()
            }
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }

    var isBackupRestoreBusy by remember { mutableStateOf(false) }
    var backupRestoreStatus by remember { mutableStateOf<String?>(null) }

    SettingsScreen(
        initialCategory = initialCategory,
        libraryContent = {
            LibraryScanSettings(
                filter = settings.scanFilter,
                folders = app.library.scannedFolders,
                songCount = data.allSongs.size,
                isScanning = app.isScanning(),
                onScan = app.scanNow,
                onFilterChange = { settings.updateScanFilter(it) }
            )
        },
        visibleHomeSections = settings.visibleHomeSections,
        onToggleHomeSection = { settings.toggleHomeSection(it) },
        blurEffectsEnabled = settings.blurEffectsEnabled,
        onToggleBlurEffects = { settings.updateBlurEffects(it) },
        coverArtThemeEnabled = settings.coverArtThemeEnabled,
        onToggleCoverArtTheme = { settings.updateCoverArtTheme(it) },
        hiddenLibraryTabs = settings.hiddenLibraryTabs,
        onUpdateHiddenLibraryTabs = { settings.updateHiddenLibraryTabs(it) },
        miniPlayerRootOnly = settings.miniPlayerRootOnly,
        onSelectMiniPlayerRootOnly = { settings.updateMiniPlayerRootOnly(it) },
        miniPlayerSwipeEnabled = settings.miniPlayerSwipeEnabled,
        onToggleMiniPlayerSwipe = { settings.updateMiniPlayerSwipe(it) },
        nowPlayingCoverSwipeTrack = settings.nowPlayingCoverSwipeTrack,
        onToggleNowPlayingCoverSwipeTrack = { settings.updateNowPlayingCoverSwipeTrack(it) },
        usbBitPerfectEnabled = settings.usbBitPerfectEnabled,
        onToggleUsbBitPerfect = { enabled ->
            settings.updateUsbBitPerfect(enabled)
            player.setBitPerfectMode(enabled)
        },
        hasAllFilesAccess = hasAllFilesAccess,
        onOpenStorageAccess = { openAllFilesAccessSettings(context) },
        bitPerfectStatus = playback.bitPerfectStatus,
        onChangeDacVolume = { player.setDacVolumePercent(it) },
        eqState = playback.eqState,
        onToggleEqEnabled = { player.equalizerManager.setEnabled(it) },
        onOpenFullEqualizer = { nav.showStandaloneEqualizer = true },
        lyricSettings = settings.lyricSettings,
        onUpdateLyricSettings = { settings.updateLyricSettings(it) },
        isBackupRestoreBusy = isBackupRestoreBusy,
        backupRestoreStatus = backupRestoreStatus,
        onExportBackup = { targetUri, categories ->
            scope.launch {
                isBackupRestoreBusy = true
                backupRestoreStatus = null
                val result = BackupRestoreManager.exportToUri(
                    context = context,
                    targetUri = targetUri,
                    appSettings = settings,
                    playlistDao = app.playlistDao,
                    allSongs = latestAllSongs,
                    songsById = latestSongsById,
                    categories = categories
                )
                isBackupRestoreBusy = false
                backupRestoreStatus = result.fold(
                    onSuccess = { context.getString(R.string.backup_success_msg) },
                    onFailure = { it.localizedMessage ?: context.getString(R.string.backup_failed_msg) }
                )
            }
        },
        onRestoreBackup = { sourceUri ->
            scope.launch {
                isBackupRestoreBusy = true
                backupRestoreStatus = null
                val result = restoreBackupAndRestart(
                    context = context,
                    sourceUri = sourceUri,
                    settings = settings,
                    playlistDao = app.playlistDao,
                    player = player,
                    songs = latestAllSongs
                )
                isBackupRestoreBusy = false
                backupRestoreStatus = result.exceptionOrNull()?.let {
                    it.localizedMessage ?: context.getString(R.string.restore_failed_msg)
                }
            }
        },
        onBack = handleBack
    )
}
