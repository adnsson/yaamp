package adnsson.musicplayer.state

import adnsson.musicplayer.data.storage.StorageKind
import adnsson.musicplayer.model.ScanFilter
import adnsson.musicplayer.model.LibraryTab
import adnsson.musicplayer.R
import adnsson.musicplayer.data.prefs.PrefKeys
import adnsson.musicplayer.data.search.SearchHistoryStore
import adnsson.musicplayer.model.HomePinKey
import adnsson.musicplayer.model.LyricAlignment
import adnsson.musicplayer.model.LyricSettings
import adnsson.musicplayer.ui.screens.settings.HomeSectionType
import adnsson.musicplayer.util.showToast
import adnsson.musicplayer.widget.MusicCircleWidgetProvider
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

@Stable
class AppSettings(private val context: Context, val prefs: SharedPreferences, defaultUserName: String) {

    var userName by mutableStateOf(prefs.getString(PrefKeys.USER_NAME, defaultUserName) ?: defaultUserName)
        private set
    var userAvatarUri by mutableStateOf<Uri?>(prefs.getString(PrefKeys.USER_AVATAR_URI, null)?.let { Uri.parse(it) })
        private set
    var userBannerUri by mutableStateOf<Uri?>(prefs.getString(PrefKeys.USER_BANNER_URI, null)?.let { Uri.parse(it) })
        private set

    var blurEffectsEnabled by mutableStateOf(prefs.getBoolean(PrefKeys.BLUR_EFFECTS, true))
        private set
    var coverArtThemeEnabled by mutableStateOf(prefs.getBoolean(PrefKeys.COVER_ART_THEME, false))
        private set
    var miniPlayerRootOnly by mutableStateOf(prefs.getBoolean(PrefKeys.MINI_PLAYER_ROOT_ONLY, false))
        private set

    var miniPlayerSwipeEnabled by mutableStateOf(prefs.getBoolean(PrefKeys.MINI_PLAYER_SWIPE, true))
        private set
    var nowPlayingCoverSwipeTrack by mutableStateOf(prefs.getBoolean(PrefKeys.COVER_SWIPE_TRACK, true))
        private set
    var usbBitPerfectEnabled by mutableStateOf(prefs.getBoolean(PrefKeys.USB_BIT_PERFECT, true))
        private set
    var sleepFinishLastSong by mutableStateOf(prefs.getBoolean(SLEEP_FINISH_LAST_SONG_KEY, false))
        private set

    var scanFilter by mutableStateOf(
        ScanFilter(
            excludedFolders = prefs.getStringSet("scan_excluded_folders", null)?.toSet().orEmpty(),
            minDurationSec = prefs.getInt("scan_min_duration_sec", 0)
        )
    )
        private set

    fun updateScanFilter(filter: ScanFilter) {
        scanFilter = filter
        prefs.edit()
            .putStringSet("scan_excluded_folders", filter.excludedFolders)
            .putInt("scan_min_duration_sec", filter.minDurationSec)
            .apply()
    }

    /** Penyimpanan yang ditampilkan di Library; null berarti semua. */
    var libraryStorage by mutableStateOf(
        StorageKind.entries.find { it.name == prefs.getString("library_storage", null) }
    )
        private set

    fun updateLibraryStorage(kind: StorageKind?) {
        libraryStorage = kind
        prefs.edit().putString("library_storage", kind?.name).apply()
    }

    var hiddenLibraryTabs: Set<LibraryTab> by mutableStateOf(
        parseLibraryTabs(prefs.getString(PrefKeys.HIDDEN_LIBRARY_TABS, "GENRES,YEARS"))
    )

    fun updateHiddenLibraryTabs(hidden: Set<LibraryTab>) {
        // Minimal satu tab harus tetap tampil.
        if (LibraryTab.entries.none { it != LibraryTab.SEARCH && it !in hidden }) return
        hiddenLibraryTabs = hidden
        prefs.edit().putString(PrefKeys.HIDDEN_LIBRARY_TABS, hidden.joinToString(",") { it.name }).apply()
    }

    fun parseLibraryTabs(raw: String?): Set<LibraryTab> = raw.orEmpty().split(",")
        .mapNotNull { name -> LibraryTab.entries.find { it.name == name && it != LibraryTab.SEARCH } }
        .toSet()

