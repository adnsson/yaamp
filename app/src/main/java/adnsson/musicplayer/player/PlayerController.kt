package adnsson.musicplayer.player

import adnsson.musicplayer.player.audio.BitPerfectStatus
import adnsson.musicplayer.player.audio.EqualizerUiState
import adnsson.musicplayer.player.audio.UsbAudioEngineState

import adnsson.musicplayer.data.playlist.PlaylistDao
import adnsson.musicplayer.model.PlaylistEntity
import adnsson.musicplayer.model.Song
import android.content.ComponentName
import android.content.Context
import android.media.AudioFormat
import android.os.Bundle
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.session.MediaController
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.Futures
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class PlayerController(
    context: Context,
    private val playlistDao: PlaylistDao
) {
    companion object {
        internal const val KEY_SONG_ID = "last_played_song_id"
        internal const val KEY_QUEUE_IDS = "last_queue_ids"
        internal const val KEY_POSITION_MS = "last_position_ms"
        internal const val KEY_SHUFFLE = "last_shuffle_enabled"
        internal const val KEY_REPEAT_MODE = "last_repeat_mode"
        internal const val KEY_ORIGINAL_QUEUE_IDS = "last_original_queue_ids"

        const val ACTION_SET_BIT_PERFECT = "adnsson.musicplayer.ACTION_SET_BIT_PERFECT"
        const val EXTRA_ENABLED = "enabled"
        const val ACTION_GET_AUDIO_SESSION_ID = "adnsson.musicplayer.ACTION_GET_AUDIO_SESSION_ID"
        const val EXTRA_AUDIO_SESSION_ID = "audio_session_id"
        const val ACTION_SET_DAC_VOLUME = "adnsson.musicplayer.ACTION_SET_DAC_VOLUME"
        const val EXTRA_VOLUME_PERCENT = "volume_percent"
        const val ACTION_SET_SLEEP_TIMER = "adnsson.musicplayer.ACTION_SET_SLEEP_TIMER"
        const val ACTION_GET_SLEEP_TIMER = "adnsson.musicplayer.ACTION_GET_SLEEP_TIMER"
        const val EXTRA_SLEEP_MINUTES = "sleep_minutes"
        /** Boolean: bila true, saat timer habis lagu yang sedang diputar diselesaikan dulu baru dijeda. */
        const val EXTRA_SLEEP_FINISH_SONG = "sleep_finish_song"
        const val EXTRA_SLEEP_REMAINING_MS = "sleep_remaining_ms"

        private const val SEEK_HOLD_MAX_MS = 600L
        private const val SEEK_DEBOUNCE_MS = 60L
        private const val STALE_SEEK_CALLBACK_MS = 1500L

        /** Jeda minimum antar penyimpanan progres saat lagu berjalan (event seperti pause/ganti lagu tetap langsung). */
        private const val PROGRESS_PERSIST_INTERVAL_MS = 10_000L

        /** Interval tracker: 250 ms saat memutar dengan UI terlihat, 1 detik selain itu. */
        private const val TRACKER_ACTIVE_MS = 250L
        private const val TRACKER_IDLE_MS = 1_000L
    }

    val equalizerManager = MusicPlaybackService.getEqualizerManager(context)
    val equalizerState: StateFlow<EqualizerUiState> = equalizerManager.state

    private val _bitPerfectPref = MutableStateFlow(false)
    private val _bitPerfectStatus = MutableStateFlow(BitPerfectStatus())
    val bitPerfectStatus: StateFlow<BitPerfectStatus> = _bitPerfectStatus.asStateFlow()

    private var lastSampleRateHz = 44100
    private var lastPcmEncoding = AudioFormat.ENCODING_PCM_16BIT

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var mediaController: MediaController? = null

    private val _currentSong = MutableStateFlow<Song?>(null)
    val currentSong: StateFlow<Song?> = _currentSong.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentPositionMs = MutableStateFlow(0L)
    val currentPositionMs: StateFlow<Long> = _currentPositionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _queue = MutableStateFlow<List<Song>>(emptyList())
    val queue: StateFlow<List<Song>> = _queue.asStateFlow()

    private val _isShuffleEnabled = MutableStateFlow(false)
    val isShuffleEnabled: StateFlow<Boolean> = _isShuffleEnabled.asStateFlow()

    private val _repeatMode = MutableStateFlow(Player.REPEAT_MODE_OFF)
    val repeatMode: StateFlow<Int> = _repeatMode.asStateFlow()

    private val _sleepTimerRemainingMs = MutableStateFlow<Long?>(null)
    val sleepTimerRemainingMs: StateFlow<Long?> = _sleepTimerRemainingMs.asStateFlow()

    private val sessionPrefs = context.getSharedPreferences("player_last_session", Context.MODE_PRIVATE)
    private var pendingSongsMap: Map<Long, Song>? = null
    private var activePlaylistId: Long? = null
    private var sleepTimerJob: Job? = null

    private var pendingSeekTargetMs: Long? = null
    private var pendingSeekTimestampMs: Long = 0L
    private var lastAcceptedPosMs: Long = 0L
    private var seekDispatchJob: Job? = null

    // Status yang dipakai listener/tracker: dideklarasikan sebelum blok init agar sudah terinisialisasi
    // bila callback controller berjalan segera.
    private var lastPersistElapsedMs = 0L
    private var lastPersistedQueue: List<Song>? = null
    private var originalQueueOrder: List<Song>? = null
    @Volatile
    private var isUiActive = true
    private val trackerWake = Channel<Unit>(Channel.CONFLATED)

    init {
        val appContext = context.applicationContext
        val playerPrefs = appContext.getSharedPreferences("player_settings", Context.MODE_PRIVATE)
        _bitPerfectPref.value = playerPrefs.getBoolean("usb_bit_perfect", true)

        scope.launch {
            combine(
                _bitPerfectPref,
                UsbAudioEngineState.dac,
                UsbAudioEngineState.usbPathActive,
                UsbAudioEngineState.nativeActive,
                UsbAudioEngineState.blockReason
            ) { _, _, _, _, _ -> Unit }.collect { refreshBitPerfectStatus() }
        }

        val sessionToken = SessionToken(appContext, ComponentName(appContext, MusicPlaybackService::class.java))
        val controllerFuture = MediaController.Builder(appContext, sessionToken)
            .setListener(object : MediaController.Listener {
                override fun onCustomCommand(
                    controller: MediaController,
                    command: SessionCommand,
                    args: Bundle
                ): ListenableFuture<SessionResult> {
                    // Tombol mode di media QS meminta acak/batal acak antrean.
                    if (command.customAction != MusicPlaybackService.ACTION_TOGGLE_SHUFFLE) {
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
                    }
                    toggleShuffleInQueue()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            })
            .buildAsync()
        controllerFuture.addListener({
            val connected = try {
                controllerFuture.get()
            } catch (e: Exception) {
                android.util.Log.w("MusicPlayer.PlayerController", "Handled exception", e)
                // Service gagal dimulai/ditolak: aplikasi tetap berjalan tanpa kontrol pemutaran.
                return@addListener
            }
            mediaController = connected.apply {
                addListener(object : Player.Listener {
                    override fun onRepeatModeChanged(repeatMode: Int) {
                        // Mode ulang bisa diubah dari notifikasi, Bluetooth, atau Android Auto.
                        if (_repeatMode.value != repeatMode) {
                            _repeatMode.value = repeatMode
                            saveLastSessionState()
                        }
                    }

                    override fun onShuffleModeEnabledChanged(enabled: Boolean) {
                        // Shuffle aplikasi ini dilakukan dengan menyusun ulang antrean (mode shuffle player selalu mati).
                        // Permintaan shuffle dari luar diterjemahkan ke shuffle antrean, lalu mode player dikembalikan.
                        if (enabled) {
                            connected.shuffleModeEnabled = false
                            if (!_isShuffleEnabled.value) toggleShuffleInQueue()
                        }
                    }

                    override fun onIsPlayingChanged(playing: Boolean) {
                        _isPlaying.value = playing
                        kickTracker()
                        if (!playing) {
                            persistProgress()
                        }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY && pendingSeekTargetMs != null) {
                            val elapsed = SystemClock.elapsedRealtime() - pendingSeekTimestampMs
                            if (elapsed >= 120L) {
                                val actual = currentPosition.coerceAtLeast(0L)
                                pendingSeekTargetMs = null
                                lastAcceptedPosMs = actual
                                _currentPositionMs.value = actual
                            }
                        }
                    }

                    override fun onPositionDiscontinuity(
                        oldPosition: Player.PositionInfo,
                        newPosition: Player.PositionInfo,
                        reason: Int
                    ) {
                        if (reason == Player.DISCONTINUITY_REASON_SEEK ||
                            reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT
                        ) {
                            val newPos = newPosition.positionMs.coerceAtLeast(0L)
                            val target = pendingSeekTargetMs
                            // Callback basi dari seek sebelumnya yang tiba setelah tap baru: abaikan
                            if (target != null && kotlin.math.abs(newPos - target) > STALE_SEEK_CALLBACK_MS) {
                                return
                            }
                            pendingSeekTargetMs = null
                            lastAcceptedPosMs = newPos
                            _currentPositionMs.value = newPos
                        }
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        pendingSeekTargetMs = null
                        val index = currentMediaItemIndex
                        val song = _queue.value.getOrNull(index)
                        _currentSong.value = song
                        val startPos = if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
                            currentPosition.coerceAtLeast(0L)
                        } else {
                            0L
                        }
                        lastAcceptedPosMs = startPos
                        _currentPositionMs.value = startPos
                        _durationMs.value = song?.durationMs ?: duration.coerceAtLeast(0L)
                        persistProgress()
                    }

                    override fun onTracksChanged(tracks: Tracks) {
                        val audioFormat = tracks.groups
                            .asSequence()
                            .flatMap { group -> (0 until group.length).map { group.getTrackFormat(it) } }
                            .firstOrNull { it.sampleMimeType?.startsWith("audio/") == true }

                        val newRate = audioFormat?.sampleRate?.takeIf { it > 0 } ?: 44100
                        val newEnc = audioFormat?.pcmEncoding?.takeIf { it != C.ENCODING_INVALID }
                            ?: AudioFormat.ENCODING_PCM_16BIT

                        lastSampleRateHz = newRate
                        lastPcmEncoding = newEnc
                        refreshBitPerfectStatus()
                    }
                })
            }
            sendBitPerfectPreference()
            syncSleepTimerFromService()
            startProgressTracker()
            pendingSongsMap?.let { restoreLastPlayedSession(it) }
        }, MoreExecutors.directExecutor())
    }

    fun setBitPerfectMode(enabled: Boolean) {
        _bitPerfectPref.value = enabled
        sendBitPerfectPreference()
    }

    fun setDacVolumePercent(percent: Int) {
        val p = percent.coerceIn(0, 100)
        UsbAudioEngineState.dacVolumePercent.value = p
        val ctrl = mediaController ?: return
        val args = Bundle().apply { putInt(EXTRA_VOLUME_PERCENT, p) }
        ctrl.sendCustomCommand(SessionCommand(ACTION_SET_DAC_VOLUME, Bundle.EMPTY), args)
    }

    private fun sendBitPerfectPreference() {
        val ctrl = mediaController ?: return
        val args = Bundle().apply { putBoolean(EXTRA_ENABLED, _bitPerfectPref.value) }
        ctrl.sendCustomCommand(SessionCommand(ACTION_SET_BIT_PERFECT, Bundle.EMPTY), args)
    }

    private fun refreshBitPerfectStatus() {
        val enabled = _bitPerfectPref.value
        val dac = UsbAudioEngineState.dac.value
        val pathActive = UsbAudioEngineState.usbPathActive.value
        val engineActive = UsbAudioEngineState.nativeActive.value
        val blockReason = UsbAudioEngineState.blockReason.value

        val active = enabled && dac.isConnected && pathActive && engineActive
        val reason = when {
            !enabled -> if (dac.isConnected) "USB audio output (system mixer)" else "System mixer"
            !dac.isConnected -> "Default audio path (no USB DAC detected)"
            blockReason != null -> blockReason
            !pathActive -> "Switching to USB driver…"
            engineActive -> "USB Bit-Perfect (native driver)"
            else -> "USB driver ready • waiting for playback"
        }
        _bitPerfectStatus.value = BitPerfectStatus(
            isEnabled = enabled,
            isUsbConnected = dac.isConnected,
            usbDeviceName = dac.productName,
            isBitPerfectActive = active,
            negotiatedSampleRateHz = if (active) lastSampleRateHz else 0,
            negotiatedEncoding = if (active) lastPcmEncoding else AudioFormat.ENCODING_INVALID,
            statusReason = reason
        )
    }


    private fun setOriginalQueueOrder(order: List<Song>?) {
        originalQueueOrder = order
        val editor = sessionPrefs.edit()
        if (order == null) {
            editor.remove(KEY_ORIGINAL_QUEUE_IDS)
        } else {
            editor.putString(KEY_ORIGINAL_QUEUE_IDS, order.joinToString(",") { it.id.toString() })
        }
        editor.apply()
    }

    fun setUiActive(active: Boolean) {
        isUiActive = active
        kickTracker()
    }

    private fun kickTracker() {
        trackerWake.trySend(Unit)
    }

    private fun startProgressTracker() {
        scope.launch {
            while (isActive) {
                val player = mediaController
                if (player != null) {
                    val dur = player.duration.takeIf { it > 0L } ?: _durationMs.value
                    if (player.duration > 0L) _durationMs.value = player.duration

                    val rawPos = player.currentPosition.coerceAtLeast(0L).let {
                        if (dur > 0L) it.coerceAtMost(dur) else it
                    }

                    val target = pendingSeekTargetMs
                    if (target != null) {
                        val elapsed = SystemClock.elapsedRealtime() - pendingSeekTimestampMs
                        if (elapsed >= SEEK_HOLD_MAX_MS || player.playbackState == Player.STATE_BUFFERING) {
                            if (elapsed >= SEEK_HOLD_MAX_MS) {
                                pendingSeekTargetMs = null
                                lastAcceptedPosMs = rawPos
                                _currentPositionMs.value = rawPos
                            } else {
                                _currentPositionMs.value = target
                            }
                        } else {
                            _currentPositionMs.value = target
                        }
                    } else if (player.isPlaying && player.playbackState == Player.STATE_READY) {
                        // Abaikan retrograde timestamp sesaat (< 800ms) dari AudioTrack saat DSD256 tanpa DAC
                        if (rawPos >= lastAcceptedPosMs || (lastAcceptedPosMs - rawPos) > 800L) {
                            lastAcceptedPosMs = rawPos
                            _currentPositionMs.value = rawPos
                        }

                        if (SystemClock.elapsedRealtime() - lastPersistElapsedMs >= PROGRESS_PERSIST_INTERVAL_MS) {
                            persistProgress()
                        }
                    }
                }
                val interval = when {
                    pendingSeekTargetMs != null -> TRACKER_ACTIVE_MS
                    mediaController?.isPlaying == true && isUiActive -> TRACKER_ACTIVE_MS
                    else -> TRACKER_IDLE_MS
                }
                withTimeoutOrNull(interval) { trackerWake.receive() }
            }
        }
    }

    private fun persistProgress() {
        lastPersistElapsedMs = SystemClock.elapsedRealtime()
        saveLastSessionState()
        persistActivePlaylistProgress()
    }

    private fun persistActivePlaylistProgress() {
        val plId = activePlaylistId ?: return
        val song = _currentSong.value ?: return
        val pos = pendingSeekTargetMs
            ?: mediaController
                ?.takeIf { it.mediaItemCount > 0 }
                ?.currentPosition
                ?.coerceAtLeast(0L)
            ?: _currentPositionMs.value
        scope.launch(Dispatchers.IO) {
            playlistDao.updatePlaybackProgress(plId, song.id, pos)
        }
    }

    fun playQueue(songs: List<Song>, startIndex: Int = 0, shuffle: Boolean = false) {
        if (songs.isEmpty()) return
        persistProgress()
        activePlaylistId = null

        val finalQueue = if (shuffle) fisherYatesShuffle(songs) else songs
        val targetIndex = if (shuffle) 0 else startIndex.coerceIn(0, finalQueue.lastIndex)
        _isShuffleEnabled.value = shuffle
        setMediaItemsAndPlay(finalQueue, targetIndex, 0L, originalOrder = if (shuffle) songs else null)
    }

    fun playQueueIndex(index: Int) {
        val list = _queue.value
        if (index !in list.indices) return
        val ctrl = mediaController ?: return
        val targetSong = list[index]

        pendingSeekTargetMs = null
        lastAcceptedPosMs = 0L
        _currentSong.value = targetSong
        _currentPositionMs.value = 0L
        _durationMs.value = targetSong.durationMs

        if (ctrl.mediaItemCount == list.size) {
            ctrl.seekToDefaultPosition(index)
            if (ctrl.playbackState == Player.STATE_IDLE) ctrl.prepare()
            ctrl.play()
        } else {
            setMediaItemsAndPlay(list, index, 0L, originalOrder = originalQueueOrder)
        }

        activePlaylistId?.let { plId ->
            scope.launch(Dispatchers.IO) {
                playlistDao.updatePlaybackProgress(plId, targetSong.id, 0L)
            }
        }
        saveLastSessionState()
    }

    fun playPlaylistAtIndex(playlist: PlaylistEntity, orderedSongs: List<Song>, startIndex: Int) {
        if (orderedSongs.isEmpty()) return
        persistProgress()

        val targetIndex = startIndex.coerceIn(0, orderedSongs.lastIndex)
        val targetSong = orderedSongs[targetIndex]

        activePlaylistId = playlist.id
        _isShuffleEnabled.value = false

        scope.launch(Dispatchers.IO) {
            playlistDao.updatePlaybackSession(
                playlistId = playlist.id,
                orderIds = orderedSongs.map { it.id },
                trackId = targetSong.id,
                positionMs = 0L,
                isShuffled = false
            )
        }
        setMediaItemsAndPlay(orderedSongs, targetIndex, 0L)
    }

    fun playPlaylistFromStart(playlist: PlaylistEntity, allSongsMap: Map<Long, Song>) {
        persistProgress()
        val orderedSongs = playlist.trackIds.mapNotNull { allSongsMap[it] }
        if (orderedSongs.isEmpty()) return

        activePlaylistId = playlist.id
        _isShuffleEnabled.value = false
        val firstSong = orderedSongs.first()

        scope.launch(Dispatchers.IO) {
            playlistDao.updatePlaybackSession(
                playlistId = playlist.id,
                orderIds = orderedSongs.map { it.id },
                trackId = firstSong.id,
                positionMs = 0L,
                isShuffled = false
            )
        }
        setMediaItemsAndPlay(orderedSongs, 0, 0L)
    }

    fun shufflePlaylist(playlist: PlaylistEntity, allSongsMap: Map<Long, Song>) {
        persistProgress()
        val rawSongs = playlist.trackIds.mapNotNull { allSongsMap[it] }
        if (rawSongs.isEmpty()) return

        val shuffledSongs = fisherYatesShuffle(rawSongs)
        activePlaylistId = playlist.id
        _isShuffleEnabled.value = true
        val firstSong = shuffledSongs.first()

        scope.launch(Dispatchers.IO) {
            playlistDao.updatePlaybackSession(
                playlistId = playlist.id,
                orderIds = shuffledSongs.map { it.id },
                trackId = firstSong.id,
                positionMs = 0L,
                isShuffled = true
            )
        }
        setMediaItemsAndPlay(shuffledSongs, 0, 0L, originalOrder = rawSongs)
    }

    fun resumePlaylist(playlist: PlaylistEntity, allSongsMap: Map<Long, Song>) {
        persistProgress()
        val savedOrderIds = playlist.playbackOrderIds.ifEmpty { playlist.trackIds }
        val restoredQueue = savedOrderIds.mapNotNull { allSongsMap[it] }
        if (restoredQueue.isEmpty()) return

        val resumeIndex = restoredQueue.indexOfFirst { it.id == playlist.currentTrackId }
            .takeIf { it >= 0 } ?: 0
        val resumePosition = playlist.lastPositionMs.coerceAtLeast(0L)

        activePlaylistId = playlist.id
        _isShuffleEnabled.value = playlist.isShuffled
        val originalOrder = if (playlist.isShuffled) {
            playlist.trackIds.mapNotNull { allSongsMap[it] }.takeIf { it.isNotEmpty() }
        } else {
            null
        }
        setMediaItemsAndPlay(restoredQueue, resumeIndex, resumePosition, originalOrder = originalOrder)
    }

    private fun setMediaItemsAndPlay(
        songs: List<Song>,
        startIndex: Int,
        startPositionMs: Long,
        originalOrder: List<Song>? = null
    ) {
        val player = mediaController ?: return
        setOriginalQueueOrder(originalOrder)
        pendingSeekTargetMs = null
        lastAcceptedPosMs = startPositionMs
        _queue.value = songs
        _currentSong.value = songs[startIndex]
        _currentPositionMs.value = startPositionMs
        _durationMs.value = songs[startIndex].durationMs

        val mediaItems = songs.map { it.toMediaItem() }
        player.shuffleModeEnabled = false
        player.setMediaItems(mediaItems, startIndex, startPositionMs)
        player.prepare()
        player.play()
        saveLastSessionState()
    }

    /**
     * Melepas file dari player selama [block] menimpanya. Tanpa ini decoder membaca file yang sedang
     * ditulis ulang (posisi audio bergeser) dan terdengar seperti seek cepat.
     */
    suspend fun <T> withFilesReleased(songIds: Set<Long>, block: suspend () -> T): T {
        val player = mediaController ?: return block()
        fun isAffected(index: Int) = index in 0 until player.mediaItemCount &&
            player.getMediaItemAt(index).mediaId.toLongOrNull() in songIds
        // Lagu berikutnya ikut dicek karena sudah dimuat lebih awal untuk gapless.
        if (player.playbackState == Player.STATE_IDLE ||
            !(isAffected(player.currentMediaItemIndex) || isAffected(player.nextMediaItemIndex))
        ) {
            return block()
        }
        val index = player.currentMediaItemIndex
        val positionMs = player.currentPosition.coerceAtLeast(0L)
        player.stop()
        return try {
            delay(150) // beri waktu service menutup file
            block()
        } finally {
            player.seekTo(index, positionMs)
            // Saat dijeda di jalur USB, DAC baru diambil ketika tombol play ditekan.
            if (player.playWhenReady || !UsbAudioEngineState.usbPathActive.value) player.prepare()
        }
    }

    fun togglePlayPause() {
        val player = mediaController ?: return
        if (player.isPlaying || (player.playWhenReady && player.playbackState != Player.STATE_ENDED)) {
            player.pause()
            persistProgress()
        } else {
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val dur = _durationMs.value
        val clamped = positionMs.coerceAtLeast(0L).let {
            if (dur > 0L) it.coerceAtMost(dur) else it
        }
        pendingSeekTargetMs = clamped
        kickTracker()
        pendingSeekTimestampMs = SystemClock.elapsedRealtime()
        lastAcceptedPosMs = clamped
        _currentPositionMs.value = clamped
        // Gabungkan seek beruntun (tap/drag) jadi satu seek ke player,
        // supaya tidak terjadi flush berulang & callback basi.
        seekDispatchJob?.cancel()
        seekDispatchJob = scope.launch {
            delay(SEEK_DEBOUNCE_MS)
            // null = seek dibatalkan (next/prev/ganti lagu) atau sudah selesai
            val target = pendingSeekTargetMs ?: return@launch
            mediaController?.seekTo(target)
            persistProgress()
        }
    }

    fun next() {
        val ctrl = mediaController ?: return
        // Di lagu terakhir tanpa ulang antrean tidak ada tujuan; jangan reset posisi seekbar.
        if (!ctrl.hasNextMediaItem()) return
        pendingSeekTargetMs = null
        lastAcceptedPosMs = 0L
        _currentPositionMs.value = 0L
        if (ctrl.playbackState == Player.STATE_IDLE) ctrl.prepare()
        ctrl.seekToNext()
    }

    fun previous() {
        val player = mediaController ?: return
        // Di lagu pertama tanpa ulang antrean, prev memulai ulang lagu tersebut.
        if (!player.hasPreviousMediaItem()) {
            seekTo(0L)
            return
        }
        pendingSeekTargetMs = null
        lastAcceptedPosMs = 0L
        _currentPositionMs.value = 0L
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.seekToPreviousMediaItem()
    }

    fun toggleShuffleInQueue() {
        val ctrl = mediaController ?: return
        val current = _currentSong.value ?: return
        val list = _queue.value
        if (list.size <= 1 || ctrl.mediaItemCount != list.size) return
        val currentIndex = ctrl.currentMediaItemIndex.takeIf { it in list.indices } ?: return

        val newShuffle = !_isShuffleEnabled.value
        _isShuffleEnabled.value = newShuffle

        // Permutasi: posisi baru -> indeks lama. Lagu yang sedang diputar tidak disentuh sehingga audio tidak terputus.
        val order: List<Int> = if (newShuffle) {
            setOriginalQueueOrder(list)
            // Lagu yang sudah terputar (termasuk yang sedang diputar) tetap di tempat; hanya sisanya yang diacak.
            val played = (0..currentIndex).toList()
            val upcoming = (currentIndex + 1..list.lastIndex).toList()
            played + fisherYatesShuffle(upcoming)
        } else {
            val restored = restoreOriginalOrder(list, originalQueueOrder)
            setOriginalQueueOrder(null)
            restored
        }
        val newQueue = order.map { list[it] }
        val newCurrentIndex = order.indexOf(currentIndex)

        _queue.value = newQueue
        applyQueueOrderInPlace(ctrl, list, order, currentIndex, newCurrentIndex)
        saveLastSessionState()

        val pos = _currentPositionMs.value
        activePlaylistId?.let { plId ->
            scope.launch(Dispatchers.IO) {
                playlistDao.updatePlaybackSession(
                    playlistId = plId,
                    orderIds = newQueue.map { it.id },
                    trackId = current.id,
                    positionMs = pos,
                    isShuffled = newShuffle
                )
            }
        }
    }

    /**
     * Acak urutan dari header playlist saat playlist itu sedang diputar: hanya lagu setelah lagu aktif.
     * @return urutan antrean baru, atau null bila playlist ini tidak sedang diputar.
     */
    fun shuffleUpcomingInPlaylist(playlist: PlaylistEntity): List<Long>? {
        val ctrl = mediaController ?: return null
        val current = _currentSong.value ?: return null
        val list = _queue.value
        val isActive = activePlaylistId == playlist.id ||
            (activePlaylistId == null && list.map { it.id }.toSet() == playlist.trackIds.toSet())
        if (!isActive || ctrl.mediaItemCount != list.size) return null
        val currentIndex = ctrl.currentMediaItemIndex.takeIf { it in list.indices } ?: return null

        activePlaylistId = playlist.id
        val order = (0..currentIndex).toList() +
            fisherYatesShuffle((currentIndex + 1..list.lastIndex).toList())
        val newQueue = order.map { list[it] }
        _isShuffleEnabled.value = false
        setOriginalQueueOrder(null)
        _queue.value = newQueue
        applyQueueOrderInPlace(ctrl, list, order, currentIndex, currentIndex)
        saveLastSessionState()

        val pos = _currentPositionMs.value
        scope.launch(Dispatchers.IO) {
            playlistDao.updatePlaybackSession(
                playlistId = playlist.id,
                orderIds = newQueue.map { it.id },
                trackId = current.id,
                positionMs = pos,
                isShuffled = false
            )
        }
        return newQueue.map { it.id }
    }

    /**
     * Mengurutkan [queue] mengikuti [original] (urutan sebelum shuffle). Lagu yang ditambahkan selama shuffle
     * diletakkan di akhir sesuai urutan sekarang; lagu yang sudah dihapus dilewati. Mendukung lagu duplikat.
     * Bila urutan asli tidak diketahui, urutan sekarang dipertahankan.
     * @return permutasi: posisi baru -> indeks di [queue].
     */
    private fun restoreOriginalOrder(queue: List<Song>, original: List<Song>?): List<Int> {
        if (original.isNullOrEmpty()) return queue.indices.toList()
        val pool = HashMap<Long, ArrayDeque<Int>>()
        queue.forEachIndexed { index, song -> pool.getOrPut(song.id) { ArrayDeque() }.addLast(index) }
        val used = BooleanArray(queue.size)
        val result = ArrayList<Int>(queue.size)
        for (song in original) {
            val index = pool[song.id]?.removeFirstOrNull() ?: continue
            used[index] = true
            result.add(index)
        }
        for (index in queue.indices) if (!used[index]) result.add(index)
        return result
    }

    /**
     * Menyusun ulang item sebelum dan sesudah lagu yang sedang diputar tanpa menyentuh item aktif,
     * sehingga tidak ada jeda audio, status play/pause tetap, dan posisi putar tidak berubah.
     */
    private fun applyQueueOrderInPlace(
        ctrl: MediaController,
        oldQueue: List<Song>,
        order: List<Int>,
        currentIndex: Int,
        newCurrentIndex: Int
    ) {
        val before = order.subList(0, newCurrentIndex).map { oldQueue[it].toMediaItem() }
        val after = order.subList(newCurrentIndex + 1, order.size).map { oldQueue[it].toMediaItem() }

        if (currentIndex + 1 < ctrl.mediaItemCount) ctrl.removeMediaItems(currentIndex + 1, ctrl.mediaItemCount)
        if (currentIndex > 0) ctrl.removeMediaItems(0, currentIndex)
        if (before.isNotEmpty()) ctrl.addMediaItems(0, before)
        if (after.isNotEmpty()) ctrl.addMediaItems(after)
    }

    /** Menghapus satu lagu dari antrean (swipe di antrean). Menghapus lagu aktif langsung lanjut ke lagu berikutnya. */
    fun removeQueueItem(index: Int) {
        val ctrl = mediaController ?: return
        val list = _queue.value
        if (index !in list.indices || ctrl.mediaItemCount != list.size) return
        if (list.size == 1) {
            clearQueue()
            return
        }

        val removingCurrent = ctrl.currentMediaItemIndex == index
        val newQueue = list.toMutableList().apply { removeAt(index) }
        _queue.value = newQueue
        originalQueueOrder?.let { original ->
            val removedId = list[index].id
            val at = original.indexOfFirst { it.id == removedId }
            if (at >= 0) setOriginalQueueOrder(original.toMutableList().apply { removeAt(at) })
        }

        ctrl.removeMediaItem(index)
        if (removingCurrent && index > newQueue.lastIndex) {
            // Yang dihapus adalah lagu terakhir yang sedang diputar: berhenti di lagu terakhir yang tersisa.
            ctrl.seekToDefaultPosition(newQueue.lastIndex)
            ctrl.pause()
        }
        saveLastSessionState()

        val plId = activePlaylistId ?: return
        // Setelah lagu aktif dihapus, lagu berikutnya menempati indeks yang sama (atau yang terakhir bila sudah habis).
        val current = if (removingCurrent) newQueue[index.coerceAtMost(newQueue.lastIndex)] else _currentSong.value ?: return
        scope.launch(Dispatchers.IO) {
            playlistDao.updatePlaybackSession(
                playlistId = plId,
                orderIds = newQueue.map { it.id },
                trackId = current.id,
                positionMs = if (removingCurrent) 0L else _currentPositionMs.value,
                isShuffled = _isShuffleEnabled.value
            )
        }
    }

    fun cycleRepeatMode() {
        val nextMode = when (_repeatMode.value) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        _repeatMode.value = nextMode
        mediaController?.repeatMode = nextMode
        saveLastSessionState()
    }

    fun clearQueue() {
        persistProgress()
        activePlaylistId = null
        pendingSeekTargetMs = null
        mediaController?.stop()
        mediaController?.clearMediaItems()
        _queue.value = emptyList()
        _currentSong.value = null
        originalQueueOrder = null
        sessionPrefs.edit().clear().apply()
    }

    /**
     * Timer tidur dijalankan di service (tetap berjalan walau Activity ditutup); di sini hanya
     * mengirim perintah dan menampilkan hitung mundur berdasarkan waktu berakhir yang sama.
     */
    fun setSleepTimer(minutes: Int, finishLastSong: Boolean = false) {
        sleepTimerJob?.cancel()
        sendSleepTimerCommand(minutes.coerceAtLeast(0), finishLastSong)
        if (minutes <= 0) {
            _sleepTimerRemainingMs.value = null
            return
        }
        startSleepTimerDisplay(SystemClock.elapsedRealtime() + minutes * 60_000L)
    }

    private fun sendSleepTimerCommand(minutes: Int, finishLastSong: Boolean) {
        val ctrl = mediaController ?: return
        val args = Bundle().apply {
            putInt(EXTRA_SLEEP_MINUTES, minutes)
            putBoolean(EXTRA_SLEEP_FINISH_SONG, finishLastSong)
        }
        ctrl.sendCustomCommand(SessionCommand(ACTION_SET_SLEEP_TIMER, Bundle.EMPTY), args)
    }

    private fun syncSleepTimerFromService() {
        val ctrl = mediaController ?: return
        val future = ctrl.sendCustomCommand(SessionCommand(ACTION_GET_SLEEP_TIMER, Bundle.EMPTY), Bundle.EMPTY)
        future.addListener({
            try {
                val remaining = future.get().extras.getLong(EXTRA_SLEEP_REMAINING_MS, 0L)
                if (remaining > 0L) startSleepTimerDisplay(SystemClock.elapsedRealtime() + remaining)
            } catch (e: Exception) {
                android.util.Log.w("MusicPlayer.PlayerController", "Handled exception", e)
            }
        }, MoreExecutors.directExecutor())
    }

    private fun startSleepTimerDisplay(endElapsedMs: Long) {
        sleepTimerJob?.cancel()
        sleepTimerJob = scope.launch {
            while (isActive) {
                val remaining = endElapsedMs - SystemClock.elapsedRealtime()
                if (remaining <= 0L) break
                // Dibulatkan ke atas per detik agar tampilan awal tepat (mis. 60:00, bukan 59:59).
                _sleepTimerRemainingMs.value = ((remaining + 999L) / 1000L) * 1000L
                delay(minOf(1000L, remaining))
            }
            _sleepTimerRemainingMs.value = null
        }
    }

    private fun <T> fisherYatesShuffle(items: List<T>): List<T> {
        val mutable = items.toMutableList()
        for (i in mutable.lastIndex downTo 1) {
            val j = Random.nextInt(i + 1)
            val tmp = mutable[i]
            mutable[i] = mutable[j]
            mutable[j] = tmp
        }
        return mutable
    }

    fun playNext(songs: List<Song>) {
        if (songs.isEmpty()) return
        val ctrl = mediaController ?: return
        if (ctrl.mediaItemCount == 0) {
            playQueue(songs, 0)
            return
        }
        val insertIndex = (ctrl.currentMediaItemIndex + 1).coerceIn(0, ctrl.mediaItemCount)
        val updatedQueue = _queue.value.toMutableList().apply {
            addAll(insertIndex.coerceAtMost(size), songs)
        }
        _queue.value = updatedQueue
        val mediaItems = songs.map { it.toMediaItem() }
        ctrl.addMediaItems(insertIndex, mediaItems)
        saveLastSessionState()
    }

    fun addToQueue(songs: List<Song>) {
        if (songs.isEmpty()) return
        val ctrl = mediaController ?: return
        if (ctrl.mediaItemCount == 0) {
            playQueue(songs, 0)
            return
        }
        val updatedQueue = _queue.value + songs
        _queue.value = updatedQueue
        val mediaItems = songs.map { it.toMediaItem() }
        ctrl.addMediaItems(mediaItems)
        saveLastSessionState()
    }

    fun saveLastSessionState() {
        val songId = _currentSong.value?.id ?: return
        val positionMs = pendingSeekTargetMs
            ?: mediaController
                ?.takeIf { it.mediaItemCount > 0 }
                ?.currentPosition
                ?.coerceAtLeast(0L)
            ?: _currentPositionMs.value
        val queue = _queue.value
        val editor = sessionPrefs.edit()
            .putLong(KEY_SONG_ID, songId)
            .putLong(KEY_POSITION_MS, positionMs)
            .putBoolean(KEY_SHUFFLE, _isShuffleEnabled.value)
            .putInt(KEY_REPEAT_MODE, _repeatMode.value)
        if (queue !== lastPersistedQueue) {
            editor.putString(KEY_QUEUE_IDS, queue.joinToString(",") { it.id.toString() })
            lastPersistedQueue = queue
        }
        editor.apply()
    }

    private fun adoptExistingSession(ctrl: MediaController, allSongsMap: Map<Long, Song>): Boolean {
        val restored = (0 until ctrl.mediaItemCount).mapNotNull { i ->
            ctrl.getMediaItemAt(i).mediaId.toLongOrNull()?.let { allSongsMap[it] }
        }
        if (restored.isEmpty()) return false

        val current = ctrl.currentMediaItem?.mediaId?.toLongOrNull()?.let { allSongsMap[it] }
            ?: restored.first()
        val pos = ctrl.currentPosition.coerceAtLeast(0L)
        _queue.value = restored
        _currentSong.value = current
        _isPlaying.value = ctrl.isPlaying
        _repeatMode.value = ctrl.repeatMode
        lastAcceptedPosMs = pos
        _currentPositionMs.value = pos
        _durationMs.value = current.durationMs
        return true
    }

    fun restoreLastPlayedSession(allSongsMap: Map<Long, Song>) {
        if (_currentSong.value != null || allSongsMap.isEmpty()) return

        val ctrl = mediaController
        if (ctrl == null) {
            pendingSongsMap = allSongsMap
            return
        }
        pendingSongsMap = null

        if (ctrl.mediaItemCount > 0 && adoptExistingSession(ctrl, allSongsMap)) return

        val lastSongId = sessionPrefs.getLong(KEY_SONG_ID, -1L)
        if (lastSongId == -1L || !allSongsMap.containsKey(lastSongId)) return

        val rawQueue = sessionPrefs.getString(KEY_QUEUE_IDS, "").orEmpty()
        val restoredQueue = rawQueue.split(",")
            .mapNotNull { it.toLongOrNull() }
            .mapNotNull { allSongsMap[it] }
            .ifEmpty { listOfNotNull(allSongsMap[lastSongId]) }

        val targetIndex = restoredQueue.indexOfFirst { it.id == lastSongId }.coerceAtLeast(0)
        val savedPos = sessionPrefs.getLong(KEY_POSITION_MS, 0L)

        _queue.value = restoredQueue
        _currentSong.value = restoredQueue[targetIndex]
        lastAcceptedPosMs = savedPos
        _currentPositionMs.value = savedPos
        _durationMs.value = restoredQueue[targetIndex].durationMs
        _isShuffleEnabled.value = sessionPrefs.getBoolean(KEY_SHUFFLE, false)
        _repeatMode.value = sessionPrefs.getInt(KEY_REPEAT_MODE, Player.REPEAT_MODE_OFF)
        originalQueueOrder = if (_isShuffleEnabled.value) {
            sessionPrefs.getString(KEY_ORIGINAL_QUEUE_IDS, "").orEmpty()
                .split(",")
                .mapNotNull { it.toLongOrNull() }
                .mapNotNull { allSongsMap[it] }
                .takeIf { it.isNotEmpty() }
        } else {
            null
        }

        ctrl.repeatMode = _repeatMode.value
        ctrl.setMediaItems(restoredQueue.map { it.toMediaItem() }, targetIndex, savedPos)
        if (!UsbAudioEngineState.usbPathActive.value) ctrl.prepare()
        ctrl.pause()
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val list = _queue.value.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
        val moved = list.removeAt(fromIndex)
        list.add(toIndex, moved)
        _queue.value = list
        mediaController?.moveMediaItem(fromIndex, toIndex)

        val plId = activePlaylistId ?: return
        val current = _currentSong.value ?: return
        scope.launch(Dispatchers.IO) {
            playlistDao.updatePlaybackSession(
                playlistId = plId,
                orderIds = list.map { it.id },
                trackId = current.id,
                positionMs = _currentPositionMs.value,
                isShuffled = _isShuffleEnabled.value
            )
        }
    }

    fun release() {
        runCatching { persistProgress() }
        mediaController?.release()
        scope.cancel()
    }
}

private fun Song.toMediaItem(): MediaItem =
    MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setArtworkUri(albumArtUri)
                .build()
        )
        .build()
