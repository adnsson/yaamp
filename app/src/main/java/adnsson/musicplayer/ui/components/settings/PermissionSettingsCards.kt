package adnsson.musicplayer.ui.components.settings

import adnsson.musicplayer.R
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.GroupPosition
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

private fun hasAudioPermission(context: Context): Boolean {
    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}

private fun canInstallPackages(context: Context): Boolean =
    hasOnlineServices && context.packageManager.canRequestPackageInstalls()

/** Daftar izin aplikasi beserta statusnya; status dibaca ulang saat kembali dari pengaturan sistem. */
@Composable
internal fun PermissionSettingsCards(
    hasAllFilesAccess: Boolean,
    onOpenStorageAccess: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var audioGranted by remember { mutableStateOf(hasAudioPermission(context)) }
    var notificationGranted by remember {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }

    // Hanya versi online yang meminta izin ini; versi offline tidak mendeklarasikannya.
    var installGranted by remember { mutableStateOf(canInstallPackages(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                audioGranted = hasAudioPermission(context)
                installGranted = canInstallPackages(context)
                notificationGranted = NotificationManagerCompat.from(context).areNotificationsEnabled()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    @Composable
    fun status(granted: Boolean) = stringResource(
        if (granted) R.string.setting_all_files_granted else R.string.setting_all_files_not_granted
    )

    SettingsStatusActionCard(
        title = stringResource(R.string.setting_permission_audio_title),
        subtitle = stringResource(R.string.setting_permission_audio_desc),
        statusText = status(audioGranted),
        statusGranted = audioGranted,
        onClick = {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
            )
        },
        position = GroupPosition.MIDDLE
    )
    Spacer(modifier = Modifier.height(Dimens.Space2))
    SettingsStatusActionCard(
        title = stringResource(R.string.setting_permission_notification_title),
        subtitle = stringResource(R.string.setting_permission_notification_desc),
        statusText = status(notificationGranted),
        statusGranted = notificationGranted,
        onClick = {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            )
        },
        position = GroupPosition.MIDDLE
    )
    Spacer(modifier = Modifier.height(Dimens.Space2))
    SettingsStatusActionCard(
        title = stringResource(R.string.setting_all_files_title),
        subtitle = stringResource(R.string.setting_all_files_desc),
        statusText = status(hasAllFilesAccess),
        statusGranted = hasAllFilesAccess,
        onClick = onOpenStorageAccess,
        position = GroupPosition.MIDDLE
    )
    if (hasOnlineServices) {
        Spacer(modifier = Modifier.height(Dimens.Space2))
        SettingsStatusActionCard(
            title = stringResource(R.string.setting_permission_install_title),
            subtitle = stringResource(R.string.setting_permission_install_desc),
            statusText = status(installGranted),
            statusGranted = installGranted,
            onClick = {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.fromParts("package", context.packageName, null)
                    )
                )
            },
            position = GroupPosition.MIDDLE
        )
    }
}
