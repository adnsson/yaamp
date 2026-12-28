package adnsson.musicplayer.ui.components.sheet

import adnsson.musicplayer.R
import adnsson.musicplayer.ui.components.feedback.ExpressiveLoadingIndicator
import adnsson.musicplayer.ui.components.lyrics.LyricCandidate
import adnsson.musicplayer.ui.components.lyrics.LyricsSearchState
import adnsson.musicplayer.ui.components.lyrics.ProviderFetchState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LyricsProviderSheet(
    search: LyricsSearchState,
    onSelect: (LyricCandidate) -> Unit,
    onDismiss: () -> Unit,
    enabled: Boolean = true,
    canDismiss: Boolean = enabled
) {
    ModalBottomSheet(
        onDismissRequest = { if (canDismiss) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        LaunchedEffect(search) { search.search() }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.lyrics_choose_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${search.song.title} · ${search.song.artist}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (search.isScanning) {
                    ExpressiveLoadingIndicator(
                        size = 28.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            AnimatedVisibility(visible = search.isScanning, enter = fadeIn(), exit = fadeOut()) {
                Text(
                    text = search.activeProvider?.let {
                        stringResource(R.string.lyrics_searching_provider, it.label)
                    } ?: stringResource(R.string.lyrics_searching),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            search.providers.forEach { provider ->
                val state = search.states[provider] ?: ProviderFetchState.IDLE
                val candidate: LyricCandidate? = search.candidates[provider]
                val isAvailable = state == ProviderFetchState.FOUND && candidate != null
                val isLoading = state == ProviderFetchState.LOADING

                val cardColor = when {
                    isAvailable -> MaterialTheme.colorScheme.surfaceContainerHigh
                    isLoading -> MaterialTheme.colorScheme.surfaceContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.65f)
                }

                Surface(
                    color = cardColor,
                    shape = RoundedCornerShape(22.dp),
                    border = if (isAvailable) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(enabled = isAvailable && enabled) {
                        candidate?.let(onSelect)
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = provider.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isAvailable || isLoading) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                    }
                                )
                                if (candidate != null && candidate.isSynced) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = CircleShape
                                    ) {
                                        Text(
                                            text = stringResource(R.string.lyrics_synced_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            val subtitle = when (state) {
                                ProviderFetchState.FOUND -> stringResource(
                                    R.string.lyrics_lines_tap_preview,
                                    candidate?.parsedLines?.size ?: 0
                                )
                                ProviderFetchState.LOADING -> stringResource(R.string.lyrics_searching)
                                ProviderFetchState.EMPTY, ProviderFetchState.IDLE ->
                                stringResource(R.string.lyrics_provider_empty)
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isAvailable) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                }
                            )
                        }

                        when {
                            isAvailable -> {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = stringResource(R.string.cd_preview_lyrics),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            isLoading -> {
                                ExpressiveLoadingIndicator(
                                    size = 22.dp,
                                    color = MaterialTheme.colorScheme.secondary,
                                    isAnimating = true
                                )
                            }
                        }
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
            ) {
                FilledTonalButton(
                    onClick = onDismiss,
                    enabled = !search.isScanning && enabled,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(ButtonDefaults.IconSize)
                    )
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(text = stringResource(R.string.btn_cancel), maxLines = 1)
                }
                Button(
                    onClick = { search.search(forceRefresh = true) },
                    enabled = !search.isScanning && enabled,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(ButtonDefaults.IconSize)
                    )
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(text = stringResource(R.string.btn_refresh), maxLines = 1)
                }
            }
        }
    }
}
