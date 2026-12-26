package adnsson.musicplayer.data.lyrics

import adnsson.musicplayer.data.audio.TagKeys
import adnsson.musicplayer.data.audio.SongTagReader
import adnsson.musicplayer.model.Song
import android.content.Context
import android.media.MediaMetadataRetriever
import java.io.File
import java.util.Locale

data class LyricWord(
    val startMs: Long,
    val text: String
)

data class LyricLine(
    val timestampMs: Long?,
    val text: String,
    val words: List<LyricWord> = emptyList()
)

private val LRC_TIME_TAG = Regex("""\[\d{1,3}:\d{2}""")

internal class LyricsLoader(private val context: Context) {

    fun loadParsedLyrics(song: Song): List<LyricLine> {
        val rawLyrics = findRawLyrics(song)
        return if (rawLyrics.isNullOrBlank()) {
            emptyList()
        } else {
            parseLrcOrPlainText(rawLyrics)
        }
    }

    private fun findRawLyrics(song: Song): String? {
        try {
            if (song.filePath.isNotBlank()) {
                val audioFile = File(song.filePath)
                val parent = audioFile.parentFile
                if (parent != null) {
                    val lrcFile = File(parent, "${audioFile.nameWithoutExtension}.lrc")
                    if (lrcFile.exists() && lrcFile.length() in 1..512_000L) {
                        return lrcFile.readText(Charsets.UTF_8)
                    }
                }

                if (audioFile.exists()) {
                    // Pakai pembaca tag yang sama dengan tag editor, supaya isinya selalu sama.
                    val embedded = SongTagReader.read(audioFile)?.entries.orEmpty()
                        .filter { it.key == TagKeys.LYRICS || it.key == "SYNCEDLYRICS" }
                        .map { it.value }
                        .filter { it.isNotBlank() }
                    val best = embedded.firstOrNull { LRC_TIME_TAG.containsMatchIn(it) }
                        ?: embedded.firstOrNull()
                    if (best != null) return best
                }
            }

            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, song.uri)
                val fallback = retriever.extractMetadata(1000)
                if (!fallback.isNullOrBlank()) return fallback
            } finally {
                try {
                    retriever.release()
                } catch (e: Exception) {
                    android.util.Log.w("MusicPlayer.LyricsLoader", "Handled exception", e)
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("MusicPlayer.LyricsLoader", "Handled exception", e)
        }
        return null
    }

    private fun parseTimeTagToMs(hoursStr: String, minStr: String, secStr: String, fracStr: String): Long {
        val hours = hoursStr.toLongOrNull() ?: 0L
        val min = minStr.toLongOrNull() ?: 0L
        val sec = secStr.toLongOrNull() ?: 0L
        val msPart = when (fracStr.length) {
            1 -> (fracStr.toLongOrNull() ?: 0L) * 100
            2 -> (fracStr.toLongOrNull() ?: 0L) * 10
            3 -> fracStr.toLongOrNull() ?: 0L
            else -> 0L
        }
        return (hours * 3_600_000L) + (min * 60_000L) + (sec * 1000L) + msPart
    }

    private fun parseWordByWordSegments(bodyWithoutBrackets: String, lineStartMs: Long): List<LyricWord> {
        val inlineWordRegex = Regex("""<\s*(?:(\d{1,2}):)?(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?\s*>""")
        val matches = inlineWordRegex.findAll(bodyWithoutBrackets).toList()
        if (matches.isEmpty()) return emptyList()

        val words = mutableListOf<LyricWord>()

        val prefixText = bodyWithoutBrackets.substring(0, matches.first().range.first)
        if (prefixText.isNotEmpty()) {
            words.add(LyricWord(startMs = lineStartMs, text = prefixText))
        }

        for (i in matches.indices) {
            val match = matches[i]
            val wordStartMs = parseTimeTagToMs(
                match.groupValues[1],
                match.groupValues[2],
                match.groupValues[3],
                match.groupValues[4]
            )
            val textStart = match.range.last + 1
            val textEnd = if (i + 1 < matches.size) matches[i + 1].range.first else bodyWithoutBrackets.length
            if (textEnd > textStart) {
                val segment = bodyWithoutBrackets.substring(textStart, textEnd)
                if (segment.isNotEmpty()) {
                    words.add(LyricWord(startMs = wordStartMs, text = segment))
                }
            }
        }

        return words.mapIndexed { idx, w ->
            if (idx == 0) {
                w.copy(text = w.text.replace(VOICE_TAG_PREFIX_REGEX, ""))
            } else {
                w
            }
        }.filter { it.text.isNotEmpty() }
    }

    fun parseRawLyrics(raw: String): List<LyricLine> = parseLrcOrPlainText(raw)

    private fun parseLrcOrPlainText(raw: String): List<LyricLine> {
        val bracketTimeRegex = Regex("""\[\s*(?:(\d{1,2}):)?(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?\s*]""")
        val inlineWordTimeRegex = Regex("""<\s*(?:\d{1,2}:)?\d{1,2}:\d{2}(?:[.:]\d{1,3})?\s*>""")
        // Tangkap metadata tag LRC apa pun seperti [ti:...], [ar:...], [al:...], [offset:...], [by:...], [length:...], [v1:...], dll.
        val metadataTagRegex = Regex("""^\s*\[[a-zA-Z0-9_-]{1,20}:.*]\s*$""")
        // Tangkap tag [xx:...] atau [v1] yang terselip di awal/dalam baris lirik
        val inlineMetaTagRegex = Regex("""\[[a-zA-Z0-9_-]{1,20}:[^]]*]""")
        val result = mutableListOf<LyricLine>()

        raw.lines().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || metadataTagRegex.matches(line)) return@forEach

            val matches = bracketTimeRegex.findAll(line).toList()
            val bodyWithoutBrackets = line
                .replace(bracketTimeRegex, "")
                .replace(inlineMetaTagRegex, "")
                .replace(VOICE_TAG_PREFIX_REGEX, "")
            val cleanText = bodyWithoutBrackets
                .replace(inlineWordTimeRegex, "")
                .replace(VOICE_TAG_PREFIX_REGEX, "")
                .trim()

            if (cleanText.isEmpty()) return@forEach

            if (matches.isNotEmpty()) {
                matches.forEach { m ->
                    val totalMs = parseTimeTagToMs(
                        m.groupValues[1],
                        m.groupValues[2],
                        m.groupValues[3],
                        m.groupValues[4]
                    )
                    val parsedWords = parseWordByWordSegments(bodyWithoutBrackets, totalMs)
                    result.add(
                        LyricLine(
                            timestampMs = totalMs,
                            text = cleanText,
                            words = parsedWords
                        )
                    )
                }
            } else {
                result.add(LyricLine(null, cleanText, emptyList()))
            }
        }

        return if (result.any { it.timestampMs != null }) {
            result.sortedBy { it.timestampMs ?: Long.MAX_VALUE }
        } else {
            result
        }
    }

    companion object {
        // Membersihkan prefix vokalis seperti "v1:", "V2 :", "[v1]", "[bg:]" di awal baris/kata pertama
        private val VOICE_TAG_PREFIX_REGEX = Regex("""^\s*(?:\[v\d+]|[vV]\d+\s*:)\s*""")
    }
}
