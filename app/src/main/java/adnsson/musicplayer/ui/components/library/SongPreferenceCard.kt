package adnsson.musicplayer.ui.components.library

import adnsson.musicplayer.util.formatDuration
import adnsson.musicplayer.ui.components.artwork.LocalArtworkRevision
import adnsson.musicplayer.ui.components.artwork.withArtworkRevision
import adnsson.musicplayer.ui.components.player.MiniEqualizerVisualizer
import adnsson.musicplayer.ui.components.sheet.ExpressiveActionBottomSheet
import adnsson.musicplayer.ui.components.sheet.SheetMenuAction
import adnsson.musicplayer.R
import adnsson.musicplayer.data.artwork.ArtworkResolver
import adnsson.musicplayer.data.audio.AudioQualityIndex
import adnsson.musicplayer.data.audio.AudioQualityTier
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.GroupPosition
import android.net.Uri
import android.util.LruCache
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.palette.graphics.Palette
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val LocalOpenSongDetail = compositionLocalOf<((Song) -> Unit)?> { null }

private val coverSwatchCache = LruCache<Long, Int>(48)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongPreferenceCard(
    song: Song,
    position: GroupPosition = GroupPosition.SINGLE,
    trackNumber: Int? = null,
    isCurrent: Boolean = false,
    isPlaying: Boolean = true,
    isHighlightedPulse: Boolean = false,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    isFavorite: Boolean = false,
    isPinnedToHome: Boolean = false,
    containerColor: Color? = null,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
    onPinToHome: (() -> Unit)? = null,
    onDeleteFromDevice: (() -> Unit)? = null,
    trailingContent: (@Composable RowScope.() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onTogglePlayPause: (() -> Unit)? = null,
    /** Ketuk kartu membuka detail lagu, tombol kanan memutar, tekan lama membuka opsi. */
    detailOnClick: Boolean = false,
    onSelect: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val isDark = isSystemInDarkTheme()
    val openSongDetail = LocalOpenSongDetail.current

    var extractedCoverColor by remember(song.id, isCurrent) {
        mutableStateOf(
            if (isCurrent) coverSwatchCache.get(song.id)?.let { Color(it) } else null
        )
    }

    val qualityTier by remember(song.id, song.bitrate, song.sizeBytes, song.mimeType) {
        derivedStateOf { AudioQualityIndex.tierFor(song) }
    }

    LaunchedEffect(isCurrent, song.id, song.albumArtUri, song.filePath, song.sizeBytes) {
        if (isCurrent && extractedCoverColor == null && song.albumArtUri != Uri.EMPTY) {
            val cached = coverSwatchCache.get(song.id)
            if (cached != null) {
                extractedCoverColor = Color(cached)
            } else {
                val color = withContext(Dispatchers.IO) {
                    try {
                        val bmp = ArtworkResolver.loadBitmap(context, song.albumArtUri, 192)
                        val swatch = bmp?.takeIf { !it.isRecycled }?.let { validBmp ->
                            val palette = Palette.from(validBmp).maximumColorCount(6).generate()
                            palette.vibrantSwatch ?: palette.dominantSwatch ?: palette.mutedSwatch
                        }
                        if (swatch != null) {
                            coverSwatchCache.put(song.id, swatch.rgb)
                            Color(swatch.rgb)
                        } else null
                    } catch (e: Exception) {
                        android.util.Log.w("MusicPlayer.SongPreferenceCard", "Handled exception", e)
                        null
                    }
                }
                if (color != null) {
                    extractedCoverColor = color
                }
            }
        }
    }

    val targetTopStart = if (isCurrent) 34.dp else when (position) {
        GroupPosition.SINGLE, GroupPosition.TOP -> Dimens.Space20
        GroupPosition.MIDDLE, GroupPosition.BOTTOM -> Dimens.Space4
    }
    val targetTopEnd = if (isCurrent) 34.dp else when (position) {
        GroupPosition.SINGLE, GroupPosition.TOP -> Dimens.Space20
        GroupPosition.MIDDLE, GroupPosition.BOTTOM -> Dimens.Space4
    }
    val targetBottomStart = if (isCurrent) 34.dp else when (position) {
        GroupPosition.SINGLE, GroupPosition.BOTTOM -> Dimens.Space20
        GroupPosition.TOP, GroupPosition.MIDDLE -> Dimens.Space4
    }
    val targetBottomEnd = if (isCurrent) 34.dp else when (position) {
        GroupPosition.SINGLE, GroupPosition.BOTTOM -> Dimens.Space20
        GroupPosition.TOP, GroupPosition.MIDDLE -> Dimens.Space4
    }

    val animTopStart by animateDpAsState(targetTopStart, spring(dampingRatio = 0.75f, stiffness = 360f), label = "card_ts")
    val animTopEnd by animateDpAsState(targetTopEnd, spring(dampingRatio = 0.75f, stiffness = 360f), label = "card_te")
    val animBottomStart by animateDpAsState(targetBottomStart, spring(dampingRatio = 0.75f, stiffness = 360f), label = "card_bs")
    val animBottomEnd by animateDpAsState(targetBottomEnd, spring(dampingRatio = 0.75f, stiffness = 360f), label = "card_be")
    val verticalGap by animateDpAsState(if (isCurrent) Dimens.Space4 else 1.dp, tween(240), label = "card_vpad")

    val shape = RoundedCornerShape(
        topStart = animTopStart,
        topEnd = animTopEnd,
        bottomStart = animBottomStart,
        bottomEnd = animBottomEnd
    )

    var showOptionsSheet by remember { mutableStateOf(false) }
    val hasOptions = !isSelectionMode && (
        onPlayNext != null ||
            onAddToQueue != null ||
            onAddToPlaylist != null ||
            onToggleFavorite != null ||
            onPinToHome != null ||
            onDeleteFromDevice != null ||
            onSelect != null
        )

    val dynamicCurrentBg = extractedCoverColor?.let { raw ->
        if (isDark) {
            lerp(MaterialTheme.colorScheme.surfaceContainerHigh, raw, 0.36f)
        } else {
            lerp(MaterialTheme.colorScheme.surfaceContainerLow, raw, 0.24f)
        }
    }

    val dynamicAccentTint = extractedCoverColor?.let { raw ->
        if (isDark) lerp(raw, Color.White, 0.42f) else lerp(raw, Color.Black, 0.35f)
    }

    val resolvedContainerColor = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer
        isCurrent -> dynamicCurrentBg ?: MaterialTheme.colorScheme.secondaryContainer
        containerColor != null -> containerColor
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }

    val activeTitleColor = when {
        isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
        isCurrent -> dynamicAccentTint ?: MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }

    val activeSubtitleColor = when {
        isCurrent && dynamicAccentTint != null -> dynamicAccentTint.copy(alpha = 0.78f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val favoriteBadgeTint = when {
        isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
        isCurrent -> dynamicAccentTint ?: MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.primary
    }

    val pulseBorderWidth by animateDpAsState(
        targetValue = if (isHighlightedPulse) 2.5.dp else 0.dp,
        animationSpec = tween(250),
        label = "pulse_border_w"
    )

    val showPlayButton = detailOnClick && !isSelectionMode && trailingContent == null

    val hasTrailingActions = showPlayButton ||
        (isCurrent && onTogglePlayPause != null) ||
        trailingContent != null ||
        isSelectionMode ||
        hasOptions ||
        isFavorite

    Surface(
        shape = shape,
        color = resolvedContainerColor,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.Space16, vertical = verticalGap)
            .clip(shape)
            .then(
                when {
                    isSelected -> Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, shape)
                    pulseBorderWidth > 0.dp -> Modifier.border(
                        pulseBorderWidth,
                        dynamicAccentTint ?: MaterialTheme.colorScheme.primary,
                        shape
                    )
                    else -> Modifier
                }
            )
            .combinedClickable(
                onClick = {
                    if (detailOnClick && !isSelectionMode && openSongDetail != null) {
                        openSongDetail(song)
                    } else {
                        onClick()
                    }
                },
                onLongClick = onLongClick ?: if (detailOnClick && hasOptions) {
                    { showOptionsSheet = true }
                } else {
                    null
                }
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(
                start = Dimens.Space12,
                end = if (hasTrailingActions) Dimens.Space8 else Dimens.Space12,
                top = Dimens.Space10,
                bottom = Dimens.Space10
            )
        ) {
            if (trackNumber != null) {
                Text(
                    text = "$trackNumber",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (isCurrent) (dynamicAccentTint ?: MaterialTheme.colorScheme.primary) else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(Dimens.Space28)
                )
                Spacer(modifier = Modifier.width(Dimens.Space8))
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(if (isCurrent) CircleShape else RoundedCornerShape(Dimens.Space10))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .then(
                        if (!isSelectionMode && openSongDetail != null) {
                            Modifier.clickable { openSongDetail(song) }
                        } else {
                            Modifier
                        }
                    )
            ) {
                val artPx = remember(density) {
                    with(density) { 48.dp.roundToPx() }.coerceAtLeast(192)
                }
                val artRevision = LocalArtworkRevision.current
                val artCacheKey = remember(song.id, song.albumArtUri, song.filePath, song.sizeBytes, artPx, artRevision) {
                    "song_art_${song.id}_${song.filePath.hashCode()}_${song.sizeBytes}_${artPx}_$artRevision"
                }
                AsyncImage(
                    model = remember(context, song.albumArtUri, artCacheKey, artPx) {
                        ImageRequest.Builder(context)
                            .data(song.albumArtUri.withArtworkRevision(artRevision))
                            .memoryCacheKey(artCacheKey)
                            .diskCacheKey(artCacheKey)
                            .size(Size(artPx, artPx))
                            .crossfade(false)
                            .build()
                    },
                    contentDescription = song.album,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (isCurrent) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(resolvedContainerColor.copy(alpha = 0.72f))
                    ) {
                        MiniEqualizerVisualizer(
                            isPlaying = isPlaying,
                            barColor = dynamicAccentTint ?: MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(Dimens.Space14))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                        color = activeTitleColor,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .basicMarquee(iterations = Int.MAX_VALUE)
                    )
                }
                Spacer(modifier = Modifier.height(Dimens.Space2))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    qualityTier?.let { tier ->
                        AudioQualityBadge(
                            tier = tier,
                            accentColor = favoriteBadgeTint,
                            subduedColor = activeSubtitleColor
                        )
                        Spacer(modifier = Modifier.width(Dimens.Space6))
                    }
                    Text(
                        text = "${song.artist} / ${song.album}",
                        style = MaterialTheme.typography.bodySmall,
                        color = activeSubtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(Dimens.Space6))
                    Text(
                        text = formatDuration(song.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = activeSubtitleColor,
                        maxLines = 1
                    )
                }
            }

            if (hasTrailingActions) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.Space4),
                    modifier = Modifier.padding(start = Dimens.Space6)
                ) {
                    if (isFavorite) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .then(
                                    if (onToggleFavorite != null && !isSelectionMode) {
                                        Modifier.clickable(onClick = onToggleFavorite)
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Favorite,
                                contentDescription = stringResource(R.string.favorites_section_title),
                                tint = favoriteBadgeTint,
                                modifier = Modifier.size(Dimens.StatusIcon)
                            )
                        }
                    }

                    if (showPlayButton || (isCurrent && onTogglePlayPause != null)) {
                        val showPause = isCurrent && isPlaying
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .combinedClickable(
                                    onClick = {
                                        if (isCurrent && onTogglePlayPause != null) onTogglePlayPause() else onClick()
                                    }
                                )
                        ) {
                            Icon(
                                imageVector = if (showPause) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.play_pause_desc),
                                tint = dynamicAccentTint ?: MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(Dimens.Space26)
                            )
                        }
                    }

                    if (trailingContent != null) {
                        trailingContent()
                    }

                    if (isSelectionMode) {
                        Icon(
                            imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = Dimens.Space6)
                        )
                    } else if (hasOptions && !detailOnClick) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .combinedClickable(onClick = { showOptionsSheet = true })
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.more_options_desc),
                                tint = if (isCurrent && dynamicAccentTint != null) dynamicAccentTint else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showOptionsSheet) {
        val favoriteLabel = stringResource(
            if (isFavorite) R.string.remove_from_favorites_action
            else R.string.add_to_favorites_action
        )
        val pinLabel = stringResource(
            if (isPinnedToHome) R.string.unpin_from_home_action
            else R.string.pin_to_home_action
        )
        val selectLabel = stringResource(R.string.select_action)
        val sheetActions = buildList {
            if (onSelect != null) {
                add(
                    SheetMenuAction(
                        label = selectLabel,
                        icon = Icons.Rounded.CheckCircle,
                        onClick = onSelect
                    )
                )
            }
            if (onPlayNext != null) {
                add(
                    SheetMenuAction(
                        label = stringResource(R.string.play_next_action),
                        icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                        onClick = onPlayNext
                    )
                )
            }
            if (onAddToQueue != null) {
                add(
                    SheetMenuAction(
                        label = stringResource(R.string.add_to_queue_action),
                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        onClick = onAddToQueue
                    )
                )
            }
            if (onAddToPlaylist != null) {
                add(
                    SheetMenuAction(
                        label = stringResource(R.string.add_to_playlist_action),
                        icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        onClick = onAddToPlaylist
                    )
                )
            }
            if (onToggleFavorite != null) {
                add(
                    SheetMenuAction(
                        label = favoriteLabel,
                        icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        onClick = onToggleFavorite
                    )
                )
            }
            if (onPinToHome != null) {
                add(
                    SheetMenuAction(
                        label = pinLabel,
                        icon = Icons.Rounded.PushPin,
                        onClick = onPinToHome
                    )
                )
            }
            if (onDeleteFromDevice != null) {
                add(
                    SheetMenuAction(
                        label = stringResource(R.string.delete_from_device_action),
                        icon = Icons.Rounded.DeleteForever,
                        isDestructive = true,
                        onClick = onDeleteFromDevice
                    )
                )
            }
        }
        ExpressiveActionBottomSheet(
            title = song.title,
            actions = sheetActions,
            onDismiss = { showOptionsSheet = false }
        )
    }
}

