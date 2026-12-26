package adnsson.musicplayer.state

import adnsson.musicplayer.model.Song
import adnsson.musicplayer.player.audio.BitPerfectStatus
import adnsson.musicplayer.player.audio.EqualizerUiState
import adnsson.musicplayer.player.PlayerController
import androidx.compose.runtime.*

@Immutable
class PlaybackSnapshot(
    val currentSong: Song?,
    val isPlaying: Boolean,
    val durationMs: Long,
    val queue: List<Song>,
    val isShuffle: Boolean,
    val repeatMode: Int,
    val sleepRemainingMs: Long?,
    val bitPerfectStatus: BitPerfectStatus,
    val eqState: EqualizerUiState
)

@Composable
fun rememberPlaybackSnapshot(player: PlayerController): PlaybackSnapshot {
    val currentSong by player.currentSong.collectAsState()
    val isPlaying by player.isPlaying.collectAsState()
    val durationMs by player.durationMs.collectAsState()
    val queue by player.queue.collectAsState()
    val isShuffle by player.isShuffleEnabled.collectAsState()
    val repeatMode by player.repeatMode.collectAsState()
    val sleepRemaining by player.sleepTimerRemainingMs.collectAsState()
    val bitPerfectStatus by player.bitPerfectStatus.collectAsState()
    val eqState by player.equalizerState.collectAsState()
    return PlaybackSnapshot(
        currentSong = currentSong,
        isPlaying = isPlaying,
        durationMs = durationMs,
        queue = queue,
        isShuffle = isShuffle,
        repeatMode = repeatMode,
        sleepRemainingMs = sleepRemaining,
        bitPerfectStatus = bitPerfectStatus,
        eqState = eqState
    )
}
