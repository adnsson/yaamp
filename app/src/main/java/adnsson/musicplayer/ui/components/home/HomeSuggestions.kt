package adnsson.musicplayer.ui.components.home

import adnsson.musicplayer.model.Song
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class HomeSuggestions(
    val batch: State<Triple<Int, List<BentoSlot>, List<Song>>>,
    val pattern: List<BentoSlot>,
    val refreshRotation: State<Float>,
    val refresh: () -> Unit
)

@Composable
internal fun rememberHomeSuggestions(songs: List<Song>): HomeSuggestions {
    var refreshSeed by remember { mutableIntStateOf(0) }
    var refreshSpin by remember { mutableFloatStateOf(0f) }
    val refreshRotation = animateFloatAsState(
        targetValue = refreshSpin,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "suggestions_refresh_spin"
    )

    val activePattern = remember(refreshSeed) {
        BENTO_5X5_PATTERNS[refreshSeed % BENTO_5X5_PATTERNS.size]
    }

    val suggestionsState = produceState(
        initialValue = Triple(0, activePattern, emptyList<Song>()),
        songs.size,
        refreshSeed,
        activePattern
    ) {
        val nextSongs = if (songs.isEmpty()) {
            emptyList()
        } else {
            withContext(Dispatchers.Default) {
                songs.shuffled().take(activePattern.size)
            }
        }
        value = Triple(refreshSeed, activePattern, nextSongs)
    }

    return HomeSuggestions(
        batch = suggestionsState,
        pattern = activePattern,
        refreshRotation = refreshRotation,
        refresh = {
            refreshSpin += 360f
            refreshSeed++
        }
    )
}
