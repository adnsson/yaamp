package adnsson.musicplayer.player.audio

import android.media.AudioFormat
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Status jalur audio USB bit-perfect (driver native decent-player) untuk UI.
 *
 * isEnabled          : switch di Settings menyala
 * isUsbConnected     : ada USB DAC (UAC) terdeteksi
 * isBitPerfectActive : jalur native benar-benar aktif dan sedang mengirim audio ke DAC
 */
data class BitPerfectStatus(
    val isEnabled: Boolean = false,
    val isUsbConnected: Boolean = false,
    val usbDeviceName: String? = null,
    val isBitPerfectActive: Boolean = false,
    val negotiatedSampleRateHz: Int = 0,
    val negotiatedEncoding: Int = AudioFormat.ENCODING_INVALID,
    val statusReason: String = "System mixer"
)

/**
 * Status mesin audio yang dipublikasikan MusicPlaybackService (satu proses dengan UI)
 * dan dibaca PlayerController untuk membentuk [BitPerfectStatus].
 */
object UsbAudioEngineState {
    val dac = MutableStateFlow(UsbDacStatus())

    /** true bila player saat ini dibangun dengan UsbAudioSink (jalur USB), false = jalur default. */
    val usbPathActive = MutableStateFlow(false)

    /** UsbAudioSink.isNativeEngineActive: mesin native sedang aktif mengirim audio ke DAC. */
    val nativeActive = MutableStateFlow(false)

    /** Alasan jalur USB belum bisa dipakai (mis. izin USB belum diberikan), null bila tidak ada kendala. */
    val blockReason = MutableStateFlow<String?>(null)

    /** true bila DAC yang sedang dipakai punya kontrol volume hardware (UsbAudioSink.hasHardwareVolume). */
    val hasHardwareVolume = MutableStateFlow(false)

    /** Volume DAC 0..100 (default 35). Dipakai atenuasi digital bila DAC tanpa volume hardware. */
    val dacVolumePercent = MutableStateFlow(35)
}
