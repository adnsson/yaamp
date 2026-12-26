package adnsson.musicplayer.model

import adnsson.musicplayer.data.audio.AudioQualityHeuristics
import adnsson.musicplayer.data.audio.AudioQualityIndex
import adnsson.musicplayer.data.audio.AudioQualityTier
import java.util.Locale

/** Filter tab Lagu: pilihan dalam satu kelompok digabung (atau), antar kelompok disaring (dan). */
data class SongFilter(
    val qualities: Set<AudioQualityTier> = emptySet(),
    val formats: Set<String> = emptySet()
) {
    val isActive: Boolean get() = qualities.isNotEmpty() || formats.isNotEmpty()

    fun matches(song: Song): Boolean =
        (qualities.isEmpty() || AudioQualityIndex.tierFor(song) in qualities) &&
            (formats.isEmpty() || formatOf(song) in formats)

    companion object {
        fun formatOf(song: Song): String =
            AudioQualityHeuristics.extensionOf(song).uppercase(Locale.ROOT)
    }
}
