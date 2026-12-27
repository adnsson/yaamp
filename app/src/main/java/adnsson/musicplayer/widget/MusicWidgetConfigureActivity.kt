package adnsson.musicplayer.widget

import adnsson.musicplayer.R
import adnsson.musicplayer.ui.components.widget.WidgetConfigureBottomSheet
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*

class MusicWidgetConfigureActivity : ComponentActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        setResult(RESULT_CANCELED)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val prefs = getSharedPreferences(MusicWidgetProvider.PREFS_WIDGET, Context.MODE_PRIVATE)
        val initialStyleKey = prefs.getString("style_$appWidgetId", WidgetThemeStyle.ARTWORK.key)
        val initialStyle = if (initialStyleKey == WidgetThemeStyle.ARTWORK.key) {
            WidgetThemeStyle.ARTWORK
        } else {
            WidgetThemeStyle.SYSTEM
        }
        val initialShowArtist = prefs.getBoolean("show_artist_$appWidgetId", true)

        val previewTitle = prefs.getString("title", null) ?: getString(R.string.widget_default_title)
        val previewArtist = prefs.getString("artist", null) ?: getString(R.string.widget_default_artist)
        val previewArtUri = prefs.getString("art_uri", null)
        val previewIsPlaying = prefs.getBoolean("is_playing", false)

        setContent {
            val isDark = isSystemInDarkTheme()
            val colorScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (isDark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            } else {
                if (isDark) darkColorScheme() else lightColorScheme()
            }

            MaterialTheme(colorScheme = colorScheme) {
                WidgetConfigureBottomSheet(
                    songTitle = previewTitle,
                    songArtist = previewArtist,
                    artUriString = previewArtUri,
                    isPlaying = previewIsPlaying,
                    initialStyle = initialStyle,
                    initialShowArtist = initialShowArtist,
                    onDismiss = { finish() },
                    onSave = { selectedStyle, showArtist ->
                        prefs.edit()
                            .putString("style_$appWidgetId", selectedStyle.key)
                            .putBoolean("show_artist_$appWidgetId", showArtist)
                            .apply()

                        val manager = AppWidgetManager.getInstance(this)
                        MusicWidgetProvider.updateSingleWidget(this, manager, appWidgetId)

                        val resultValue = Intent().apply {
                            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                        }
                        setResult(RESULT_OK, resultValue)
                        finish()
                    }
                )
            }
        }
    }
}
