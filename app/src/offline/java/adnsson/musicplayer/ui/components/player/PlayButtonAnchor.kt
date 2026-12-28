package adnsson.musicplayer.ui.components.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue

/** Jarak pusat tombol play Now Playing dari tepi bawah layar, dipakai juga oleh layar lirik. */
internal object PlayButtonAnchor {
    var bottomPx by mutableFloatStateOf(0f)
}
