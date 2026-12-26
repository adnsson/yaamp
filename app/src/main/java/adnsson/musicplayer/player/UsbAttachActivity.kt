package adnsson.musicplayer.player

import adnsson.musicplayer.player.audio.UsbDacStatusProvider
import android.app.Activity
import android.content.Intent
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle

/**
 * Activity transparan tanpa tampilan untuk menangkap event USB_DEVICE_ATTACHED
 * saat proses aplikasi sedang tertutup total, lalu meneruskannya ke MusicPlaybackService.
 */
class UsbAttachActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleUsbAttachIntent(intent)
        finishSilently()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleUsbAttachIntent(intent)
        finishSilently()
    }

    private fun handleUsbAttachIntent(intent: Intent?) {
        if (intent?.action != UsbManager.ACTION_USB_DEVICE_ATTACHED) return

        val device: UsbDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
        }

        if (device != null && UsbDacStatusProvider.isAudioDevice(device)) {
            val serviceIntent = Intent(this, MusicPlaybackService::class.java).apply {
                action = MusicPlaybackService.ACTION_USB_ATTACHED_FROM_SYSTEM
                putExtra(UsbManager.EXTRA_DEVICE, device)
            }
            try {
                startService(serviceIntent)
            } catch (e: Exception) {
                android.util.Log.w("MusicPlayer.UsbAttachActivity", "Handled exception", e)
            }
        }
    }

    private fun finishSilently() {
        finish()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}