    var visibleHomeSections: Set<HomeSectionType> by mutableStateOf(loadVisibleHomeSections())
        private set
    var pinnedHomeKeys: Set<String> by mutableStateOf(
        prefs.getString(PrefKeys.PINNED_HOME_KEYS, null)
            ?.split("|")
            ?.filter { it.isNotBlank() }
            ?.toSet()
            ?: emptySet()
    )
        private set
    var favoriteSongIds: Set<Long> by mutableStateOf(
        prefs.getString(PrefKeys.FAVORITE_SONG_IDS, null)
            ?.split(",")
            ?.mapNotNull { it.toLongOrNull() }
            ?.toSet()
            ?: emptySet()
    )
        private set
    var lyricSettings: LyricSettings by mutableStateOf(loadLyricSettings())
        private set

    val searchHistory = SearchHistoryStore(prefs)

    init {
        // Setelan "keep playing on close" sudah dihapus; bersihkan sisa nilainya.
        prefs.edit().remove(LEGACY_KEEP_PLAYING_ON_CLOSE).apply()
    }

    val pinnedSongIds: Set<Long> by derivedStateOf { pinnedHomeKeys.idsWithPrefix(HomePinKey.SONG) }
    val pinnedAlbumIds: Set<Long> by derivedStateOf { pinnedHomeKeys.idsWithPrefix(HomePinKey.ALBUM) }
    val pinnedPlaylistIds: Set<Long> by derivedStateOf { pinnedHomeKeys.idsWithPrefix(HomePinKey.PLAYLIST) }
    val pinnedArtistNames: Set<String> by derivedStateOf {
        pinnedHomeKeys.filter { it.startsWith(HomePinKey.ARTIST) }
            .map { it.removePrefix(HomePinKey.ARTIST) }
            .toSet()
    }

    fun updateProfile(name: String, avatarUri: Uri?) {
        userName = name
        userAvatarUri = avatarUri
        prefs.edit()
            .putString(PrefKeys.USER_NAME, name)
            .putString(PrefKeys.USER_AVATAR_URI, avatarUri?.toString())
            .apply()
    }

    fun updateBanner(bannerUri: Uri?) {
        userBannerUri = bannerUri
        prefs.edit().putString(PrefKeys.USER_BANNER_URI, bannerUri?.toString()).apply()
    }

    fun toggleHomeSection(section: HomeSectionType) {
        val updated = if (section in visibleHomeSections) {
            visibleHomeSections - section
        } else {
            visibleHomeSections + section
        }
        visibleHomeSections = updated
        prefs.edit().putString(PrefKeys.VISIBLE_HOME_SECTIONS, updated.encode()).apply()
    }

    fun applyHomeSections(updated: Set<HomeSectionType>) {
        visibleHomeSections = updated
        prefs.edit().putString(PrefKeys.VISIBLE_HOME_SECTIONS, updated.encode()).apply()
    }

    fun updateBlurEffects(enabled: Boolean) {
        blurEffectsEnabled = enabled
        putBoolean(PrefKeys.BLUR_EFFECTS, enabled)
    }

    fun updateCoverArtTheme(enabled: Boolean) {
        coverArtThemeEnabled = enabled
        putBoolean(PrefKeys.COVER_ART_THEME, enabled)
    }

    fun updateSleepFinishLastSong(enabled: Boolean) {
        sleepFinishLastSong = enabled
        putBoolean(SLEEP_FINISH_LAST_SONG_KEY, enabled)
    }

    fun updateMiniPlayerRootOnly(rootOnly: Boolean) {
        miniPlayerRootOnly = rootOnly
        putBoolean(PrefKeys.MINI_PLAYER_ROOT_ONLY, rootOnly)
    }

    fun updateMiniPlayerSwipe(enabled: Boolean) {
        miniPlayerSwipeEnabled = enabled
        putBoolean(PrefKeys.MINI_PLAYER_SWIPE, enabled)
    }

    fun updateNowPlayingCoverSwipeTrack(isTrackMode: Boolean) {
        nowPlayingCoverSwipeTrack = isTrackMode
        putBoolean(PrefKeys.COVER_SWIPE_TRACK, isTrackMode)
    }

    fun updateUsbBitPerfect(enabled: Boolean) {
        usbBitPerfectEnabled = enabled
        putBoolean(PrefKeys.USB_BIT_PERFECT, enabled)
    }

