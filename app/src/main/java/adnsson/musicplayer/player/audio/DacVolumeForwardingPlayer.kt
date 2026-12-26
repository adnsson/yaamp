package adnsson.musicplayer.player.audio

import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.DeviceInfo
import androidx.media3.common.FlagSet
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.decent.usbaudio.media3.UsbAudioSink
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Meneruskan tombol volume perangkat ke UsbAudioSink (volume hardware DAC bila ada,
 * atenuasi digital bila tidak). Bila [usbAudioSink] null (jalur default), semua volume
 * diteruskan ke player asli (volume sistem).
 */
@OptIn(UnstableApi::class)
class DacVolumeForwardingPlayer(
    player: Player,
    usbAudioSink: UsbAudioSink?,
    initialVolumePercent: Int = 35,
    private val stepPercent: Int = 5,
    private val onDacVolumeChanged: ((Int) -> Unit)? = null
) : ForwardingPlayer(player) {

    private val sessionListeners = CopyOnWriteArraySet<Player.Listener>()
    private val sink: UsbAudioSink? = usbAudioSink
    private var currentVolumePercent: Int = initialVolumePercent.coerceIn(0, 100)
    private var lastReportedUsbMode: Boolean = usbAudioSink != null

    init {
        sink?.setDacVolume(currentVolumePercent)
    }

    override fun addListener(listener: Player.Listener) {
        sessionListeners.add(listener)
        super.addListener(listener)
    }

    override fun removeListener(listener: Player.Listener) {
        sessionListeners.remove(listener)
        super.removeListener(listener)
    }

    // Prev dari notifikasi/headset juga langsung ke lagu sebelumnya.
    override fun seekToPrevious() {
        if (hasPreviousMediaItem()) seekToPreviousMediaItem() else super.seekToPrevious()
    }

    override fun getAvailableCommands(): Player.Commands {
        val builder = super.getAvailableCommands().buildUpon()
        if (sink != null) {
            builder
                .add(Player.COMMAND_GET_DEVICE_VOLUME)
                .add(Player.COMMAND_SET_DEVICE_VOLUME_WITH_FLAGS)
                .add(Player.COMMAND_ADJUST_DEVICE_VOLUME_WITH_FLAGS)
        }
        return builder.build()
    }

    // ForwardingPlayer meneruskan isCommandAvailable langsung ke ExoPlayer dan melewati
    // getAvailableCommands() di atas, jadi harus di-override juga.
    override fun isCommandAvailable(command: Int): Boolean =
        availableCommands.contains(command)

    override fun getDeviceInfo(): DeviceInfo {
        return if (sink != null) {
            DeviceInfo.Builder(DeviceInfo.PLAYBACK_TYPE_REMOTE)
                .setMinVolume(0)
                .setMaxVolume(100)
                .build()
        } else {
            super.getDeviceInfo()
        }
    }

    override fun getDeviceVolume(): Int =
        if (sink != null) currentVolumePercent else super.getDeviceVolume()

    override fun isDeviceMuted(): Boolean =
        if (sink != null) currentVolumePercent == 0 else super.isDeviceMuted()

    @Deprecated("Deprecated in Java")
    override fun setDeviceVolume(volume: Int) {
        val s = sink
        if (s != null) updateDacVolume(s, volume) else {
            @Suppress("DEPRECATION")
            super.setDeviceVolume(volume)
        }
    }

    override fun setDeviceVolume(volume: Int, flags: Int) {
        val s = sink
        if (s != null) updateDacVolume(s, volume) else super.setDeviceVolume(volume, flags)
    }

    @Deprecated("Deprecated in Java")
    override fun increaseDeviceVolume() {
        val s = sink
        if (s != null) updateDacVolume(s, currentVolumePercent + stepPercent) else {
            @Suppress("DEPRECATION")
            super.increaseDeviceVolume()
        }
    }

    override fun increaseDeviceVolume(flags: Int) {
        val s = sink
        if (s != null) updateDacVolume(s, currentVolumePercent + stepPercent) else super.increaseDeviceVolume(flags)
    }

    @Deprecated("Deprecated in Java")
    override fun decreaseDeviceVolume() {
        val s = sink
        if (s != null) updateDacVolume(s, currentVolumePercent - stepPercent) else {
            @Suppress("DEPRECATION")
            super.decreaseDeviceVolume()
        }
    }

    override fun decreaseDeviceVolume(flags: Int) {
        val s = sink
        if (s != null) updateDacVolume(s, currentVolumePercent - stepPercent) else super.decreaseDeviceVolume(flags)
    }

    /** Dipakai slider di Settings (lewat session command). No-op bila jalur USB tidak aktif. */
    fun setVolumePercent(percent: Int) {
        val s = sink ?: return
        updateDacVolume(s, percent)
    }

    private fun updateDacVolume(sink: UsbAudioSink, targetVolume: Int) {
        val clamped = targetVolume.coerceIn(0, 100)
        currentVolumePercent = clamped
        sink.setDacVolume(clamped)
        onDacVolumeChanged?.invoke(clamped)
        Log.d("DacVolumePlayer", "updateDacVolume: target=$targetVolume clamped=$clamped")

        val events = Player.Events(
            FlagSet.Builder().add(Player.EVENT_DEVICE_VOLUME_CHANGED).build()
        )
        sessionListeners.forEach { listener ->
            listener.onDeviceVolumeChanged(clamped, clamped == 0)
            listener.onEvents(this, events)
        }
    }

    fun syncDeviceInfoIfChanged() = syncDeviceInfo(force = false)

    fun syncDeviceInfo(force: Boolean) {
        val active = sink != null
        if (force || active != lastReportedUsbMode) {
            lastReportedUsbMode = active
            val info = deviceInfo
            val commands = availableCommands
            val vol = deviceVolume
            val muted = isDeviceMuted
            Log.d("DacVolumePlayer", "syncDeviceInfo: usbActive=$active vol=$vol playbackType=${info.playbackType}")
            val events = Player.Events(
                FlagSet.Builder()
                    .add(Player.EVENT_AVAILABLE_COMMANDS_CHANGED)
                    .add(Player.EVENT_DEVICE_INFO_CHANGED)
                    .add(Player.EVENT_DEVICE_VOLUME_CHANGED)
                    .build()
            )
            sessionListeners.forEach { listener ->
                listener.onAvailableCommandsChanged(commands)
                listener.onDeviceInfoChanged(info)
                listener.onDeviceVolumeChanged(vol, muted)
                listener.onEvents(this, events)
            }
        }
    }
}
