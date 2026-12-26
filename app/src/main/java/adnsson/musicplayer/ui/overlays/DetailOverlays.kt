package adnsson.musicplayer.ui.overlays

import adnsson.musicplayer.state.AppController
import adnsson.musicplayer.state.AppData
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex

@Composable
internal fun <T : Any> rememberLastNonNull(value: T?): T? {
    val last = remember { mutableStateOf<T?>(null) }
    if (value != null) {
        last.value = value
    }
    return value ?: last.value
}

@Composable
fun DetailOverlays(app: AppController, data: AppData) {
    NewPlaylistSongPicker(app, data)
    HomeCollectionOverlay(app, data)
    ListeningStatsOverlayHost(app, data)
    PinnedAndFavoriteOverlays(app, data)
    TopListsOverlayHost(app, data)

    Box(modifier = Modifier.fillMaxSize().zIndex(25f)) {
        ArtistOverlay(app, data)
        AlbumOverlay(app, data)
    }

    FolderOverlay(app, data)
    CategoryOverlay(app, data)
    PlaylistOverlay(app, data)
}

/** Settings, Equalizer standalone, dan SongDetail dirender di atas PlayerOverlays agar bisa dibuka di atas Now Playing/Lyric/Queue. */
