package adnsson.musicplayer.data.backup

import adnsson.musicplayer.R
import androidx.annotation.StringRes

enum class BackupCategory(@StringRes val titleRes: Int, @StringRes val descRes: Int) {
    SETTINGS(R.string.backup_cat_settings, R.string.backup_cat_settings_desc),
    APPEARANCE(R.string.backup_cat_appearance, R.string.backup_cat_appearance_desc),
    LIBRARY(R.string.backup_cat_library, R.string.backup_cat_library_desc),
    PLAYBACK(R.string.backup_cat_playback, R.string.backup_cat_playback_desc),
    ARTISTS(R.string.backup_cat_artists, R.string.backup_cat_artists_desc),
    PROFILE(R.string.backup_cat_profile, R.string.backup_cat_profile_desc)
}
