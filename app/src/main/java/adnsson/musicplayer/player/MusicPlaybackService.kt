package adnsson.musicplayer.player

import adnsson.musicplayer.player.audio.ReplayGain
import adnsson.musicplayer.R
import adnsson.musicplayer.data.prefs.PrefKeys
import adnsson.musicplayer.util.LauncherIcon
import adnsson.musicplayer.widget.MusicCircleWidgetProvider
import android.content.SharedPreferences
import adnsson.musicplayer.MainActivity
import adnsson.musicplayer.data.artwork.ArtworkBitmapLoader
import adnsson.musicplayer.player.audio.AudioEqualizerManager
import adnsson.musicplayer.player.audio.VisualizerAudioSink
import adnsson.musicplayer.player.extractor.ApeExtractor
import adnsson.musicplayer.player.extractor.AsfExtractor
import adnsson.musicplayer.player.extractor.WavPackExtractor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import adnsson.musicplayer.player.audio.DacVolumeForwardingPlayer
import adnsson.musicplayer.player.audio.DsdAudioRenderer
import adnsson.musicplayer.player.audio.UsbAudioEngineState
import adnsson.musicplayer.player.audio.UsbDacStatus
import adnsson.musicplayer.player.audio.UsbDacStatusProvider
import adnsson.musicplayer.player.extractor.AiffExtractor
import adnsson.musicplayer.player.extractor.DsfExtractor
import adnsson.musicplayer.widget.MusicWidgetProvider
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.decent.usbaudio.media3.UsbAudioSink
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

@OptIn(UnstableApi::class)
class MusicPlaybackService : MediaSessionService() {

    companion object {
        private const val ACTIVE_POLL_MS = 500L
        private const val IDLE_POLL_MS = 10_000L
        const val KEY_QUEUE_ITEMS = "queue_items"
        const val ACTION_TOGGLE_SHUFFLE = "adnsson.musicplayer.TOGGLE_SHUFFLE"
        private const val ACTION_TOGGLE_FAVORITE = "adnsson.musicplayer.TOGGLE_FAVORITE"
        private const val ACTION_CYCLE_MODE = "adnsson.musicplayer.CYCLE_MODE"
        const val ACTION_USB_ATTACHED_FROM_SYSTEM = "adnsson.musicplayer.USB_ATTACHED_FROM_SYSTEM"
        private const val ACTION_USB_PERMISSION = "adnsson.musicplayer.USB_PERMISSION"
        private const val PREFS_NAME = "player_settings"
        private const val KEY_BIT_PERFECT = "usb_bit_perfect"
        private const val DEFAULT_DAC_VOLUME = 35
        private const val KEY_DAC_VOLUME_PREFIX = "dac_vol_"    // + vendor_product (hex): volume per DAC

        @Volatile
        private var sharedEqManager: AudioEqualizerManager? = null

        fun getEqualizerManager(context: Context): AudioEqualizerManager {
            return sharedEqManager ?: synchronized(this) {
                sharedEqManager ?: AudioEqualizerManager(context.applicationContext).also {
                    sharedEqManager = it
                }
            }
        }
    }

    private var mediaSession: MediaSession? = null
    private var currentExoPlayer: ExoPlayer? = null
    private var currentForwardingPlayer: DacVolumeForwardingPlayer? = null
    private var currentUsbSink: UsbAudioSink? = null

    private var usbPathActive = false
    private var bitPerfectRequested = false
    private var savedDacVolume = DEFAULT_DAC_VOLUME
    private var currentDacKey: String? = null
    private var permissionRequestedForDeviceId = -1
    private var isRebuilding = false

    /** Status float output pada sink player yang sedang dipakai. */
    private var floatOutputActive = false

