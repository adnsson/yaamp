package adnsson.musicplayer.ui.components.library

import adnsson.musicplayer.R
import adnsson.musicplayer.model.FolderSortOption
import adnsson.musicplayer.ui.components.buttons.LibrarySortCircleButton
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.animateColor
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

internal const val VIRTUAL_STORAGE_ROOT = "/__storage_root__"

internal data class StorageVolumeEntry(
    val realPath: String,
    val label: String,
    val isPrimary: Boolean
)

@Composable
internal fun FoldersPathBar(
    rootPath: String,
    currentPath: String,
    storageVolumes: List<StorageVolumeEntry>,
    isSelectionMode: Boolean,
    songCount: Int,
    sortOption: FolderSortOption,
    isSortAscending: Boolean,
    onChangeSort: (FolderSortOption) -> Unit,
    onNavigateBack: (String) -> Unit,
    onResolveParentPath: (String) -> String,
    headerOffsetDp: Animatable<Float, *>,
    headerAlpha: Animatable<Float, *>
) {
    val canNavigateUp = currentPath != rootPath
    val navigateUpDesc = stringResource(R.string.navigate_up_desc)

    val primaryContainerColor = MaterialTheme.colorScheme.primaryContainer
    val onPrimaryContainerColor = MaterialTheme.colorScheme.onPrimaryContainer
    val secondaryContainerColor = MaterialTheme.colorScheme.secondaryContainer
    val onSecondaryContainerColor = MaterialTheme.colorScheme.onSecondaryContainer

    val headerTransition = updateTransition(
        targetState = canNavigateUp,
        label = "folder_header_transition"
    )
    val leftWidth by headerTransition.animateDp(
        transitionSpec = { spring(dampingRatio = 0.86f, stiffness = 460f) },
        label = "folder_left_slot_width"
    ) { inSubFolder -> if (inSubFolder) 42.dp else 32.dp }
    val rawSplitGap by headerTransition.animateDp(
        transitionSpec = { spring(dampingRatio = 0.86f, stiffness = 460f) },
        label = "folder_pill_split_gap"
    ) { inSubFolder -> if (inSubFolder) Dimens.Space2 else 0.dp }
    val rawInnerCorner by headerTransition.animateDp(
        transitionSpec = { spring(dampingRatio = 0.86f, stiffness = 460f) },
        label = "folder_pill_inner_corner"
    ) { inSubFolder -> if (inSubFolder) 12.dp else 0.dp }
    val rawBreadcrumbStartPadding by headerTransition.animateDp(
        transitionSpec = { spring(dampingRatio = 0.86f, stiffness = 460f) },
        label = "folder_breadcrumb_start_padding"
    ) { inSubFolder -> if (inSubFolder) Dimens.Space12 else 0.dp }
    val iconMorphProgress by headerTransition.animateFloat(
        transitionSpec = { tween(durationMillis = 240, easing = FastOutSlowInEasing) },
        label = "folder_icon_morph_progress"
    ) { inSubFolder -> if (inSubFolder) 1f else 0f }
    val breadcrumbContainerColor by headerTransition.animateColor(
        transitionSpec = { tween(durationMillis = 220, easing = FastOutSlowInEasing) },
        label = "folder_breadcrumb_bg"
    ) { inSubFolder -> if (inSubFolder) secondaryContainerColor else primaryContainerColor }
    val breadcrumbContentColor by headerTransition.animateColor(
        transitionSpec = { tween(durationMillis = 220, easing = FastOutSlowInEasing) },
        label = "folder_breadcrumb_fg"
    ) { inSubFolder -> if (inSubFolder) onSecondaryContainerColor else onPrimaryContainerColor }

    val splitGap = rawSplitGap.coerceAtLeast(0.dp)
    val innerCorner = rawInnerCorner.coerceIn(0.dp, 21.dp)
    val breadcrumbStartPadding = rawBreadcrumbStartPadding.coerceAtLeast(0.dp)

    val backButtonShape = PillEndShape(
        startRadius = 21.dp,
        endRadius = innerCorner
    )
    val breadcrumbShape = PillEndShape(
        startRadius = innerCorner,
        endRadius = 21.dp
    )

    val storageRootLabel = stringResource(R.string.storage_root)
    val internalRootLabel = stringResource(R.string.internal_storage)

    val breadcrumbs = remember(rootPath, currentPath, storageVolumes, storageRootLabel, internalRootLabel) {
        val list = mutableListOf<Pair<String, String>>()
        if (rootPath == VIRTUAL_STORAGE_ROOT) {
            list.add(storageRootLabel to VIRTUAL_STORAGE_ROOT)
            val activeVol = storageVolumes.firstOrNull { vol ->
                currentPath.equals(vol.realPath, ignoreCase = true) ||
                    currentPath.startsWith("${vol.realPath}/", ignoreCase = true)
            }
            if (activeVol != null) {
                list.add(activeVol.label to activeVol.realPath)
                if (currentPath.length > activeVol.realPath.length) {
                    val rel = currentPath.removePrefix("${activeVol.realPath}/")
                    var acc = activeVol.realPath
                    rel.split('/').filter { it.isNotEmpty() }.forEach { segment ->
                        acc = "$acc/$segment"
                        list.add(segment to acc)
                    }
                }
            }
        } else {
            val singleLabel = storageVolumes.firstOrNull()?.label ?: internalRootLabel
            list.add(singleLabel to rootPath)
            if (currentPath.length > rootPath.length) {
                val rel = currentPath.removePrefix("$rootPath/")
                var acc = rootPath
                rel.split('/').filter { it.isNotEmpty() }.forEach { segment ->
                    acc = "$acc/$segment"
                    list.add(segment to acc)
                }
            }
        }
        list
    }

    val breadcrumbScrollState = rememberScrollState()
    LaunchedEffect(breadcrumbs.size) {
        breadcrumbScrollState.animateScrollTo(breadcrumbScrollState.maxValue)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clipToBounds()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationY = headerOffsetDp.value.dp.toPx()
                    alpha = headerAlpha.value
                }
                .padding(horizontal = Dimens.Space16, vertical = Dimens.Space2)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .drawBehind {
                        val bridgeAlpha = (1f - (splitGap.value / 0.5f)).coerceIn(0f, 1f)
                        if (bridgeAlpha > 0.01f) {
                            val seamX = leftWidth.toPx()
                            drawRect(
                                color = primaryContainerColor.copy(alpha = bridgeAlpha),
                                topLeft = Offset(x = seamX - 4.dp.toPx(), y = 0f),
                                size = Size(width = 8.dp.toPx(), height = size.height)
                            )
                        }
                    }
            ) {
                Surface(
                    shape = backButtonShape,
                    color = primaryContainerColor,
                    tonalElevation = Dimens.Space1,
                    modifier = Modifier
                        .width(leftWidth)
                        .height(42.dp)
                        .clip(backButtonShape)
                        .clickable(enabled = canNavigateUp) {
                            onNavigateBack(onResolveParentPath(currentPath))
                        }
                ) {
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .padding(start = 11.dp)
                                .size(20.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Storage,
                                contentDescription = null,
                                tint = onPrimaryContainerColor,
                                modifier = Modifier
                                    .size(Dimens.Space18)
                                    .graphicsLayer {
                                        val p = iconMorphProgress
                                        alpha = (1f - p * 1.25f).coerceIn(0f, 1f)
                                        val s = 1f - 0.35f * p
                                        scaleX = s
                                        scaleY = s
                                        rotationZ = -45f * p
                                    }
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = if (canNavigateUp) navigateUpDesc else null,
                                tint = onPrimaryContainerColor,
                                modifier = Modifier
                                    .size(Dimens.Space20)
                                    .graphicsLayer {
                                        val p = iconMorphProgress
                                        alpha = ((p - 0.2f) / 0.8f).coerceIn(0f, 1f)
                                        val s = 0.65f + 0.35f * p
                                        scaleX = s
                                        scaleY = s
                                        rotationZ = 45f * (1f - p)
                                    }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(splitGap))

                Surface(
                    shape = breadcrumbShape,
                    color = breadcrumbContainerColor,
                    contentColor = breadcrumbContentColor,
                    tonalElevation = Dimens.Space1,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .animateContentSize(
                            animationSpec = spring(dampingRatio = 0.86f, stiffness = 460f)
                        )
                        .height(42.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(breadcrumbShape)
                            .padding(start = breadcrumbStartPadding, end = Dimens.Space12)
                            .horizontalScroll(breadcrumbScrollState)
                    ) {
                        breadcrumbs.forEachIndexed { index, (label, path) ->
                            val isLast = index == breadcrumbs.lastIndex
                            val itemColor = if (isLast) {
                                breadcrumbContentColor
                            } else {
                                breadcrumbContentColor.copy(alpha = 0.72f)
                            }

                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium,
                                color = itemColor,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(enabled = !isLast) { onNavigateBack(path) }
                                    .padding(horizontal = Dimens.Space4, vertical = Dimens.Space2)
                            )
                            if (!isLast) {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = breadcrumbContentColor.copy(alpha = 0.55f),
                                    modifier = Modifier.size(Dimens.Space16)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(Dimens.Space8))

            if (!isSelectionMode) {
                LibrarySortCircleButton(
                    sortOptions = listOf(
                        FolderSortOption.NAME to stringResource(R.string.sort_title),
                        FolderSortOption.SONG_COUNT to stringResource(R.string.sort_song_count),
                        FolderSortOption.DATE_ADDED to stringResource(R.string.sort_date_added)
                    ),
                    selectedSort = sortOption,
                    isSortAscending = isSortAscending,
                    onSelectSort = onChangeSort
                )
            } else {
                Text(
                    text = stringResource(R.string.songs_count_format, songCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End
                )
            }
        }
    }
}
