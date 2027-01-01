package adnsson.musicplayer.ui.components.settings

import adnsson.musicplayer.R
import adnsson.musicplayer.player.audio.ReplayGain
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.GroupPosition
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource

@Composable
internal fun ReplayGainSettings(bitPerfectActive: Boolean) {
    val context = LocalContext.current
    val prefs = remember { ReplayGain.prefs(context) }
    var enabled by remember { mutableStateOf(prefs.getBoolean(ReplayGain.KEY_ENABLED, false)) }
    var albumMode by remember { mutableStateOf(prefs.getBoolean(ReplayGain.KEY_ALBUM_MODE, false)) }

    SettingsSwitchCard(
        title = stringResource(R.string.setting_replay_gain_title),
        subtitle = stringResource(
            if (bitPerfectActive) R.string.setting_replay_gain_bit_perfect
            else R.string.setting_replay_gain_desc
        ),
        checked = enabled,
        onCheckedChange = {
            enabled = it
            prefs.edit().putBoolean(ReplayGain.KEY_ENABLED, it).apply()
        },
        position = GroupPosition.MIDDLE
    )

    if (enabled) {
        Spacer(modifier = Modifier.height(Dimens.Space2))

        SettingsSegmentedOptionCard(
            title = stringResource(R.string.setting_replay_gain_mode_title),
            subtitle = stringResource(R.string.setting_replay_gain_mode_desc),
            options = listOf(
                Triple(false, stringResource(R.string.setting_replay_gain_song), Icons.Rounded.MusicNote),
                Triple(true, stringResource(R.string.setting_replay_gain_album), Icons.Rounded.Album)
            ),
            selectedValue = albumMode,
            onSelectValue = {
                albumMode = it
                prefs.edit().putBoolean(ReplayGain.KEY_ALBUM_MODE, it).apply()
            },
            position = GroupPosition.MIDDLE
        )
    }
}
