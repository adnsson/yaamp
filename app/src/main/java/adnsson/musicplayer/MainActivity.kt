package adnsson.musicplayer

import adnsson.musicplayer.ui.components.player.LocalSeekPlayer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.rememberSaveable
import adnsson.musicplayer.app.MusicPlayerRoot
import adnsson.musicplayer.data.playlist.AppDatabase
import adnsson.musicplayer.data.prefs.PrefKeys
import adnsson.musicplayer.data.repository.AudioRepository
import adnsson.musicplayer.player.PlayerController
import adnsson.musicplayer.ui.components.feedback.ExpressiveSplashOverlay
import adnsson.musicplayer.ui.screens.onboarding.OnboardingSetupScreen
import adnsson.musicplayer.ui.theme.rememberBooleanPref
import adnsson.musicplayer.ui.theme.rememberCoverArtColorScheme
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN_NOW_PLAYING = "extra_open_now_playing"
        private const val KEY_ONBOARDING_DONE = "onboarding_setup_done"
    }

    private lateinit var playerController: PlayerController
    private var openNowPlayingFromNotification by mutableStateOf(false)
    private var externalAudioUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        if (intent?.getBooleanExtra(EXTRA_OPEN_NOW_PLAYING, false) == true) {
            openNowPlayingFromNotification = true
        }
        handleIncomingIntent(intent)

        val db = AppDatabase.getInstance(this)
        val playlistDao = db.playlistDao()
        val repository = AudioRepository(this)
        val prefs = getSharedPreferences(PrefKeys.FILE, Context.MODE_PRIVATE)

        playerController = PlayerController(this, playlistDao)

        setContent {
            val isDark = isSystemInDarkTheme()
            SideEffect {
                val insetsController = WindowInsetsControllerCompat(window, window.decorView)
                insetsController.isAppearanceLightStatusBars = !isDark
                insetsController.isAppearanceLightNavigationBars = !isDark
            }

            val systemColorScheme = remember(isDark) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (isDark) dynamicDarkColorScheme(this@MainActivity) else dynamicLightColorScheme(this@MainActivity)
                } else {
                    if (isDark) darkColorScheme() else lightColorScheme()
                }
            }
            val coverThemeEnabled by rememberBooleanPref(prefs, PrefKeys.COVER_ART_THEME, false)
            val currentSong by playerController.currentSong.collectAsState()
            val colorScheme = rememberCoverArtColorScheme(
                albumArtUri = currentSong?.albumArtUri,
                enabled = coverThemeEnabled,
                isDark = isDark,
                fallback = systemColorScheme
            )

            CompositionLocalProvider(LocalSeekPlayer provides playerController) {
                MaterialTheme(colorScheme = colorScheme) {
                    var showSplash by remember { mutableStateOf(true) }
                    var showOnboarding by remember {
                        mutableStateOf(!prefs.getBoolean(KEY_ONBOARDING_DONE, false))
                    }
                    var showPostOnboardingLibraryUpdate by remember { mutableStateOf(false) }
                    var pendingRestoreUri by rememberSaveable { mutableStateOf<Uri?>(null) }

                    Box(modifier = Modifier.fillMaxSize()) {
                        if (!showOnboarding) {
                            MusicPlayerRoot(
                                repository = repository,
                                playlistDao = playlistDao,
                                playerController = playerController,
                                showInitialLibraryUpdatingOverlay = showPostOnboardingLibraryUpdate,
                                onDismissInitialLibraryUpdatingOverlay = {
                                    showPostOnboardingLibraryUpdate = false
                                },
                                openNowPlayingTrigger = openNowPlayingFromNotification,
                                onConsumedOpenNowPlayingTrigger = { openNowPlayingFromNotification = false },
                                externalAudioUri = externalAudioUri,
                                onConsumedExternalAudioUri = { externalAudioUri = null },
                                pendingRestoreUri = pendingRestoreUri,
                                onConsumedPendingRestore = { pendingRestoreUri = null }
                            )
                        }

                        AnimatedVisibility(
                            visible = !showSplash && showOnboarding,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            OnboardingSetupScreen(
                                onComplete = {
                                    prefs.edit().putBoolean(KEY_ONBOARDING_DONE, true).apply()
                                    showOnboarding = false
                                    showPostOnboardingLibraryUpdate = true
                                },
                                onRestoreBackup = { uri ->
                                    pendingRestoreUri = uri
                                }
                            )
                        }

                        AnimatedVisibility(
                            visible = showSplash,
                            exit = fadeOut()
                        ) {
                            ExpressiveSplashOverlay(onFinished = { showSplash = false })
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (::playerController.isInitialized) playerController.setUiActive(true)
    }

    override fun onStop() {
        if (::playerController.isInitialized) playerController.setUiActive(false)
        super.onStop()
        if (::playerController.isInitialized) playerController.saveLastSessionState()
    }

    override fun onDestroy() {
        if (::playerController.isInitialized) playerController.release()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_NOW_PLAYING, false)) {
            openNowPlayingFromNotification = true
        }
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.data?.let { uri ->
                externalAudioUri = uri
            }
        }
    }
}
