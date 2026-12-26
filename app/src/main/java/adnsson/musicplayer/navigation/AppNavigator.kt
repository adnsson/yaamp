package adnsson.musicplayer.navigation

import adnsson.musicplayer.model.CategoryBucket
import adnsson.musicplayer.data.prefs.ViewPreferences
import adnsson.musicplayer.model.AlbumGroup
import adnsson.musicplayer.model.ArtistGroup
import adnsson.musicplayer.model.FolderGroup
import adnsson.musicplayer.model.HomeSongCollection
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.SearchFilter
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.screens.settings.SettingsCategory
import androidx.compose.runtime.*

/**
 * State pencarian (tab Search). Filter kategori diingat antar sesi; teks pencarian tidak, karena
 * pencarian lama yang muncul sendiri saat aplikasi dibuka akan membingungkan.
 */
@Stable
class SearchState(private val viewPrefs: ViewPreferences? = null) {
    var isOpen by mutableStateOf(false)
    var query by mutableStateOf("")
    var focusRequest by mutableIntStateOf(0)

    private var filterState by mutableStateOf(
        viewPrefs?.getEnum(KEY_FILTER, SearchFilter.ALL, SearchFilter.entries.toTypedArray()) ?: SearchFilter.ALL
    )

    var filter: SearchFilter
        get() = filterState
        set(value) {
            if (filterState != value) {
                filterState = value
                viewPrefs?.putEnum(KEY_FILTER, value)
            }
        }

    val isActive: Boolean get() = isOpen || query.isNotEmpty()

    /** Menutup pencarian. Filter kategori sengaja dipertahankan sebagai pilihan terakhir. */
    fun reset() {
        isOpen = false
        query = ""
    }

    private companion object {
        const val KEY_FILTER = "search_filter"
    }
}

@Stable
class AppNavigator(viewPrefs: ViewPreferences? = null) {

    var activeHomeCollection by mutableStateOf<HomeSongCollection?>(null)
    var selectedSongDetail by mutableStateOf<Song?>(null)
    var selectedArtist by mutableStateOf<ArtistGroup?>(null)
    var selectedAlbum by mutableStateOf<AlbumGroup?>(null)
    var selectedFolder by mutableStateOf<FolderGroup?>(null)
    var selectedCategory by mutableStateOf<CategoryBucket?>(null)
    var selectedPlaylistId by mutableStateOf<Long?>(null)

    var showPinnedOverlay by mutableStateOf(false)
    var showFavoriteOverlay by mutableStateOf(false)
    var showAllTopArtistsOverlay by mutableStateOf(false)
    var showAllTopAlbumsOverlay by mutableStateOf(false)

    /** True saat layar Artist ditumpuk di atas layar Album (agar tombol Back menutup Artist dulu). */
    var artistOnTopOfAlbum by mutableStateOf(false)

    var showSettingsModal by mutableStateOf(false)
    var showNowPlaying by mutableStateOf(false)
    var showStandaloneEqualizer by mutableStateOf(false)
    var showListeningStatsOverlay by mutableStateOf(false)
    /** True bila tab Library dibuka dari kartu statistik; Back akan kembali ke layar statistik. */
    var returnToStatsOnBack by mutableStateOf(false)
    var libraryPageBeforeStats: Int? by mutableStateOf(null)
    var isMiniPlayerDismissed by mutableStateOf(false)

    var initialSettingsCategory by mutableStateOf<SettingsCategory?>(null)
    var returnToNowPlayingAfterSettings by mutableStateOf(false)
    var returnToNowPlayingOnLyrics by mutableStateOf(false)
    var openNowPlayingOnLyrics by mutableStateOf(false)

    /** true selama layar lirik dibuka langsung dari Home, sehingga Back kembali ke Home. */
    var lyricsOpenedFromHome by mutableStateOf(false)

    var homeCollapseProgress by mutableFloatStateOf(0f)
    var isHomeEditMode by mutableStateOf(false)
    var homeEditSaveSignal by mutableIntStateOf(0)
    var showEditProfileOverlay by mutableStateOf(false)

    val search = SearchState(viewPrefs)
    var newPlaylistForSongs by mutableStateOf<PlaylistEntity?>(null)

    val hasDetailOverlay: Boolean
        get() = activeHomeCollection != null ||
            selectedSongDetail != null ||
            selectedAlbum != null ||
            selectedArtist != null ||
            selectedFolder != null ||
            selectedCategory != null ||
            selectedPlaylistId != null ||
            showPinnedOverlay ||
            showFavoriteOverlay ||
            showAllTopArtistsOverlay ||
            showAllTopAlbumsOverlay

    val hasOverlayOnTop: Boolean
        get() = showNowPlaying || showSettingsModal || showStandaloneEqualizer || showListeningStatsOverlay || hasDetailOverlay

    val isOnMainTabs: Boolean
        get() = !showSettingsModal && !showStandaloneEqualizer && !showListeningStatsOverlay && !hasDetailOverlay

    fun openNowPlaying() {
        isMiniPlayerDismissed = false
        showNowPlaying = true
    }

    fun openSettings(category: SettingsCategory?, returnToLyrics: Boolean) {
        initialSettingsCategory = category
        returnToNowPlayingOnLyrics = returnToLyrics
        showSettingsModal = true
    }

    fun closeSettingsModal() {
        showSettingsModal = false
        initialSettingsCategory = null
        returnToNowPlayingOnLyrics = false
        if (returnToNowPlayingAfterSettings) {
            returnToNowPlayingAfterSettings = false
            showNowPlaying = true
        }
    }

    fun closeLibraryDetails() {
        selectedSongDetail = null
        selectedAlbum = null
        selectedArtist = null
        selectedFolder = null
        selectedCategory = null
    }

    fun dismissTopLayer(): Boolean {
        when {
            showStandaloneEqualizer -> showStandaloneEqualizer = false
            showSettingsModal -> closeSettingsModal()
            showNowPlaying -> showNowPlaying = false
            selectedSongDetail != null -> selectedSongDetail = null
            activeHomeCollection != null -> activeHomeCollection = null
            artistOnTopOfAlbum && selectedArtist != null -> selectedArtist = null
            selectedAlbum != null -> selectedAlbum = null
            selectedArtist != null -> selectedArtist = null
            selectedFolder != null -> selectedFolder = null
            selectedCategory != null -> selectedCategory = null
            selectedPlaylistId != null -> selectedPlaylistId = null
            showPinnedOverlay -> showPinnedOverlay = false
            showFavoriteOverlay -> showFavoriteOverlay = false
            showAllTopArtistsOverlay -> showAllTopArtistsOverlay = false
            showAllTopAlbumsOverlay -> showAllTopAlbumsOverlay = false
            showListeningStatsOverlay -> showListeningStatsOverlay = false
            isHomeEditMode -> isHomeEditMode = false
            search.isActive -> search.reset()
            else -> return false
        }
        return true
    }
}
