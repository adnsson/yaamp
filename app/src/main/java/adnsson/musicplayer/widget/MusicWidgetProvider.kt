package adnsson.musicplayer.widget

import adnsson.musicplayer.MainActivity
import adnsson.musicplayer.R
import adnsson.musicplayer.player.MusicPlaybackService
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.text.format.DateUtils
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette

class MusicWidgetProvider : AppWidgetProvider() {

    internal data class RemoteThemeColors(
        val containerBg: Int,
        val artBg: Int,
        val pillGroupBg: Int,
        val playButtonBg: Int,
        val onPlayButton: Int,
        val onSurface: Int,
        val onSurfaceVariant: Int
    )

    companion object {
        const val ACTION_PREV = "adnsson.musicplayer.widget.ACTION_PREV"
        const val ACTION_PLAY_PAUSE = "adnsson.musicplayer.widget.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "adnsson.musicplayer.widget.ACTION_NEXT"

        const val PREFS_WIDGET = "music_widget_state"

        fun updateWidgetState(
            context: Context,
            title: String?,
            artist: String?,
            albumArtUri: Uri?,
            isPlaying: Boolean,
            positionMs: Long? = null,
            durationMs: Long? = null
        ) {
            val prefs = context.getSharedPreferences(PREFS_WIDGET, Context.MODE_PRIVATE)
            prefs.edit()
                .putString("title", title)
                .putString("artist", artist)
                .putString("art_uri", albumArtUri?.toString())
                .putBoolean("is_playing", isPlaying)
                .apply { positionMs?.let { putLong("position_ms", it) } }
                .apply { durationMs?.let { putLong("duration_ms", it) } }
                .apply()

            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, MusicWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                for (id in ids) {
                    updateSingleWidget(context, manager, id)
                }
            }
            MusicCircleWidgetProvider.updateAll(context)
        }

