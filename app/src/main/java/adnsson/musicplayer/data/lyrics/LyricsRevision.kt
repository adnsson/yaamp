package adnsson.musicplayer.data.lyrics

import androidx.compose.runtime.mutableIntStateOf

/** Naik setiap lirik di file ditulis ulang, supaya layar yang sedang terbuka memuat ulang liriknya. */
object LyricsRevision {
    private val state = mutableIntStateOf(0)
    val value: Int get() = state.intValue

    fun bump() {
        state.intValue++
    }
}
