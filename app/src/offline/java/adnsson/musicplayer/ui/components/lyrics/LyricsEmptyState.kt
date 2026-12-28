package adnsson.musicplayer.ui.components.lyrics

import adnsson.musicplayer.R
import adnsson.musicplayer.ui.components.feedback.ScallopEmptyStateBadge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

@Composable
fun LyricsEmptyState() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxSize()
    ) {
        ScallopEmptyStateBadge(
            message = stringResource(R.string.lyrics_not_found),
            icon = Icons.Rounded.Lyrics
        )
    }
}
