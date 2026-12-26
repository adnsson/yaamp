package adnsson.musicplayer.ui.components.home

import adnsson.musicplayer.model.LocalMix
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.theme.Dimens
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest

@Immutable
data class BentoSlot(
    val col: Int,
    val row: Int,
    val span: Int
)

val BENTO_5X5_PATTERNS: List<List<BentoSlot>> = listOf(
    listOf(
        BentoSlot(0, 0, 3),
        BentoSlot(3, 0, 2),
        BentoSlot(3, 2, 1), BentoSlot(4, 2, 1),
        BentoSlot(0, 3, 2),
        BentoSlot(2, 3, 1), BentoSlot(3, 3, 1), BentoSlot(4, 3, 1),
        BentoSlot(2, 4, 1), BentoSlot(3, 4, 1), BentoSlot(4, 4, 1)
    ),
    listOf(
        BentoSlot(0, 0, 2), BentoSlot(2, 0, 2), BentoSlot(4, 0, 1), BentoSlot(4, 1, 1),
        BentoSlot(0, 2, 1), BentoSlot(1, 2, 1), BentoSlot(2, 2, 1),
        BentoSlot(3, 2, 2),
        BentoSlot(0, 3, 2),
        BentoSlot(2, 3, 1), BentoSlot(2, 4, 1), BentoSlot(3, 4, 1), BentoSlot(4, 4, 1)
    ),
    listOf(
        BentoSlot(2, 0, 3),
        BentoSlot(0, 0, 2),
        BentoSlot(0, 2, 1), BentoSlot(1, 2, 1),
        BentoSlot(3, 3, 2),
        BentoSlot(0, 3, 1), BentoSlot(1, 3, 1), BentoSlot(2, 3, 1),
        BentoSlot(0, 4, 1), BentoSlot(1, 4, 1), BentoSlot(2, 4, 1)
    ),
    listOf(
        BentoSlot(0, 0, 2), BentoSlot(3, 0, 2),
        BentoSlot(2, 0, 1), BentoSlot(2, 1, 1),
        BentoSlot(0, 2, 1), BentoSlot(1, 2, 1), BentoSlot(2, 2, 1), BentoSlot(3, 2, 1), BentoSlot(4, 2, 1),
        BentoSlot(1, 3, 2),
        BentoSlot(0, 3, 1), BentoSlot(0, 4, 1), BentoSlot(3, 3, 1), BentoSlot(4, 3, 1),
        BentoSlot(3, 4, 1), BentoSlot(4, 4, 1)
    )
)

@Composable
fun BentoSuggestionsGrid5x5(
    songs: List<Song>,
    slots: List<BentoSlot>,
    onSongClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val gap: Dp = 7.dp
    BoxWithConstraints(modifier = modifier) {
        val cellSize = (maxWidth - gap * 4) / 5f
        val totalHeight = cellSize * 5f + gap * 4

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(totalHeight)
        ) {
            slots.forEachIndexed { index, slot ->
                val song = songs.getOrNull(index) ?: return@forEachIndexed
                key(song.id, slot.col, slot.row, slot.span) {
                    val itemSize = cellSize * slot.span + gap * (slot.span - 1)
                    val offsetX = (cellSize + gap) * slot.col
                    val offsetY = (cellSize + gap) * slot.row
                    val cornerRadius = when (slot.span) {
                        3 -> 22.dp
                        2 -> Dimens.Space16
                        else -> Dimens.Space12
                    }
                    val targetDecodePx = when (slot.span) {
                        3 -> 360
                        2 -> 240
                        else -> 140
                    }

                    Surface(
                        shape = RoundedCornerShape(cornerRadius),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .offset(x = offsetX, y = offsetY)
                            .size(itemSize)
                            .clip(RoundedCornerShape(cornerRadius))
                            .clickable { onSongClick(index) }
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            AsyncImage(
                                model = remember(song.albumArtUri, targetDecodePx) {
                                    ImageRequest.Builder(context)
                                        .data(song.albumArtUri)
                                        .size(targetDecodePx)
                                        .crossfade(false)
                                        .build()
                                },
                                contentDescription = song.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (slot.span >= 2) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                0.35f to Color.Transparent,
                                                1.0f to Color.Black.copy(alpha = 0.76f)
                                            )
                                        )
                                )
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(if (slot.span == 3) Dimens.Space12 else Dimens.Space8)
                                ) {
                                    Text(
                                        text = song.title,
                                        color = Color.White,
                                        style = if (slot.span == 3) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (slot.span == 3) {
                                        Text(
                                            text = song.artist,
                                            color = Color.White.copy(alpha = 0.82f),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MixCollageCard(
    mix: LocalMix,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(152.dp)
            .clip(RoundedCornerShape(Dimens.Space20))
            .clickable(onClick = onClick)
            .padding(bottom = Dimens.Space4)
    ) {
        Surface(
            shape = RoundedCornerShape(Dimens.Space20),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.size(152.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(Dimens.Space2)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)
                    ) {
                        MixQuadrantImage(uri = mix.coverUris.getOrNull(0), modifier = Modifier.weight(1f).fillMaxHeight())
                        MixQuadrantImage(uri = mix.coverUris.getOrNull(1), modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.Space2)
                    ) {
                        MixQuadrantImage(uri = mix.coverUris.getOrNull(2), modifier = Modifier.weight(1f).fillMaxHeight())
                        MixQuadrantImage(uri = mix.coverUris.getOrNull(3), modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.42f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = 0.85f)
                            )
                        )
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = Dimens.Space14, end = Dimens.Space14, bottom = Dimens.Space14)
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(15.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Spacer(modifier = Modifier.width(Dimens.Space6))
                    Text(
                        text = mix.title,
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(Dimens.Space8))
        Text(
            text = mix.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = Dimens.Space6)
        )
        Spacer(modifier = Modifier.height(Dimens.Space2))
        Text(
            text = mix.subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = Dimens.Space6, end = Dimens.Space6, bottom = Dimens.Space6)
        )
    }
}

@Composable
internal fun MixQuadrantImage(
    uri: Uri?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
            modifier = Modifier.size(Dimens.Space20)
        )
        if (uri != null) {
            AsyncImage(
                model = remember(uri) {
                    ImageRequest.Builder(context)
                        .data(uri)
                        .size(160)
                        .crossfade(false)
                        .build()
                },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
