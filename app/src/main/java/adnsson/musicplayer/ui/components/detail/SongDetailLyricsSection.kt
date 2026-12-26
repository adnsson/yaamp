package adnsson.musicplayer.ui.components.detail

import adnsson.musicplayer.ui.components.feedback.ExpressiveLoadingIndicator
import adnsson.musicplayer.R
import adnsson.musicplayer.data.lyrics.LyricLine
import adnsson.musicplayer.ui.components.detail.DetailSectionCard
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** Kartu lirik; null berarti masih dimuat. */
@Composable
internal fun SongDetailLyricsSection(lyricLines: List<LyricLine>?) {
    DetailSectionCard(
        title = stringResource(R.string.detail_section_lyrics)
    ) {
        val lines = lyricLines
        when {
            lines == null -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Dimens.Space16)
                ) {
                    ExpressiveLoadingIndicator(size = 28.dp)
                }
            }
            lines.isEmpty() -> {
                Text(
                    text = stringResource(R.string.lyrics_not_found),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = Dimens.Space8)
                )
            }
            else -> {
                Column(
                    verticalArrangement = Arrangement.spacedBy(Dimens.Space8),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    lines.forEach { line ->
                        if (line.text.isNotBlank()) {
                            Text(
                                text = line.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}
