package adnsson.musicplayer.player.audio

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Metadata
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.id3.InternalFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import kotlin.math.pow

/**
 * ReplayGain lewat volume player. Hanya bisa mengecilkan (maksimal 0 dB), jadi tidak pernah clipping.
 * Sampel audio tidak diubah; jalur USB bit-perfect tidak memakainya.
 */
object ReplayGain {
    private const val PREFS_NAME = "replay_gain"
    const val KEY_ENABLED = "enabled"
    const val KEY_ALBUM_MODE = "album_mode"

    /** R128 memakai acuan -23 LUFS, ReplayGain 2.0 memakai -18 LUFS. */
    private const val R128_OFFSET_DB = 5f

    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Volume player (0..1) untuk track terpilih; 1 bila tidak ada tag. */
    @OptIn(UnstableApi::class)
    fun volumeFor(tracks: Tracks, albumMode: Boolean): Float {
        val tags = HashMap<String, String>()
        tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }.forEach { group ->
            for (i in 0 until group.length) {
                if (group.isTrackSelected(i)) group.getTrackFormat(i).metadata?.let { readInto(it, tags) }
            }
        }
        val track = tags.decibels("REPLAYGAIN_TRACK_GAIN") ?: tags.r128("R128_TRACK_GAIN")
        val album = tags.decibels("REPLAYGAIN_ALBUM_GAIN") ?: tags.r128("R128_ALBUM_GAIN")
        val gainDb = (if (albumMode) album ?: track else track ?: album) ?: return 1f
        return 10f.pow(gainDb / 20f).coerceIn(0f, 1f)
    }

    @OptIn(UnstableApi::class)
    private fun readInto(metadata: Metadata, tags: MutableMap<String, String>) {
        for (i in 0 until metadata.length()) {
            when (val entry = metadata.get(i)) {
                // MP3 (TXXX)
                is TextInformationFrame -> {
                    val key = entry.description ?: continue
                    val value = entry.values.firstOrNull() ?: continue
                    tags[key.uppercase()] = value
                }
                // M4A (freeform)
                is InternalFrame -> tags[entry.description.uppercase()] = entry.text
                // FLAC/Ogg/Opus: VorbisComment tercetak sebagai "VC: KEY=value".
                else -> {
                    val text = entry.toString()
                    if (text.startsWith("VC: ")) {
                        tags[text.substring(4).substringBefore('=').uppercase()] = text.substringAfter('=')
                    }
                }
            }
        }
    }

    private fun Map<String, String>.decibels(key: String): Float? =
        get(key)?.trim()?.replace(',', '.')?.removeSuffix("dB")?.removeSuffix("DB")?.trim()?.toFloatOrNull()

    private fun Map<String, String>.r128(key: String): Float? =
        get(key)?.trim()?.toIntOrNull()?.let { it / 256f + R128_OFFSET_DB }
}
