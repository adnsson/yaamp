package adnsson.musicplayer.ui.tabs

import adnsson.musicplayer.R
import adnsson.musicplayer.model.CategoryBucket
import adnsson.musicplayer.ui.components.buttons.MultiIconPillGroup
import adnsson.musicplayer.ui.components.buttons.PillIconAction
import adnsson.musicplayer.ui.components.feedback.ScallopEmptyStateBadge
import adnsson.musicplayer.ui.components.library.InlineLibrarySearchBar
import adnsson.musicplayer.ui.components.library.SearchReveal
import adnsson.musicplayer.ui.components.library.rememberHeaderEntrance
import adnsson.musicplayer.ui.components.scroll.PillScrollbar
import adnsson.musicplayer.ui.components.search.quantityText
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.groupCardShape
import adnsson.musicplayer.util.groupPositionFor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Isi tab Genre dan Tahun. */
@Composable
fun CategoryTabContent(
    categories: List<CategoryBucket>,
    categoryIcon: ImageVector,
    emptyMessage: String,
    isSortAscending: Boolean,
    onToggleSort: () -> Unit,
    onSelectCategory: (CategoryBucket) -> Unit,
    listState: LazyListState,
    isFilterOpen: Boolean,
    onCloseFilter: () -> Unit,
    hasMiniPlayer: Boolean,
    isTabSelected: Boolean
) {
    val header = rememberHeaderEntrance(isTabSelected)
    var query by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(isFilterOpen) {
        if (!isFilterOpen) query = ""
    }
    BackHandler(enabled = isFilterOpen) {
        query = ""
        onCloseFilter()
    }

    val shown = remember(categories, query) {
        val q = query.trim()
        if (q.isEmpty()) categories else categories.filter { it.label.contains(q, ignoreCase = true) }
    }
    val labels = remember(shown) {
        listOf(shown.firstOrNull()?.label ?: "#") + shown.map { it.label }
    }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(modifier = Modifier.fillMaxSize()) {
        SearchReveal(isFilterOpen) {
            InlineLibrarySearchBar(
                searchQuery = query,
                onSearchQueryChange = { query = it }
            )
        }
        Box(modifier = Modifier.weight(1f)) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(bottom = navBottom + if (hasMiniPlayer) 172.dp else 96.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "category_toolbar") {
                    Box(
                        contentAlignment = Alignment.CenterEnd,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clipToBounds()
                            .graphicsLayer {
                                translationY = header.offsetDp.value.dp.toPx()
                                alpha = header.alpha.value
                            }
                            .padding(
                                start = Dimens.Space16,
                                end = Dimens.Space16,
                                top = Dimens.Space6,
                                // Saat kosong, samakan tinggi header dengan tab Songs/Artists.
                                bottom = if (shown.isEmpty()) Dimens.Space6 else Dimens.Space14
                            )
                    ) {
                        MultiIconPillGroup(
                            actions = listOf(
                                PillIconAction(
                                    icon = if (isSortAscending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                                    contentDescription = stringResource(
                                        if (isSortAscending) R.string.sort_direction_asc else R.string.sort_direction_desc
                                    ),
                                    onClick = onToggleSort
                                )
                            )
                        )
                    }
                }

                if (shown.isEmpty()) {
                    item(key = "category_empty") {
                        val trimmed = query.trim()
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillParentMaxHeight(0.75f)
                                .fillMaxWidth()
                        ) {
                            ScallopEmptyStateBadge(
                                message = if (trimmed.isNotEmpty()) {
                                    stringResource(R.string.home_search_no_results, trimmed)
                                } else {
                                    emptyMessage
                                },
                                icon = if (trimmed.isNotEmpty()) Icons.Rounded.Search else categoryIcon
                            )
                        }
                    }
                }

                itemsIndexed(shown, key = { _, category -> category.key }) { index, category ->
                    val shape = groupCardShape(groupPositionFor(index, shown.size))
                    Surface(
                        shape = shape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.Space16, vertical = 1.dp)
                            .clip(shape)
                            .clickable { onSelectCategory(category) }
                    ) {
                        // Ukuran dan tipografi mengikuti SongPreferenceCard.
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(
                                start = Dimens.Space12,
                                end = Dimens.Space8,
                                top = Dimens.Space10,
                                bottom = Dimens.Space10
                            )
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(Dimens.Space10))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            ) {
                                Icon(
                                    imageVector = categoryIcon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(Dimens.Space24)
                                )
                            }
                            Spacer(modifier = Modifier.width(Dimens.Space14))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = category.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(Dimens.Space2))
                                Text(
                                    text = quantityText(R.plurals.home_search_songs_count, category.songs.size),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            PillScrollbar(
                listState = listState,
                itemLabels = labels,
                hasMiniPlayer = hasMiniPlayer,
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }
    }
}