        /** Hanya memperbarui progress, tanpa mengirim ulang bitmap cover. */
        fun updateProgress(context: Context, positionMs: Long, durationMs: Long) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, MusicWidgetProvider::class.java))
            if (ids.isEmpty()) return
            context.getSharedPreferences(PREFS_WIDGET, Context.MODE_PRIVATE).edit()
                .putLong("position_ms", positionMs)
                .putLong("duration_ms", durationMs)
                .apply()
            val views = RemoteViews(context.packageName, R.layout.widget_music_player)
            bindProgress(views, positionMs, durationMs)
            manager.partiallyUpdateAppWidget(ids, views)
        }

        private fun bindProgress(views: RemoteViews, positionMs: Long, durationMs: Long) {
            val duration = durationMs.coerceAtLeast(0L)
            val position = positionMs.coerceIn(0L, duration)
            val progress = if (duration > 0) (position * 1000 / duration).toInt() else 0
            views.setProgressBar(R.id.widget_progress, 1000, progress, false)
            views.setTextViewText(R.id.widget_time_elapsed, DateUtils.formatElapsedTime(position / 1000))
            views.setTextViewText(R.id.widget_time_total, DateUtils.formatElapsedTime(duration / 1000))
        }

        fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val prefs = context.getSharedPreferences(PREFS_WIDGET, Context.MODE_PRIVATE)
            val title = prefs.getString("title", null) ?: context.getString(R.string.widget_default_title)
            val artist = prefs.getString("artist", null) ?: context.getString(R.string.widget_default_artist)
            val artUriStr = prefs.getString("art_uri", null)
            val isPlaying = prefs.getBoolean("is_playing", false)

            val styleKey = prefs.getString("style_$appWidgetId", WidgetThemeStyle.ARTWORK.key)
            val showArtist = prefs.getBoolean("show_artist_$appWidgetId", true)

            val views = RemoteViews(context.packageName, R.layout.widget_music_player)
            views.setTextViewText(R.id.widget_song_title, title)
            views.setTextViewText(R.id.widget_song_artist, artist)
            views.setViewVisibility(R.id.widget_song_artist, if (showArtist) View.VISIBLE else View.GONE)

            views.setImageViewResource(
                R.id.widget_btn_play_pause,
                if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )

            val bitmap = artUriStr?.let { loadRoundedSampledArt(context, Uri.parse(it)) }
            bindProgress(views, prefs.getLong("position_ms", 0L), prefs.getLong("duration_ms", 0L))
            if (bitmap != null) {
                views.setImageViewBitmap(R.id.widget_album_art, bitmap)
            } else {
                views.setImageViewResource(R.id.widget_album_art, R.drawable.widget_default_cover)
            }

            val themeColors = resolveThemeColors(context, styleKey, bitmap)
            val dividerColor = ColorUtils.setAlphaComponent(themeColors.onSurface, 45)

            views.setColorStateList(
                R.id.widget_root,
                "setBackgroundTintList",
                ColorStateList.valueOf(themeColors.containerBg)
            )
            views.setColorStateList(
                R.id.widget_album_art,
                "setBackgroundTintList",
                ColorStateList.valueOf(themeColors.artBg)
            )
            views.setColorStateList(
                R.id.widget_controls_group,
                "setBackgroundTintList",
                ColorStateList.valueOf(themeColors.pillGroupBg)
            )
            views.setColorStateList(
                R.id.widget_btn_play_pause,
                "setBackgroundTintList",
                ColorStateList.valueOf(themeColors.playButtonBg)
            )
            views.setColorStateList(
                R.id.widget_btn_play_pause,
                "setImageTintList",
                ColorStateList.valueOf(themeColors.onPlayButton)
            )
            views.setColorStateList(
                R.id.widget_btn_prev,
                "setImageTintList",
                ColorStateList.valueOf(themeColors.onSurface)
            )
            views.setColorStateList(
                R.id.widget_btn_next,
                "setImageTintList",
                ColorStateList.valueOf(themeColors.onSurface)
            )
            views.setInt(R.id.widget_divider_1, "setBackgroundColor", dividerColor)
            views.setInt(R.id.widget_divider_2, "setBackgroundColor", dividerColor)
            views.setColorStateList(
                R.id.widget_progress,
                "setProgressTintList",
                ColorStateList.valueOf(themeColors.playButtonBg)
            )
            views.setColorStateList(
                R.id.widget_progress,
                "setProgressBackgroundTintList",
                ColorStateList.valueOf(dividerColor)
            )
            views.setTextColor(R.id.widget_time_elapsed, themeColors.onSurfaceVariant)
            views.setTextColor(R.id.widget_time_total, themeColors.onSurfaceVariant)
            views.setTextColor(R.id.widget_song_title, themeColors.onSurface)
            views.setTextColor(R.id.widget_song_artist, themeColors.onSurfaceVariant)

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_NOW_PLAYING, true)
            }
            val openAppPending = PendingIntent.getActivity(
                context,
                100,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openAppPending)

            // Belum ada antrean tersimpan: buka app, jangan nyalakan foreground service tanpa lagu
            val hasQueue = context.getSharedPreferences("player_last_session", Context.MODE_PRIVATE)
                .contains(MusicPlaybackService.KEY_QUEUE_ITEMS)
            fun click(action: String, code: Int) =
                if (hasQueue) buildWidgetClickIntent(context, action, code) else openAppPending
            views.setOnClickPendingIntent(R.id.widget_btn_prev, click(ACTION_PREV, 101))
            views.setOnClickPendingIntent(R.id.widget_btn_play_pause, click(ACTION_PLAY_PAUSE, 102))
            views.setOnClickPendingIntent(R.id.widget_btn_next, click(ACTION_NEXT, 103))

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        internal fun resolveThemeColors(
            context: Context,
            styleKey: String?,
            bitmap: Bitmap?
        ): RemoteThemeColors {
            return if (styleKey != WidgetThemeStyle.ARTWORK.key) {
                resolveSystemThemeColors(context)
            } else {
                if (bitmap == null) {
                    RemoteThemeColors(
                        containerBg = 0xFF2B2438.toInt(),
                        artBg = 0xFF3E3550.toInt(),
                        pillGroupBg = 0xFF3A314A.toInt(),
                        playButtonBg = 0xFFD5C8F2.toInt(),
                        onPlayButton = 0xFF241A38.toInt(),
                        onSurface = 0xFFF5F2FA.toInt(),
                        onSurfaceVariant = 0xFFD4CDE2.toInt()
                    )
                } else {
                    val palette = Palette.from(bitmap).maximumColorCount(16).generate()
                    val vibrantSwatch = palette.vibrantSwatch
                        ?: palette.darkVibrantSwatch
                        ?: palette.lightVibrantSwatch
                        ?: palette.mutedSwatch
                        ?: palette.dominantSwatch
                    val rawBase = vibrantSwatch?.rgb ?: 0xFF352D44.toInt()
                    val rawAccent = (
                        palette.lightVibrantSwatch
                            ?: palette.vibrantSwatch
                            ?: palette.lightMutedSwatch
                            ?: vibrantSwatch
                    )?.rgb ?: 0xFFD5C8F2.toInt()

                    var containerBg = ColorUtils.blendARGB(rawBase, Color.BLACK, 0.24f)
                    while (ColorUtils.calculateContrast(Color.WHITE, containerBg) < 4.5) {
                        containerBg = ColorUtils.blendARGB(containerBg, Color.BLACK, 0.14f)
                    }

                    val artBg = ColorUtils.blendARGB(containerBg, Color.WHITE, 0.12f)
                    val pillGroupBg = ColorUtils.blendARGB(containerBg, Color.WHITE, 0.10f)

                    var playButtonBg = ColorUtils.blendARGB(rawAccent, Color.WHITE, 0.28f)
                    while (ColorUtils.calculateContrast(playButtonBg, pillGroupBg) < 3.0) {
                        playButtonBg = ColorUtils.blendARGB(playButtonBg, Color.WHITE, 0.16f)
                    }

                    val onPlayButton = if (ColorUtils.calculateLuminance(playButtonBg) > 0.42) {
                        0xFF1A1622.toInt()
                    } else {
                        Color.WHITE
                    }
                    RemoteThemeColors(
                        containerBg = containerBg,
                        artBg = artBg,
                        pillGroupBg = pillGroupBg,
                        playButtonBg = playButtonBg,
                        onPlayButton = onPlayButton,
                        onSurface = 0xFFF7F4FC.toInt(),
                        onSurfaceVariant = 0xFFDDD6EA.toInt()
                    )
                }
            }
        }

        private fun resolveSystemThemeColors(context: Context): RemoteThemeColors {
            val isDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                return if (isDark) {
                    val containerBg = ContextCompat.getColor(context, android.R.color.system_neutral1_900)
                    val artBg = ContextCompat.getColor(context, android.R.color.system_accent2_800)
                    val pillGroupBg = ContextCompat.getColor(context, android.R.color.system_neutral1_800)
                    val playButtonBg = ContextCompat.getColor(context, android.R.color.system_accent1_200)
                    val onPlayButton = ContextCompat.getColor(context, android.R.color.system_accent1_900)
                    val onSurface = ContextCompat.getColor(context, android.R.color.system_neutral1_50)
                    val onSurfaceVariant = ContextCompat.getColor(context, android.R.color.system_neutral2_200)
                    RemoteThemeColors(
                        containerBg = containerBg,
                        artBg = artBg,
                        pillGroupBg = pillGroupBg,
                        playButtonBg = playButtonBg,
                        onPlayButton = onPlayButton,
                        onSurface = onSurface,
                        onSurfaceVariant = onSurfaceVariant
                    )
                } else {
                    val containerBg = ContextCompat.getColor(context, android.R.color.system_neutral1_50)
                    val artBg = ContextCompat.getColor(context, android.R.color.system_accent2_100)
                    val pillGroupBg = ContextCompat.getColor(context, android.R.color.system_neutral1_100)
                    val playButtonBg = ContextCompat.getColor(context, android.R.color.system_accent1_600)
                    val onPlayButton = ContextCompat.getColor(context, android.R.color.system_neutral1_0)
                    val onSurface = ContextCompat.getColor(context, android.R.color.system_neutral1_900)
                    val onSurfaceVariant = ContextCompat.getColor(context, android.R.color.system_neutral2_700)
                    RemoteThemeColors(
                        containerBg = containerBg,
                        artBg = artBg,
                        pillGroupBg = pillGroupBg,
                        playButtonBg = playButtonBg,
                        onPlayButton = onPlayButton,
                        onSurface = onSurface,
                        onSurfaceVariant = onSurfaceVariant
                    )
                }
            }

            return if (isDark) {
                RemoteThemeColors(
                    containerBg = 0xFF1F1916.toInt(),
                    artBg = 0xFF4B372B.toInt(),
                    pillGroupBg = 0xFF332A25.toInt(),
                    playButtonBg = 0xFFF4B995.toInt(),
                    onPlayButton = 0xFF472109.toInt(),
                    onSurface = 0xFFF6EBE5.toInt(),
                    onSurfaceVariant = 0xFFD6C3B8.toInt()
                )
            } else {
                RemoteThemeColors(
                    containerBg = 0xFFF7EFEA.toInt(),
                    artBg = 0xFFF2D8C8.toInt(),
                    pillGroupBg = 0xFFE9DFD9.toInt(),
                    playButtonBg = 0xFF8C5332.toInt(),
                    onPlayButton = Color.WHITE,
                    onSurface = 0xFF221A15.toInt(),
                    onSurfaceVariant = 0xFF53443C.toInt()
                )
            }
        }

        internal fun buildWidgetClickIntent(context: Context, widgetAction: String, reqCode: Int): PendingIntent {
            val intent = Intent(context, MusicPlaybackService::class.java).apply {
                action = widgetAction
            }
            return PendingIntent.getForegroundService(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        internal fun loadRoundedSampledArt(context: Context, uri: Uri, radiusFraction: Float = 0.17f): Bitmap? {
            return try {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                // Sisi terpendek dijaga sekitar 400-800 px agar cover besar tetap tajam
                opts.inSampleSize = (minOf(opts.outWidth, opts.outHeight) / 400).coerceAtLeast(1)
                opts.inJustDecodeBounds = false
                val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                } ?: return null

                val size = minOf(raw.width, raw.height).coerceAtLeast(1)
                val xOffset = (raw.width - size) / 2
                val yOffset = (raw.height - size) / 2
                val squared = Bitmap.createBitmap(raw, xOffset, yOffset, size, size)
                if (squared != raw) raw.recycle()

                val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(output)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                val rect = RectF(0f, 0f, size.toFloat(), size.toFloat())
                val radius = size * radiusFraction

                canvas.drawRoundRect(rect, radius, radius, paint)
                paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
                canvas.drawBitmap(squared, 0f, 0f, paint)
                squared.recycle()
                output
            } catch (e: Exception) {
                android.util.Log.w("MusicPlayer.MusicWidgetProvider", "Handled exception", e)
                null
            }
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (id in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, id)
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val editor = context.getSharedPreferences(PREFS_WIDGET, Context.MODE_PRIVATE).edit()
        for (id in appWidgetIds) {
            editor.remove("style_$id").remove("show_artist_$id")
        }
        editor.apply()
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_CONFIGURATION_CHANGED) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, MusicWidgetProvider::class.java))
            for (id in ids) {
                updateSingleWidget(context, manager, id)
            }
            return
        }
    }
}
