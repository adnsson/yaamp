package adnsson.musicplayer.player.audio

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class UsbDacStatus(
    val isConnected: Boolean = false,
    val productName: String? = null,
    val vendorId: Int = 0,
    val productId: Int = 0
)

/**
 * Sumber tunggal untuk status koneksi USB DAC di UI.
 * Tidak melakukan klaim device — itu tugas UsbAudioSink (decent-player).
 * Hanya membaca UsbManager untuk keperluan tampilan.
 */
class UsbDacStatusProvider(private val context: Context) {

    companion object {
        fun isAudioDevice(dev: UsbDevice): Boolean {
            if (dev.deviceClass == UsbConstants.USB_CLASS_AUDIO) return true
            for (c in 0 until dev.configurationCount) {
                val cfg = dev.getConfiguration(c)
                for (i in 0 until cfg.interfaceCount) {
                    if (cfg.getInterface(i).interfaceClass == UsbConstants.USB_CLASS_AUDIO) {
                        return true
                    }
                }
            }
            return false
        }
    }

    private val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
    private val _status = MutableStateFlow(scan())
    val status: StateFlow<UsbDacStatus> = _status.asStateFlow()

    fun refresh(): UsbDacStatus {
        val latest = scan()
        _status.value = latest
        return latest
    }

    fun isConnected(): Boolean = _status.value.isConnected

    fun findDevice(): UsbDevice? {
        return usbManager.deviceList.values.firstOrNull { isAudioDevice(it) }
    }

    private fun scan(): UsbDacStatus {
        val audioDevice = findDevice() ?: return UsbDacStatus()

        val name = audioDevice.productName?.takeIf { it.isNotBlank() }
            ?: audioDevice.manufacturerName?.takeIf { it.isNotBlank() }
            ?: "USB Audio Device"

        return UsbDacStatus(
            isConnected = true,
            productName = name,
            vendorId = audioDevice.vendorId,
            productId = audioDevice.productId
        )
    }
}
