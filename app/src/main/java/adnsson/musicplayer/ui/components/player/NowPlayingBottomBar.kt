package adnsson.musicplayer.ui.components.player

import adnsson.musicplayer.R
import adnsson.musicplayer.ui.components.buttons.SpinningIconButton
import adnsson.musicplayer.ui.components.player.CoupledUtilityControls
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

@Composable
internal fun NowPlayingBottomBar(
    colors: NowPlayingControlColors,
    isEqEnabled: Boolean,
    isShuffle: Boolean,
    repeatMode: Int,
    isSleepActive: Boolean,
    onOpenEqualizer: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenLyrics: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            shape = RoundedCornerShape(Dimens.Space14),
            color = if (isEqEnabled) colors.activeBg else colors.inactiveBg
        ) {
            SpinningIconButton(
                icon = Icons.Rounded.GraphicEq,
                contentDescription = stringResource(R.string.equalizer_title),
                onClick = onOpenEqualizer,
                tint = if (isEqEnabled) colors.activeTint else colors.inactiveTint
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        CoupledUtilityControls(
            isShuffle = isShuffle,
            repeatMode = repeatMode,
            isSleepActive = isSleepActive,
            activeBg = colors.activeBg,
            inactiveBg = colors.inactiveBg,
            activeTint = colors.activeTint,
            inactiveTint = colors.inactiveTint,
            onToggleShuffle = onToggleShuffle,
            onCycleRepeat = onCycleRepeat,
            onOpenSleepTimer = onOpenSleepTimer
        )

        Spacer(modifier = Modifier.weight(1f))

        Surface(
            shape = RoundedCornerShape(Dimens.Space14),
            color = colors.inactiveBg
        ) {
            SpinningIconButton(
                icon = Icons.Rounded.Lyrics,
                contentDescription = stringResource(R.string.settings_section_lyrics),
                onClick = onOpenLyrics,
                tint = colors.inactiveTint
            )
        }
    }
}