    fun updateLyricSettings(updated: LyricSettings) {
        lyricSettings = updated
        prefs.edit()
            .putFloat(PrefKeys.LYRIC_FONT_SIZE, updated.fontSizeSp)
            .putInt(PrefKeys.LYRIC_ALIGN, updated.alignment.ordinal)
            .putBoolean(PrefKeys.LYRIC_KEEP_SCREEN_ON, updated.keepScreenOn)
            .putBoolean(PrefKeys.LYRIC_SHOW_CONTROLS, updated.showPlaybackControls)
            .apply()
    }

    fun togglePinnedKeys(keys: List<String>) {
        if (keys.isEmpty()) return
        val allAlreadyPinned = keys.all { it in pinnedHomeKeys }
        val updated = if (allAlreadyPinned) pinnedHomeKeys - keys.toSet() else pinnedHomeKeys + keys
        pinnedHomeKeys = updated
        prefs.edit().putString(PrefKeys.PINNED_HOME_KEYS, updated.joinToString("|")).apply()
        context.showToast(
            if (allAlreadyPinned) R.string.toast_unpinned_from_home else R.string.toast_pinned_to_home
        )
    }

    /** Sinkronkan favorit yang diubah dari luar UI (mis. widget). */
    fun reloadFavoriteSongs() {
        favoriteSongIds = prefs.getString(PrefKeys.FAVORITE_SONG_IDS, null)
            ?.split(",")?.mapNotNull { it.toLongOrNull() }?.toSet()
            .orEmpty()
    }

    fun toggleFavoriteSong(songId: Long) {
        val isCurrentlyFavorite = songId in favoriteSongIds
        val updated = if (isCurrentlyFavorite) favoriteSongIds - songId else favoriteSongIds + songId
        favoriteSongIds = updated
        prefs.edit().putString(PrefKeys.FAVORITE_SONG_IDS, updated.joinToString(",")).apply()
        context.showToast(
            if (isCurrentlyFavorite) R.string.toast_removed_from_favorites else R.string.toast_added_to_favorites
        )
    }

    fun toggleFavoriteSongs(songIds: List<Long>) {
        if (songIds.isEmpty()) return
        val allAlreadyFavorite = songIds.all { it in favoriteSongIds }
        val updated = if (allAlreadyFavorite) favoriteSongIds - songIds.toSet() else favoriteSongIds + songIds
        favoriteSongIds = updated
        prefs.edit().putString(PrefKeys.FAVORITE_SONG_IDS, updated.joinToString(",")).apply()
        context.showToast(
            if (allAlreadyFavorite) R.string.toast_removed_from_favorites else R.string.toast_added_to_favorites
        )
    }

