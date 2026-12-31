package adnsson.musicplayer.data.storage

import android.os.storage.StorageVolume
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.content.Context
import android.os.Environment
import android.os.storage.StorageManager

enum class StorageKind { INTERNAL, SD_CARD, USB }

data class StorageRoot(val path: String, val kind: StorageKind, val description: String)

/** Penyimpanan yang sedang terpasang, urut: internal, kartu SD, USB. */
fun mountedStorageRoots(context: Context): List<StorageRoot> {
    val manager = context.getSystemService(StorageManager::class.java) ?: return emptyList()
    return manager.storageVolumes.mapNotNull { volume ->
        if (volume.state != Environment.MEDIA_MOUNTED &&
            volume.state != Environment.MEDIA_MOUNTED_READ_ONLY
        ) return@mapNotNull null
        val path = volume.directory?.absolutePath?.trimEnd('/') ?: return@mapNotNull null
        // Android tidak menyediakan jenis volume, jadi USB dikenali dari deskripsinya.
        val description = volume.getDescription(context)
        val kind = when {
            volume.isPrimary -> StorageKind.INTERNAL
            description.contains("usb", ignoreCase = true) ||
                description.contains("otg", ignoreCase = true) -> StorageKind.USB
            else -> StorageKind.SD_CARD
        }
        StorageRoot(path, kind, description.orEmpty().trim())
    }.sortedBy { it.kind }
}

fun String.isInStorage(root: String): Boolean =
    equals(root, ignoreCase = true) || startsWith("$root/", ignoreCase = true)

/** Daftar penyimpanan terpasang yang ikut berubah saat kartu SD atau OTG dipasang/dicabut. */
@Composable
fun rememberStorageRoots(context: Context): List<StorageRoot> {
    var roots by remember { mutableStateOf(mountedStorageRoots(context)) }
    DisposableEffect(context) {
        val manager = context.getSystemService(StorageManager::class.java)
        val callback = object : StorageManager.StorageVolumeCallback() {
            override fun onStateChanged(volume: StorageVolume) {
                roots = mountedStorageRoots(context)
            }
        }
        manager?.registerStorageVolumeCallback(context.mainExecutor, callback)
        onDispose { manager?.unregisterStorageVolumeCallback(callback) }
    }
    return roots
}
