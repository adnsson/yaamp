package adnsson.musicplayer.util

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import adnsson.musicplayer.R
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes

enum class LauncherIcon(
    private val aliasName: String,
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int,
    @DrawableRes val smallIconRes: Int
) {
    PLUG_PLAY(
        "adnsson.musicplayer.LauncherPlugPlay",
        R.string.launcher_name_plug_play,
        R.mipmap.ic_launcher,
        R.drawable.ic_notif_plug_play
    ),
    MUSIC(
        "adnsson.musicplayer.LauncherMusic",
        R.string.launcher_name_music,
        R.mipmap.ic_launcher_music,
        R.drawable.ic_notif_music
    );

    private fun component(context: Context) = ComponentName(context.packageName, aliasName)

    companion object {
        /** Naik setiap nama/ikon app diganti, agar UI yang menampilkannya ikut diperbarui. */
        var revision by mutableIntStateOf(0)
            private set

        fun current(context: Context): LauncherIcon {
            val state = context.packageManager.getComponentEnabledSetting(MUSIC.component(context))
            return if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) MUSIC else PLUG_PLAY
        }

        fun select(context: Context, icon: LauncherIcon) {
            // Enable the new alias first so the app always has a launcher entry.
            (listOf(icon) + (entries - icon)).forEach {
                context.packageManager.setComponentEnabledSetting(
                    it.component(context),
                    if (it == icon) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
            revision++
        }
    }
}