    // Disimpan sebagai field: SharedPreferences hanya memegang listener secara lemah.
    private val replayGainListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        currentExoPlayer?.let(::applyReplayGain)
    }

    /** Jalur USB selalu volume penuh agar tetap bit-perfect. */
    private fun applyReplayGain(player: ExoPlayer) {
        val prefs = ReplayGain.prefs(this)
        player.volume = when {
            usbPathActive || !prefs.getBoolean(ReplayGain.KEY_ENABLED, false) -> 1f
            // Track belum terbaca: biarkan volume sebelumnya agar tidak melonjak.
            player.currentTracks.isEmpty -> return
            else -> ReplayGain.volumeFor(player.currentTracks, prefs.getBoolean(ReplayGain.KEY_ALBUM_MODE, false))
        }
    }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private lateinit var usbManager: UsbManager
    private lateinit var dacProvider: UsbDacStatusProvider
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pollTick = 0

    private val evaluateRunnable = Runnable { evaluatePlaybackPath() }

    /** Waktu berakhir timer tidur (SystemClock.elapsedRealtime); 0 bila tidak aktif. */
    private var sleepTimerEndElapsedMs = 0L

    /** Bila true, saat timer habis lagu yang sedang diputar diselesaikan dulu baru dijeda. */
    private var sleepFinishLastSong = false

    /** Timer sudah habis dan menunggu lagu saat ini selesai (pauseAtEndOfMediaItems aktif). */
    private var sleepPendingFinishSong = false

    private val sleepTimerRunnable = Runnable {
        sleepTimerEndElapsedMs = 0L
        val exo = currentExoPlayer
        val isActivelyPlaying = exo != null && exo.playWhenReady &&
            exo.playbackState != Player.STATE_IDLE &&
            exo.playbackState != Player.STATE_ENDED
        if (sleepFinishLastSong && exo != null && isActivelyPlaying) {
            sleepPendingFinishSong = true
            exo.pauseAtEndOfMediaItems = true
        } else {
            mediaSession?.player?.pause()
        }
    }

    private fun clearPendingFinishSong() {
        sleepPendingFinishSong = false
        currentExoPlayer?.pauseAtEndOfMediaItems = false
    }

    private fun setSleepTimer(minutes: Int, finishLastSong: Boolean) {
        mainHandler.removeCallbacks(sleepTimerRunnable)
        clearPendingFinishSong()
        sleepFinishLastSong = finishLastSong
        if (minutes <= 0) {
            sleepTimerEndElapsedMs = 0L
            return
        }
        val durationMs = minutes * 60_000L
        sleepTimerEndElapsedMs = SystemClock.elapsedRealtime() + durationMs
        mainHandler.postDelayed(sleepTimerRunnable, durationMs)
    }

    /**
     * Menerbitkan status jalur USB aktif ke UI, menyinkronkan DeviceInfo volume, dan memantau DAC.
     * Cepat (500 ms) hanya selama jalur USB native aktif; selain itu cukup jarang karena colok/cabut DAC
     * sudah dikirim lewat broadcast, sehingga tidak membangunkan CPU terus-menerus saat idle.
     */
    private val enginePoller = object : Runnable {
        override fun run() {
            val sink = currentUsbSink
            UsbAudioEngineState.nativeActive.value = sink?.isUsbOutputActive == true
            currentForwardingPlayer?.syncDeviceInfoIfChanged()
            UsbAudioEngineState.hasHardwareVolume.value = sink?.hasHardwareVolume == true

            pollTick++
            val refreshEvery = if (sink != null) 6 else 1
            if (pollTick % refreshEvery == 0) {
                val connectedNow = dacProvider.refresh().isConnected
                if (connectedNow != UsbAudioEngineState.dac.value.isConnected) scheduleEvaluation()
            }
            mainHandler.postDelayed(this, if (sink != null) ACTIVE_POLL_MS else IDLE_POLL_MS)
        }
    }

    /** Jalankan ulang poller segera (mis. setelah jalur pemutaran berganti) agar interval ikut menyesuaikan. */
    private fun restartEnginePoller() {
        mainHandler.removeCallbacks(enginePoller)
        mainHandler.post(enginePoller)
    }

    private val widgetProgressTicker = object : Runnable {
        override fun run() {
            val player = currentExoPlayer ?: return
            if (!player.isPlaying) return
            MusicWidgetProvider.updateProgress(
                this@MusicPlaybackService,
                player.currentPosition.coerceAtLeast(0L),
                player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
            )
            mainHandler.postDelayed(this, 1_000L)
        }
    }

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED,
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    permissionRequestedForDeviceId = -1
                    scheduleEvaluation()
                }
                ACTION_USB_PERMISSION -> {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    if (granted) {
                        mainHandler.removeCallbacks(evaluateRunnable)
                        evaluatePlaybackPath()
                    } else {
                        scheduleEvaluation()
                    }
                }
            }
        }
    }

    // Tombol tambahan di media QS/notifikasi: favorit dan mode (ulang/acak).
    private val favoritePrefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == PrefKeys.FAVORITE_SONG_IDS) updateMediaButtons()
    }
    private val shufflePrefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == PlayerController.KEY_SHUFFLE) updateMediaButtons()
    }

    private fun appPrefs() = getSharedPreferences(PrefKeys.FILE, Context.MODE_PRIVATE)

    private fun favoriteIds(): List<Long> =
        appPrefs().getString(PrefKeys.FAVORITE_SONG_IDS, null)
            .orEmpty().split(",").mapNotNull { it.toLongOrNull() }

    /** Controller milik UI aplikasi (bukan controller notifikasi). Hanya UI yang bisa menyusun ulang antrean. */
    private fun uiController(): MediaSession.ControllerInfo? {
        val session = mediaSession ?: return null
        return session.connectedControllers.firstOrNull {
            it.packageName == packageName && !session.isMediaNotificationController(it)
        }
    }

    private fun isQueueShuffled(): Boolean =
        uiController() != null && sessionPrefs().getBoolean(PlayerController.KEY_SHUFFLE, false)

    private fun updateMediaButtons() {
        val session = mediaSession ?: return
        val player = session.player
        val songId = player.currentMediaItem?.mediaId?.toLongOrNull()
        val isFavorite = songId != null && songId in favoriteIds()
        val modeIcon = when {
            isQueueShuffled() -> CommandButton.ICON_SHUFFLE_ON
            player.repeatMode == Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE
            player.repeatMode == Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL
            else -> CommandButton.ICON_REPEAT_OFF
        }
        session.setMediaButtonPreferences(
            listOf(
                CommandButton.Builder(
                    if (isFavorite) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED
                )
                    .setDisplayName(getString(R.string.media_action_favorite))
                    .setSessionCommand(SessionCommand(ACTION_TOGGLE_FAVORITE, Bundle.EMPTY))
                    .setSlots(CommandButton.SLOT_OVERFLOW)
                    .build(),
                CommandButton.Builder(modeIcon)
                    .setDisplayName(getString(R.string.media_action_mode))
                    .setSessionCommand(SessionCommand(ACTION_CYCLE_MODE, Bundle.EMPTY))
                    .setSlots(CommandButton.SLOT_OVERFLOW)
                    .build()
            )
        )
    }

    private fun toggleFavorite() {
        val songId = mediaSession?.player?.currentMediaItem?.mediaId?.toLongOrNull() ?: return
        val current = favoriteIds()
        val updated = if (songId in current) current - songId else current + songId
        appPrefs().edit().putString(PrefKeys.FAVORITE_SONG_IDS, updated.joinToString(",")).apply()
        MusicCircleWidgetProvider.updateAll(this)
    }

    /** Urutan: mati -> ulang semua -> ulang satu -> acak -> mati. Acak dilewati bila UI aplikasi tertutup. */
    private fun cycleMode() {
        val session = mediaSession ?: return
        val player = session.player
        val ui = uiController()
        val toggleShuffle = SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY)
        if (ui != null && isQueueShuffled()) {
            player.repeatMode = Player.REPEAT_MODE_OFF
            session.sendCustomCommand(ui, toggleShuffle, Bundle.EMPTY)
            return
        }
        when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> player.repeatMode = Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> player.repeatMode = Player.REPEAT_MODE_ONE
            else -> {
                player.repeatMode = Player.REPEAT_MODE_OFF
                if (ui != null) session.sendCustomCommand(ui, toggleShuffle, Bundle.EMPTY)
            }
        }
    }

    private val sessionCallback = object : MediaSession.Callback {
        override fun onPostConnect(session: MediaSession, controller: MediaSession.ControllerInfo) {
            updateMediaButtons()
        }

        override fun onDisconnected(session: MediaSession, controller: MediaSession.ControllerInfo) {
            mainHandler.post { updateMediaButtons() }
        }

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val isOwnApp = controller.packageName == packageName
            val isTrusted = isOwnApp || controller.isTrusted

            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .apply {
                    if (isTrusted) {
                        add(SessionCommand(ACTION_TOGGLE_FAVORITE, Bundle.EMPTY))
                        add(SessionCommand(ACTION_CYCLE_MODE, Bundle.EMPTY))
                    }
                    if (isOwnApp) {
                        add(SessionCommand(PlayerController.ACTION_GET_AUDIO_SESSION_ID, Bundle.EMPTY))
                        add(SessionCommand(PlayerController.ACTION_SET_BIT_PERFECT, Bundle.EMPTY))
                        add(SessionCommand(PlayerController.ACTION_SET_DAC_VOLUME, Bundle.EMPTY))
                        add(SessionCommand(PlayerController.ACTION_SET_SLEEP_TIMER, Bundle.EMPTY))
                        add(SessionCommand(PlayerController.ACTION_GET_SLEEP_TIMER, Bundle.EMPTY))
                    }
                }
                .build()

            val playerCommands = if (isTrusted) {
                MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS
            } else {
                MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
                    .removeAll(
                        Player.COMMAND_SET_MEDIA_ITEM,
                        Player.COMMAND_CHANGE_MEDIA_ITEMS,
                        Player.COMMAND_SET_DEVICE_VOLUME,
                        Player.COMMAND_SET_DEVICE_VOLUME_WITH_FLAGS,
                        Player.COMMAND_ADJUST_DEVICE_VOLUME,
                        Player.COMMAND_ADJUST_DEVICE_VOLUME_WITH_FLAGS
                    )
                    .build()
            }

            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .setAvailablePlayerCommands(playerCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            // Tombol media QS dikirim oleh System UI, jadi cukup controller tepercaya.
            if (controller.packageName == packageName || controller.isTrusted) {
                when (customCommand.customAction) {
                    ACTION_TOGGLE_FAVORITE -> {
                        toggleFavorite()
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }
                    ACTION_CYCLE_MODE -> {
                        cycleMode()
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }
                }
            }
            if (controller.packageName != packageName) {
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_PERMISSION_DENIED))
            }
            when (customCommand.customAction) {
                PlayerController.ACTION_GET_AUDIO_SESSION_ID -> {
                    val sessionId = currentExoPlayer?.audioSessionId ?: 0
                    val resultBundle = Bundle().apply {
                        putInt(PlayerController.EXTRA_AUDIO_SESSION_ID, sessionId)
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS, resultBundle))
                }

                PlayerController.ACTION_SET_BIT_PERFECT -> {
                    bitPerfectRequested = args.getBoolean(PlayerController.EXTRA_ENABLED, false)
                    permissionRequestedForDeviceId = -1
                    evaluatePlaybackPath()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }

                PlayerController.ACTION_SET_SLEEP_TIMER -> {
                    val minutes = args.getInt(PlayerController.EXTRA_SLEEP_MINUTES, 0)
                    val finishLastSong = args.getBoolean(PlayerController.EXTRA_SLEEP_FINISH_SONG, false)
                    setSleepTimer(minutes, finishLastSong)
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }

                PlayerController.ACTION_GET_SLEEP_TIMER -> {
                    val remaining = if (sleepTimerEndElapsedMs > 0L) {
                        (sleepTimerEndElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                    } else {
                        0L
                    }
                    val resultBundle = Bundle().apply {
                        putLong(PlayerController.EXTRA_SLEEP_REMAINING_MS, remaining)
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS, resultBundle))
                }

                PlayerController.ACTION_SET_DAC_VOLUME -> {
                    val p = args.getInt(PlayerController.EXTRA_VOLUME_PERCENT, savedDacVolume).coerceIn(0, 100)
                    val forwarding = currentForwardingPlayer
                    if (currentUsbSink != null && forwarding != null) {
                        forwarding.setVolumePercent(p)
                    } else {
                        persistDacVolume(p)
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }
    }

    override fun onCreate() {
        super.onCreate()
        usbManager = getSystemService(Context.USB_SERVICE) as UsbManager
        dacProvider = UsbDacStatusProvider(applicationContext)

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
    .build()
    .apply {
        setSmallIcon(LauncherIcon.current(this@MusicPlaybackService).smallIconRes)
    }
setMediaNotificationProvider(notificationProvider)


        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        bitPerfectRequested = prefs.getBoolean(KEY_BIT_PERFECT, true)
        ReplayGain.prefs(this).registerOnSharedPreferenceChangeListener(replayGainListener)

        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(ACTION_USB_PERMISSION)
        }
        ContextCompat.registerReceiver(this, usbReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        val startOnUsb = resolveDesiredUsbPath()
        usbPathActive = startOnUsb
        UsbAudioEngineState.usbPathActive.value = startOnUsb
        val forwardingPlayer = createPlayer(startOnUsb)

        val openNowPlayingIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_NOW_PLAYING, true)
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            1001,
            openNowPlayingIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        mediaSession = MediaSession.Builder(this, forwardingPlayer)
            .setBitmapLoader(CacheBitmapLoader(ArtworkBitmapLoader(this)))
            .setCallback(sessionCallback)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
        appPrefs().registerOnSharedPreferenceChangeListener(favoritePrefsListener)
        sessionPrefs().registerOnSharedPreferenceChangeListener(shufflePrefsListener)
        updateMediaButtons()

        mainHandler.post(enginePoller)

        // EQ dinyalakan/dimatikan: sink harus dibangun ulang (float <-> 16-bit).
        serviceScope.launch {
            getEqualizerManager(this@MusicPlaybackService).state
                .map { it.isEnabled }
                .distinctUntilChanged()
                .collect { eqEnabled ->
                    if (!usbPathActive && floatOutputActive == eqEnabled) rebuildPlayer(false)
                }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_USB_ATTACHED_FROM_SYSTEM) {
            permissionRequestedForDeviceId = -1
            mainHandler.removeCallbacks(evaluateRunnable)
            evaluatePlaybackPath()
        }
        handleWidgetAction(intent?.action)
        return super.onStartCommand(intent, flags, startId)
    }

    private fun sessionPrefs() = getSharedPreferences("player_last_session", Context.MODE_PRIVATE)

    private fun handleWidgetAction(action: String?) {
        if (action != MusicWidgetProvider.ACTION_PLAY_PAUSE &&
            action != MusicWidgetProvider.ACTION_NEXT &&
            action != MusicWidgetProvider.ACTION_PREV
        ) return
        val session = mediaSession ?: return
        // Wajib: tanpa controller, session belum terdaftar sehingga notifikasi foreground tidak muncul
        addSession(session)
        val player = session.player
        if (player.mediaItemCount == 0) restoreQueue(player)
        if (action == MusicWidgetProvider.ACTION_PLAY_PAUSE && player.isPlaying) {
            player.pause()
            return
        }
        if (action == MusicWidgetProvider.ACTION_NEXT) player.seekToNext()
        if (action == MusicWidgetProvider.ACTION_PREV) player.seekToPrevious()
        if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition()
        player.prepare()
        player.play()
    }

    private fun saveSession(player: Player, queueChanged: Boolean) {
        val editor = sessionPrefs().edit()
        if (queueChanged) {
            val array = JSONArray()
            for (i in 0 until player.mediaItemCount) {
                val item = player.getMediaItemAt(i)
                val uri = item.localConfiguration?.uri ?: continue
                val meta = item.mediaMetadata
                array.put(
                    JSONObject()
                        .put("id", item.mediaId)
                        .put("uri", uri.toString())
                        .put("title", meta.title?.toString())
                        .put("artist", meta.artist?.toString())
                        .put("album", meta.albumTitle?.toString())
                        .put("art", meta.artworkUri?.toString())
                )
            }
            if (array.length() > 0) editor.putString(KEY_QUEUE_ITEMS, array.toString())
            else editor.remove(KEY_QUEUE_ITEMS)
        }
        val current = player.currentMediaItem
        current?.mediaId?.toLongOrNull()?.let {
            editor.putLong("last_played_song_id", it)
            editor.putLong("last_position_ms", player.currentPosition.coerceAtLeast(0L))
        }
        editor.apply()

        val meta = current?.mediaMetadata
        MusicWidgetProvider.updateWidgetState(
            this,
            meta?.title?.toString(),
            meta?.artist?.toString(),
            meta?.artworkUri,
            player.isPlaying,
            player.currentPosition.coerceAtLeast(0L),
            player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
        )
        mainHandler.removeCallbacks(widgetProgressTicker)
        if (player.isPlaying) mainHandler.postDelayed(widgetProgressTicker, 1_000L)
    }

    private fun restoreQueue(player: Player) {
        val prefs = sessionPrefs()
        val array = JSONArray(prefs.getString(KEY_QUEUE_ITEMS, null) ?: return)
        val items = List(array.length()) { i ->
            val o = array.getJSONObject(i)
            fun text(key: String) = if (o.has(key)) o.getString(key) else null
            MediaItem.Builder()
                .setMediaId(o.getString("id"))
                .setUri(o.getString("uri"))
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(text("title"))
                        .setArtist(text("artist"))
                        .setAlbumTitle(text("album"))
                        .setArtworkUri(text("art")?.let(Uri::parse))
                        .build()
                )
                .build()
        }
        if (items.isEmpty()) return
        val lastId = prefs.getLong("last_played_song_id", -1L).toString()
        val index = items.indexOfFirst { it.mediaId == lastId }.coerceAtLeast(0)
        player.repeatMode = prefs.getInt("last_repeat_mode", Player.REPEAT_MODE_OFF)
        player.setMediaItems(items, index, prefs.getLong("last_position_ms", 0L))
    }

    private fun resolveDesiredUsbPath(): Boolean {
        val dac = dacProvider.refresh()
        UsbAudioEngineState.dac.value = dac

        var blockReason: String? = null
        var wantUsb = false
        if (bitPerfectRequested && dac.isConnected) {
            val device = dacProvider.findDevice()
            if (device != null && !usbManager.hasPermission(device)) {
                blockReason = "USB permission needed"
                requestUsbPermission(device)
            } else {
                wantUsb = device != null
            }
        }
        UsbAudioEngineState.blockReason.value = blockReason
        return wantUsb
    }

    private fun scheduleEvaluation() {
        mainHandler.removeCallbacks(evaluateRunnable)
        mainHandler.postDelayed(evaluateRunnable, 400L)
    }

    private fun evaluatePlaybackPath() {
        if (isRebuilding) return
        val wantUsb = resolveDesiredUsbPath()
        val dacChanged = wantUsb && usbPathActive &&
            dacKeyOf(UsbAudioEngineState.dac.value) != currentDacKey
        if ((wantUsb != usbPathActive || dacChanged) && mediaSession != null) {
            rebuildPlayer(wantUsb)
        }
    }

    private fun requestUsbPermission(device: UsbDevice) {
        if (permissionRequestedForDeviceId == device.deviceId) return
        permissionRequestedForDeviceId = device.deviceId
        val pendingIntent = PendingIntent.getBroadcast(
            this,
            0,
            Intent(ACTION_USB_PERMISSION).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        usbManager.requestPermission(device, pendingIntent)
    }

    private fun createPlayer(useUsb: Boolean): DacVolumeForwardingPlayer {
        val eqManager = getEqualizerManager(this)
        var usbSink: UsbAudioSink? = null
        // Harus sebelum sink dibuat, agar status EQ yang dibaca sudah benar.
        eqManager.setLocked(useUsb)
        loadDacSettings(if (useUsb) dacKeyOf(UsbAudioEngineState.dac.value) else null)

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioRenderers(
                context: Context,
                extensionRendererMode: Int,
                mediaCodecSelector: MediaCodecSelector,
                enableDecoderFallback: Boolean,
                audioSink: AudioSink,
                eventHandler: Handler,
                eventListener: AudioRendererEventListener,
                out: ArrayList<Renderer>
            ) {
                super.buildAudioRenderers(
                    context,
                    extensionRendererMode,
                    mediaCodecSelector,
                    enableDecoderFallback,
                    audioSink,
                    eventHandler,
                    eventListener,
                    out
                )
                out.add(0, DsdAudioRenderer(eventHandler, eventListener, audioSink))
            }

            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                // Jalur USB: selalu float, agar decoder FFmpeg tidak menurunkan hi-res ke 16-bit
                // (EQ terkunci di jalur ini). Jalur biasa: float saat EQ mati, 16-bit saat EQ
                // nyala karena jalur float Media3 melewati AudioProcessor.
                val useFloat = useUsb || !eqManager.state.value.isEnabled
                floatOutputActive = useFloat

                val delegate = DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(useFloat)
                    .setAudioProcessors(arrayOf(eqManager.processor))
                    .build()

                if (!useUsb) return if (useFloat) VisualizerAudioSink(delegate) else delegate
                return UsbAudioSink(delegate, context).also { usbSink = it }
            }
        }
        renderersFactory.setExtensionRendererMode(
            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
        )

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val baseLoadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(5000, 20000, 500, 1500)
            .setTargetBufferBytes(32 * 1024 * 1024)
            .build()

        val loadControl = if (useUsb) {
            UsbAudioSink.wrapLoadControl(baseLoadControl) { usbSink?.isNativeEngineActive == true }
        } else {
            baseLoadControl
        }

        val extractorsFactory = ExtractorsFactory {
            val list = mutableListOf<Extractor>()
            list.addAll(DefaultExtractorsFactory().createExtractors())
            list.add(AiffExtractor())
            list.add(DsfExtractor())
            // Di depan, agar sniffer bawaan (mis. MP3) tidak mengambil file ini.
            list.addAll(0, listOf(ApeExtractor(), WavPackExtractor(), AsfExtractor()))

            list.toTypedArray()
        }

        val exoPlayer = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this, extractorsFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            // Tahan CPU wake lock selama memutar berkas lokal agar tidak tersendat saat layar mati.
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setLoadControl(loadControl)
            .build()

        currentExoPlayer = exoPlayer
        // Pertahankan status "selesaikan lagu terakhir" bila player dibangun ulang (ganti jalur USB).
        exoPlayer.pauseAtEndOfMediaItems = sleepPendingFinishSong
        exoPlayer.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                // Pemutaran sudah berhenti (lagu selesai atau dijeda manual): akhiri mode tunggu.
                if (!playWhenReady && sleepPendingFinishSong && !isRebuilding) {
                    sleepPendingFinishSong = false
                    exoPlayer.pauseAtEndOfMediaItems = false
                }
            }
        })
        exoPlayer.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(Player.EVENT_TRACKS_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                    applyReplayGain(exoPlayer)
                }
                if (events.containsAny(
                        Player.EVENT_MEDIA_ITEM_TRANSITION,
                        Player.EVENT_TIMELINE_CHANGED,
                        Player.EVENT_REPEAT_MODE_CHANGED
                    )
                ) {
                    updateMediaButtons()
                }
                if (events.containsAny(
                        Player.EVENT_TIMELINE_CHANGED,
                        Player.EVENT_MEDIA_ITEM_TRANSITION,
                        Player.EVENT_IS_PLAYING_CHANGED,
                        Player.EVENT_PLAYBACK_STATE_CHANGED,
                        Player.EVENT_POSITION_DISCONTINUITY
                    )
                ) {
                    saveSession(player, events.contains(Player.EVENT_TIMELINE_CHANGED))
                }
            }
        })
        currentUsbSink = usbSink
        usbSink?.attachToPlayer(exoPlayer)
        usbSink?.setDacVolume(savedDacVolume)

        val forwarding = DacVolumeForwardingPlayer(
            player = exoPlayer,
            usbAudioSink = usbSink,
            initialVolumePercent = savedDacVolume,
            stepPercent = 2,
            onDacVolumeChanged = { newPercent -> persistDacVolume(newPercent) }
        )
        currentForwardingPlayer = forwarding
        return forwarding
    }

    private fun dacKeyOf(status: UsbDacStatus): String? =
        if (status.isConnected) String.format("%04x_%04x", status.vendorId, status.productId) else null

    private fun loadDacSettings(key: String?) {
        currentDacKey = key
        savedDacVolume = if (key == null) {
            DEFAULT_DAC_VOLUME
        } else {
            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getInt(KEY_DAC_VOLUME_PREFIX + key, DEFAULT_DAC_VOLUME).coerceIn(0, 100)
        }
        UsbAudioEngineState.dacVolumePercent.value = savedDacVolume
    }

    private fun persistDacVolume(percent: Int) {
        savedDacVolume = percent
        UsbAudioEngineState.dacVolumePercent.value = percent
        val key = currentDacKey ?: return
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_DAC_VOLUME_PREFIX + key, percent)
            .apply()
    }

    private fun rebuildPlayer(useUsb: Boolean) {
        val session = mediaSession ?: return
        if (isRebuilding) return
        isRebuilding = true
        try {
            val oldExo = currentExoPlayer

            var items: List<MediaItem> = emptyList()
            var index = 0
            var positionMs = 0L
            var playWhenReady = false
            var wasPrepared = false
            var repeatMode = Player.REPEAT_MODE_OFF
            var shuffle = false
            var params = PlaybackParameters.DEFAULT

            if (oldExo != null) {
                items = List(oldExo.mediaItemCount) { oldExo.getMediaItemAt(it) }
                index = oldExo.currentMediaItemIndex.coerceAtLeast(0)
                positionMs = oldExo.currentPosition.coerceAtLeast(0L)
                playWhenReady = oldExo.playWhenReady
                wasPrepared = oldExo.playbackState != Player.STATE_IDLE
                repeatMode = oldExo.repeatMode
                shuffle = oldExo.shuffleModeEnabled
                params = oldExo.playbackParameters
                oldExo.playWhenReady = false
                oldExo.stop()
                oldExo.release()
            }

            currentExoPlayer = null
            currentUsbSink = null
            UsbAudioEngineState.nativeActive.value = false

            usbPathActive = useUsb
            UsbAudioEngineState.usbPathActive.value = useUsb
            val newForwarding = createPlayer(useUsb)
            val newExo = currentExoPlayer ?: return

            newExo.repeatMode = repeatMode
            newExo.shuffleModeEnabled = shuffle
            if (!useUsb) newExo.playbackParameters = params
            if (items.isNotEmpty()) {
                newExo.setMediaItems(items, index.coerceAtMost(items.lastIndex), positionMs)
                // Jalur biasa: siapkan juga saat dijeda, agar toggle EQ tidak membuat player idle.
                if (playWhenReady || (!useUsb && wasPrepared)) {
                    newExo.prepare()
                    newExo.playWhenReady = playWhenReady
                }
            }

            session.player = newForwarding
            restartEnginePoller()
            newForwarding.syncDeviceInfo(force = true)
        } finally {
            isRebuilding = false
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onDestroy() {
        serviceScope.cancel()
        appPrefs().unregisterOnSharedPreferenceChangeListener(favoritePrefsListener)
        sessionPrefs().unregisterOnSharedPreferenceChangeListener(shufflePrefsListener)
        ReplayGain.prefs(this).unregisterOnSharedPreferenceChangeListener(replayGainListener)
        mainHandler.removeCallbacksAndMessages(null)
        try {
            unregisterReceiver(usbReceiver)
        } catch (e: Exception) {
            android.util.Log.w("MusicPlayer.MusicPlaybackService", "Handled exception", e)
        }
        UsbAudioEngineState.nativeActive.value = false
        UsbAudioEngineState.usbPathActive.value = false
        sharedEqManager?.release()
        sharedEqManager = null
        mediaSession?.release()
        currentExoPlayer?.release()
        mediaSession = null
        currentExoPlayer = null
        currentForwardingPlayer = null
        currentUsbSink = null
        val widget = getSharedPreferences(MusicWidgetProvider.PREFS_WIDGET, Context.MODE_PRIVATE)
        MusicWidgetProvider.updateWidgetState(
            this,
            widget.getString("title", null),
            widget.getString("artist", null),
            widget.getString("art_uri", null)?.let(Uri::parse),
            false
        )
        super.onDestroy()
    }
}
