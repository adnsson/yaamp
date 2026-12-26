package adnsson.musicplayer.ui.components.scroll

import adnsson.musicplayer.R
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val IDLE_HIDE_DELAY_MS = 2000L

@Composable
fun SongsFloatingActionPill(
    listState: LazyListState,
    currentSongIndexInList: Int,
    visible: Boolean = true,
    onScrollToTop: () -> Unit,
    onScrollToCurrentSong: () -> Unit,
    modifier: Modifier = Modifier
) {
    val showScrollToTop by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 2 }
    }
    val showLocateCurrent by remember(currentSongIndexInList) {
        derivedStateOf {
            if (currentSongIndexInList < 0) return@derivedStateOf false
            val visibleItems = listState.layoutInfo.visibleItemsInfo
            if (visibleItems.isEmpty()) false
            else visibleItems.none { it.index == currentSongIndexInList }
        }
    }

    val isScrollActive = rememberScrollActivity(listState) {
        listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
    }

    SongsFloatingActionPillContent(
        visible = visible && isScrollActive,
        showScrollToTop = showScrollToTop,
        showLocateCurrent = showLocateCurrent,
        onScrollToTop = onScrollToTop,
        onScrollToCurrentSong = onScrollToCurrentSong,
        modifier = modifier
    )
}

@Composable
fun SongsFloatingActionPill(
    gridState: LazyGridState,
    currentSongIndexInList: Int,
    visible: Boolean = true,
    onScrollToTop: () -> Unit,
    onScrollToCurrentSong: () -> Unit,
    modifier: Modifier = Modifier
) {
    val showScrollToTop by remember {
        derivedStateOf { gridState.firstVisibleItemIndex > 2 }
    }
    val showLocateCurrent by remember(currentSongIndexInList) {
        derivedStateOf {
            if (currentSongIndexInList < 0) return@derivedStateOf false
            val visibleItems = gridState.layoutInfo.visibleItemsInfo
            if (visibleItems.isEmpty()) false
            else visibleItems.none { it.index == currentSongIndexInList }
        }
    }

    val isScrollActive = rememberScrollActivity(gridState) {
        gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
    }

    SongsFloatingActionPillContent(
        visible = visible && isScrollActive,
        showScrollToTop = showScrollToTop,
        showLocateCurrent = showLocateCurrent,
        onScrollToTop = onScrollToTop,
        onScrollToCurrentSong = onScrollToCurrentSong,
        modifier = modifier
    )
}

/**
 * True selama ada scroll (termasuk geser lewat scrollbar) dan beberapa saat sesudahnya.
 * Tetap false saat layar baru dibuka.
 */
@Composable
private fun rememberScrollActivity(state: ScrollableState, position: () -> Pair<Int, Int>): Boolean {
    var isActive by remember { mutableStateOf(false) }
    LaunchedEffect(state) {
        snapshotFlow { position() to state.isScrollInProgress }
            .drop(1)
            .collectLatest { (_, isScrolling) ->
                isActive = true
                if (!isScrolling) {
                    delay(IDLE_HIDE_DELAY_MS)
                    isActive = false
                }
            }
    }
    return isActive
}

@Composable
private fun SongsFloatingActionPillContent(
    visible: Boolean,
    showScrollToTop: Boolean,
    showLocateCurrent: Boolean,
    onScrollToTop: () -> Unit,
    onScrollToCurrentSong: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPillVisible = visible && (showScrollToTop || showLocateCurrent)
    val bothVisible = showScrollToTop && showLocateCurrent

    val topSegmentShape = if (bothVisible) {
        RoundedCornerShape(
            topStart = CornerSize(50),
            topEnd = CornerSize(50),
            bottomStart = CornerSize(12.dp),
            bottomEnd = CornerSize(12.dp)
        )
    } else {
        CircleShape
    }

    val bottomSegmentShape = if (bothVisible) {
        RoundedCornerShape(
            topStart = CornerSize(12.dp),
            topEnd = CornerSize(12.dp),
            bottomStart = CornerSize(50),
            bottomEnd = CornerSize(50)
        )
    } else {
        CircleShape
    }

    AnimatedVisibility(
        visible = isPillVisible,
        enter = scaleIn(spring(dampingRatio = 0.72f, stiffness = 380f)) + fadeIn(tween(180)),
        exit = scaleOut(tween(150)) + fadeOut(tween(150)),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(50.dp)
        ) {
            AnimatedVisibility(visible = showScrollToTop) {
                Surface(
                    shape = topSegmentShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shadowElevation = Dimens.Space4,
                    tonalElevation = Dimens.Space4,
                    modifier = Modifier
                        .size(50.dp)
                        .clip(topSegmentShape)
                        .clickable(onClick = onScrollToTop)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = bothVisible) {
                Spacer(modifier = Modifier.height(Dimens.Space2))
            }

            AnimatedVisibility(visible = showLocateCurrent) {
                Surface(
                    shape = bottomSegmentShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shadowElevation = Dimens.Space4,
                    tonalElevation = Dimens.Space4,
                    modifier = Modifier
                        .size(50.dp)
                        .clip(bottomSegmentShape)
                        .clickable(onClick = onScrollToCurrentSong)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.MyLocation,
                            contentDescription = stringResource(R.string.locate_current_song_desc),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ScrollToCurrentSongFab(
    listState: LazyListState,
    currentSongIndexInList: Int,
    hasMiniPlayer: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    extraBottomPadding: Dp = 0.dp,
    applyContainerPadding: Boolean = true
) {
    val isCurrentOffScreen by remember(currentSongIndexInList) {
        derivedStateOf {
            if (currentSongIndexInList < 0) return@derivedStateOf false
            val visibleItems = listState.layoutInfo.visibleItemsInfo
            if (visibleItems.isEmpty()) false
            else visibleItems.none { it.index == currentSongIndexInList }
        }
    }

    val bottomPadding by animateDpAsState(
        targetValue = (if (hasMiniPlayer) 96.dp else Dimens.Space20) + extraBottomPadding,
        animationSpec = tween(240, easing = FastOutSlowInEasing),
        label = "target_fab_bottom"
    )

    val containerModifier = if (applyContainerPadding) {
        modifier
            .navigationBarsPadding()
            .padding(end = Dimens.Space20, bottom = bottomPadding)
    } else {
        modifier
    }

    AnimatedVisibility(
        visible = isCurrentOffScreen,
        enter = scaleIn(spring(dampingRatio = 0.72f, stiffness = 380f)) + fadeIn(tween(180)),
        exit = scaleOut(tween(150)) + fadeOut(tween(150)),
        modifier = containerModifier
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shadowElevation = Dimens.Space4,
            modifier = Modifier.size(50.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.MyLocation,
                    contentDescription = stringResource(R.string.locate_current_song_desc),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
fun ScrollToTopFab(
    listState: LazyListState,
    visible: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isScrolledDown by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 2 }
    }

    AnimatedVisibility(
        visible = visible && isScrolledDown,
        enter = scaleIn(spring(dampingRatio = 0.72f, stiffness = 380f)) + fadeIn(tween(180)),
        exit = scaleOut(tween(150)) + fadeOut(tween(150)),
        modifier = modifier
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            shadowElevation = Dimens.Space4,
            modifier = Modifier.size(50.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = null,
                    modifier = Modifier.size(25.dp)
                )
            }
        }
    }
}
