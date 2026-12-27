package adnsson.musicplayer.widget

import adnsson.musicplayer.MainActivity
import adnsson.musicplayer.R
import adnsson.musicplayer.data.prefs.PrefKeys
import adnsson.musicplayer.player.MusicPlaybackService
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.widget.RemoteViews

class MusicCircleWidgetProvider : AppWidgetProvider() {

    companion object {
        private const val ACTION_FAVORITE = "adnsson.musicplayer.widget.ACTION_FAVORITE"

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, MusicCircleWidgetProvider::class.java))
            if (ids.isNotEmpty()) update(context, manager, ids)
        }

        private fun currentSongId(context: Context): Long? {
            val session = context.getSharedPreferences("player_last_session", Context.MODE_PRIVATE)
            if (!session.contains(MusicPlaybackService.KEY_QUEUE_ITEMS)) return null
            return session.getLong("last_played_song_id", -1L).takeIf { it >= 0 }
        }

        private fun favoriteIds(context: Context): Set<Long> =
            context.getSharedPreferences(PrefKeys.FILE, Context.MODE_PRIVATE)
                .getString(PrefKeys.FAVORITE_SONG_IDS, null)
                ?.split(",")?.mapNotNull { it.toLongOrNull() }?.toSet()
                .orEmpty()

        private fun update(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val prefs = context.getSharedPreferences(MusicWidgetProvider.PREFS_WIDGET, Context.MODE_PRIVATE)
            val isPlaying = prefs.getBoolean("is_playing", false)
            val bitmap = prefs.getString("art_uri", null)?.let {
                MusicWidgetProvider.loadRoundedSampledArt(context, Uri.parse(it), 0.5f)
            }
            val songId = currentSongId(context)
            val isFavorite = songId != null && songId in favoriteIds(context)
            val colors = MusicWidgetProvider.resolveThemeColors(context, WidgetThemeStyle.ARTWORK.key, bitmap)

            val views = RemoteViews(context.packageName, R.layout.widget_music_circle)
            if (bitmap != null) {
                views.setImageViewBitmap(R.id.widget_circle_art, bitmap)
            } else {
                views.setImageViewResource(R.id.widget_circle_art, R.drawable.widget_default_cover_circle)
            }
            views.setImageViewResource(
                R.id.widget_circle_favorite,
                if (isFavorite) R.drawable.ic_widget_heart_filled else R.drawable.ic_widget_heart
            )
            views.setImageViewResource(
                R.id.widget_circle_play_pause,
                if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )
            for (button in intArrayOf(R.id.widget_circle_favorite, R.id.widget_circle_play_pause)) {
                views.setColorStateList(button, "setBackgroundTintList", ColorStateList.valueOf(colors.playButtonBg))
                views.setColorStateList(button, "setImageTintList", ColorStateList.valueOf(colors.onPlayButton))
            }

            val openApp = PendingIntent.getActivity(
                context,
                100,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(MainActivity.EXTRA_OPEN_NOW_PLAYING, true)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_circle_art, openApp)

            val favorite = PendingIntent.getBroadcast(
                context,
                104,
                Intent(context, MusicCircleWidgetProvider::class.java).setAction(ACTION_FAVORITE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_circle_favorite, if (songId != null) favorite else openApp)
            views.setOnClickPendingIntent(
                R.id.widget_circle_play_pause,
                if (songId != null) {
                    MusicWidgetProvider.buildWidgetClickIntent(context, MusicWidgetProvider.ACTION_PLAY_PAUSE, 102)
                } else {
                    openApp
                }
            )
            manager.updateAppWidget(ids, views)
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        update(context, appWidgetManager, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != ACTION_FAVORITE) return
        val songId = currentSongId(context) ?: return
        val current = favoriteIds(context)
        val updated = if (songId in current) current - songId else current + songId
        context.getSharedPreferences(PrefKeys.FILE, Context.MODE_PRIVATE)
            .edit()
            .putString(PrefKeys.FAVORITE_SONG_IDS, updated.joinToString(","))
            .apply()
        updateAll(context)
    }
}