    fun restoreFromBackup(
        userName: String?,
        userAvatarUri: Uri? = null,
        userBannerUri: Uri? = null,
        blurEffectsEnabled: Boolean?,
        miniPlayerSwipeEnabled: Boolean?,
        nowPlayingCoverSwipeTrack: Boolean?,
        usbBitPerfectEnabled: Boolean?,
        visibleHomeSections: Set<HomeSectionType>?,
        lyricSettings: LyricSettings?,
        pinnedHomeKeys: Set<String>?,
        favoriteSongIds: Set<Long>?,
        coverArtThemeEnabled: Boolean? = null,
        sleepFinishLastSong: Boolean? = null,
        miniPlayerRootOnly: Boolean? = null,
        hiddenLibraryTabs: String? = null
    ) {
        hiddenLibraryTabs?.let { updateHiddenLibraryTabs(parseLibraryTabs(it)) }
        miniPlayerRootOnly?.let { updateMiniPlayerRootOnly(it) }
        val editor = prefs.edit()

        if (userName != null) {
            this.userName = userName
            editor.putString(PrefKeys.USER_NAME, userName)
        }
        if (userAvatarUri != null) {
            this.userAvatarUri = userAvatarUri
            editor.putString(PrefKeys.USER_AVATAR_URI, userAvatarUri.toString())
        }
        if (userBannerUri != null) {
            this.userBannerUri = userBannerUri
            editor.putString(PrefKeys.USER_BANNER_URI, userBannerUri.toString())
        }
        if (blurEffectsEnabled != null) {
            this.blurEffectsEnabled = blurEffectsEnabled
            editor.putBoolean(PrefKeys.BLUR_EFFECTS, blurEffectsEnabled)
        }
        if (miniPlayerSwipeEnabled != null) {
            this.miniPlayerSwipeEnabled = miniPlayerSwipeEnabled
            editor.putBoolean(PrefKeys.MINI_PLAYER_SWIPE, miniPlayerSwipeEnabled)
        }
        if (nowPlayingCoverSwipeTrack != null) {
            this.nowPlayingCoverSwipeTrack = nowPlayingCoverSwipeTrack
            editor.putBoolean(PrefKeys.COVER_SWIPE_TRACK, nowPlayingCoverSwipeTrack)
        }
        if (usbBitPerfectEnabled != null) {
            this.usbBitPerfectEnabled = usbBitPerfectEnabled
            editor.putBoolean(PrefKeys.USB_BIT_PERFECT, usbBitPerfectEnabled)
        }
        if (coverArtThemeEnabled != null) {
            this.coverArtThemeEnabled = coverArtThemeEnabled
            editor.putBoolean(PrefKeys.COVER_ART_THEME, coverArtThemeEnabled)
        }
        if (sleepFinishLastSong != null) {
            this.sleepFinishLastSong = sleepFinishLastSong
            editor.putBoolean(SLEEP_FINISH_LAST_SONG_KEY, sleepFinishLastSong)
        }
        if (visibleHomeSections != null) {
            this.visibleHomeSections = visibleHomeSections
            editor.putString(PrefKeys.VISIBLE_HOME_SECTIONS, visibleHomeSections.encode())
        }
        if (lyricSettings != null) {
            this.lyricSettings = lyricSettings
            editor.putFloat(PrefKeys.LYRIC_FONT_SIZE, lyricSettings.fontSizeSp)
            editor.putInt(PrefKeys.LYRIC_ALIGN, lyricSettings.alignment.ordinal)
            editor.putBoolean(PrefKeys.LYRIC_KEEP_SCREEN_ON, lyricSettings.keepScreenOn)
            editor.putBoolean(PrefKeys.LYRIC_SHOW_CONTROLS, lyricSettings.showPlaybackControls)
        }

        if (pinnedHomeKeys != null) {
            this.pinnedHomeKeys = pinnedHomeKeys
            editor.putString(PrefKeys.PINNED_HOME_KEYS, pinnedHomeKeys.joinToString("|"))
        }
        if (favoriteSongIds != null) {
            this.favoriteSongIds = favoriteSongIds
            editor.putString(PrefKeys.FAVORITE_SONG_IDS, favoriteSongIds.joinToString(","))
        }

        editor.apply()
    }

    private fun putBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }

    private fun loadVisibleHomeSections(): Set<HomeSectionType> =
        prefs.getString(PrefKeys.VISIBLE_HOME_SECTIONS, null)
            ?.split(",")
            ?.mapNotNull { name -> HomeSectionType.entries.find { it.name == name } }
            ?.toSet()
            ?: HomeSectionType.entries.toSet()

    private fun loadLyricSettings() = LyricSettings(
        fontSizeSp = prefs.getFloat(PrefKeys.LYRIC_FONT_SIZE, 24f),
        alignment = LyricAlignment.entries.getOrElse(
            prefs.getInt(PrefKeys.LYRIC_ALIGN, LyricAlignment.CENTER.ordinal)
        ) { LyricAlignment.CENTER },
        keepScreenOn = prefs.getBoolean(PrefKeys.LYRIC_KEEP_SCREEN_ON, true),
        showPlaybackControls = prefs.getBoolean(PrefKeys.LYRIC_SHOW_CONTROLS, true)
    )

    private fun Set<HomeSectionType>.encode() = joinToString(",") { it.name }

    private fun Set<String>.idsWithPrefix(prefix: String): Set<Long> =
        filter { it.startsWith(prefix) }.mapNotNull { it.removePrefix(prefix).toLongOrNull() }.toSet()
}

private const val LEGACY_KEEP_PLAYING_ON_CLOSE = "keep_playing_on_close"
private const val SLEEP_FINISH_LAST_SONG_KEY = "sleep_finish_last_song"

@Composable
fun rememberAppSettings(): AppSettings {
    val context = LocalContext.current
    val settings = remember {
        AppSettings(
            context = context,
            prefs = context.getSharedPreferences(PrefKeys.FILE, Context.MODE_PRIVATE),
            defaultUserName = context.getString(R.string.default_user_name)
        )
    }
    DisposableEffect(settings) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == PrefKeys.FAVORITE_SONG_IDS) {
                settings.reloadFavoriteSongs()
                MusicCircleWidgetProvider.updateAll(context)
            }
        }
        settings.prefs.registerOnSharedPreferenceChangeListener(listener)
        // Widget bisa mengubah favorit sebelum listener terpasang
        settings.reloadFavoriteSongs()
        onDispose { settings.prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return settings
}