@Composable
private fun AudioQualityBadge(
    tier: AudioQualityTier,
    accentColor: Color,
    subduedColor: Color
) {
    val badgeShape = RoundedCornerShape(4.dp)
    val bgColor = when {
        tier.isHighTier -> accentColor.copy(alpha = 0.14f)
        tier == AudioQualityTier.HD -> accentColor.copy(alpha = 0.09f)
        else -> subduedColor.copy(alpha = 0.10f)
    }
    val borderColor = when {
        tier.isHighTier -> accentColor.copy(alpha = 0.45f)
        tier == AudioQualityTier.HD -> accentColor.copy(alpha = 0.25f)
        else -> subduedColor.copy(alpha = 0.22f)
    }
    val textColor = when {
        tier.isHighTier -> accentColor
        tier == AudioQualityTier.HD -> accentColor.copy(alpha = 0.90f)
        else -> subduedColor.copy(alpha = 0.85f)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(badgeShape)
            .background(bgColor)
            .border(width = 0.75.dp, color = borderColor, shape = badgeShape)
            .padding(horizontal = 4.5.dp, vertical = 1.dp)
    ) {
        Text(
            text = tier.label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.sp,
                lineHeight = 11.sp,
                letterSpacing = 0.3.sp
            ),
            fontWeight = if (tier.isHighTier) FontWeight.ExtraBold else FontWeight.Bold,
            color = textColor,
            maxLines = 1
        )
    }
}
