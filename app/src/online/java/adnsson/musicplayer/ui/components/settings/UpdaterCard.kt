package adnsson.musicplayer.ui.components.settings

import adnsson.musicplayer.R
import adnsson.musicplayer.data.update.AppUpdater
import adnsson.musicplayer.util.GroupPosition
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch

internal const val hasOnlineServices = true

@Composable
internal fun UpdaterCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var update by remember { mutableStateOf<AppUpdater.Update?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<Int?>(null) }

    AboutRow(
        icon = Icons.Rounded.SystemUpdate,
        position = GroupPosition.MIDDLE,
        title = update?.let { stringResource(R.string.update_install_format, it.version) }
            ?: stringResource(R.string.update_check),
        subtitle = stringResource(status ?: R.string.update_desc),
        onClick = {
            if (!busy) scope.launch {
                busy = true
                val pending = update
                status = if (pending == null) R.string.update_checking else R.string.update_downloading
                runCatching {
                    if (pending == null) {
                        update = AppUpdater.check(context)
                        status = if (update == null) R.string.update_latest else R.string.update_found
                    } else {
                        AppUpdater.install(context, pending)
                        status = R.string.update_confirm
                    }
                }.onFailure { status = R.string.update_failed }
                busy = false
            }
        }
    )
}
