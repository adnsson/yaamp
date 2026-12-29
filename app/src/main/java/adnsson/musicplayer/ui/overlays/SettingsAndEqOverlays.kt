package adnsson.musicplayer.ui.overlays

import adnsson.musicplayer.app.AppSettingsScreen
import adnsson.musicplayer.state.AppController
import adnsson.musicplayer.state.AppData
import adnsson.musicplayer.ui.components.animation.SlideInOverlay
import adnsson.musicplayer.ui.screens.player.EqualizerScreen
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex

@Composable
fun SettingsAndEqOverlays(app: AppController, data: AppData) {
    SlideInOverlay(
        visible = app.nav.showSettingsModal,
        isTopMost = !app.nav.showStandaloneEqualizer && app.nav.selectedSongDetail == null,
        onDismiss = { app.nav.closeSettingsModal() }
    ) {
        AppSettingsScreen(
            app = app,
            data = data,
            initialCategory = app.nav.initialSettingsCategory,
            onBack = { app.nav.closeSettingsModal() }
        )
    }

    EqualizerOverlay(app, data)

    Box(modifier = Modifier.fillMaxSize().zIndex(30f)) {
        SongDetailOverlay(app, data)
    }
}

/**
 * Host Edit Profile fullscreen (tanpa Dialog) untuk dipasang di root layout
 * di atas PlayerOverlays & SettingsAndEqOverlays agar menutupi status bar penuh.
 */
@Composable
fun EditProfileRootOverlay(
    visible: Boolean,
    initialName: String,
    initialAvatarUri: android.net.Uri?,
    initialBannerUri: android.net.Uri? = null,
    fallbackBannerArtUri: android.net.Uri? = null,
    onDismiss: () -> Unit,
    onSave: (String, android.net.Uri?) -> Unit,
    onSaveBanner: (android.net.Uri?) -> Unit = {}
) {
    Box(modifier = Modifier.fillMaxSize().zIndex(999f)) {
        EditProfileOverlay(
            visible = visible,
            initialName = initialName,
            initialAvatarUri = initialAvatarUri,
            initialBannerUri = initialBannerUri,
            fallbackBannerArtUri = fallbackBannerArtUri,
            onDismiss = onDismiss,
            onSave = onSave,
            onSaveBanner = onSaveBanner
        )
    }
}

@Composable
private fun EqualizerOverlay(app: AppController, data: AppData) {
    val eq = app.player.equalizerManager
    SlideInOverlay(
        visible = app.nav.showStandaloneEqualizer,
        isTopMost = true,
        onDismiss = { app.nav.showStandaloneEqualizer = false }
    ) {
        EqualizerScreen(
            eqState = data.playback.eqState,
            onToggleEnabled = { eq.setEnabled(it) },
            onSelectPreset = { eq.applyPreset(it) },
            onPreampChange = { eq.setPreamp(it) },
            onBandLevelChange = { idx, db -> eq.setBandLevel(idx, db) },
            onReset = { eq.resetToFlat() },
            onClose = { app.nav.showStandaloneEqualizer = false },
            swipeRightToClose = true
        )
    }
}
