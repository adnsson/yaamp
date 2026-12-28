package adnsson.musicplayer.ui.components.lyrics

import adnsson.musicplayer.data.lyrics.LyricLine
import adnsson.musicplayer.data.lyrics.LyricsLoader
import adnsson.musicplayer.data.lyrics.OnlineLyricsRepository
import adnsson.musicplayer.model.Song
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class ProviderFetchState { IDLE, LOADING, FOUND, EMPTY }

internal data class LyricCandidate(
    val provider: OnlineLyricsRepository.Provider,
    val raw: String,
    val parsedLines: List<LyricLine>
) {
    val isSynced: Boolean get() = parsedLines.any { it.timestampMs != null }
}

private val LYRIC_PROVIDER_PRIORITY = listOf(
    "LRCLIB",
    "APPLE_MUSIC",
    "LYRICS_PLUS",
    "ZARZ_LRC",
    "LRC_RED"
)

private fun providerPriorityRank(provider: OnlineLyricsRepository.Provider): Int {
    val norm = provider.name
        .uppercase(Locale.ROOT)
        .replace(Regex("[^A-Z0-9]+"), "_")
        .trim('_')
    val idx = LYRIC_PROVIDER_PRIORITY.indexOfFirst { key ->
        norm == key || norm.contains(key) || provider.label.uppercase(Locale.ROOT).contains(key.replace('_', ' '))
    }
    return if (idx >= 0) idx else LYRIC_PROVIDER_PRIORITY.size
}

@Stable
internal class LyricsSearchState(
    val song: Song,
    private val loader: LyricsLoader,
    private val scope: CoroutineScope
) {
    val providers = OnlineLyricsRepository.Provider.entries.sortedBy { providerPriorityRank(it) }
    var isScanning by mutableStateOf(false)
        private set
    var activeProvider by mutableStateOf<OnlineLyricsRepository.Provider?>(null)
        private set
    var states by mutableStateOf<Map<OnlineLyricsRepository.Provider, ProviderFetchState>>(emptyMap())
        private set
    var candidates by mutableStateOf<Map<OnlineLyricsRepository.Provider, LyricCandidate>>(emptyMap())
        private set

    fun reset() {
        if (isScanning) return
        states = emptyMap()
        candidates = emptyMap()
    }

    fun search(forceRefresh: Boolean = false) {
        if (isScanning) return
        scope.launch {
            isScanning = true
            val repo = OnlineLyricsRepository()
            val nextStates: MutableMap<OnlineLyricsRepository.Provider, ProviderFetchState> =
                if (forceRefresh) {
                    providers.associateWith { ProviderFetchState.LOADING }.toMutableMap()
                } else {
                    providers.associateWith { p ->
                        states[p] ?: ProviderFetchState.LOADING
                    }.toMutableMap()
                }
            states = nextStates.toMap()

            for (provider in providers) {
                val cached = candidates[provider]
                if (!forceRefresh && cached != null) {
                    nextStates[provider] = ProviderFetchState.FOUND
                    states = nextStates.toMap()
                    continue
                }
                activeProvider = provider
                nextStates[provider] = ProviderFetchState.LOADING
                states = nextStates.toMap()

                val raw = withContext(Dispatchers.IO) {
                    runCatching { repo.fetch(song, provider) }.getOrNull()
                }
                val parsed = if (!raw.isNullOrBlank()) {
                    withContext(Dispatchers.Default) { loader.parseRawLyrics(raw) }
                } else {
                    emptyList()
                }

                if (!raw.isNullOrBlank() && parsed.isNotEmpty()) {
                    val updated = candidates.toMutableMap()
                    updated[provider] = LyricCandidate(
                        provider = provider,
                        raw = raw.replace("\r\n", "\n").replace("\u0000", ""),
                        parsedLines = parsed
                    )
                    candidates = updated
                    nextStates[provider] = ProviderFetchState.FOUND
                } else {
                    nextStates[provider] = ProviderFetchState.EMPTY
                }
                states = nextStates.toMap()
            }
            activeProvider = null
            isScanning = false
        }
    }
}

@Composable
internal fun rememberLyricsSearchState(song: Song): LyricsSearchState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(song.id, song.title, song.artist) {
        LyricsSearchState(song, LyricsLoader(context), scope)
    }
}
