package adnsson.musicplayer.ui.components.buttons

import adnsson.musicplayer.ui.components.sheet.ExpressiveSortBottomSheet
import adnsson.musicplayer.R
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun <T> LibrarySortCircleButton(
    sortOptions: List<Pair<T, String>>,
    selectedSort: T,
    isSortAscending: Boolean,
    onSelectSort: (T) -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    var showSortSheet by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var pulseActive by remember { mutableStateOf(false) }
    val engaged = isPressed || pulseActive

    val cornerRadius by animateDpAsState(
        targetValue = if (engaged) 14.dp else 21.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 580f),
        label = "sort_circle_corner"
    )
    val scale by animateFloatAsState(
        targetValue = if (engaged) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 600f),
        label = "sort_circle_scale"
    )

    Surface(
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        modifier = modifier
            .size(42.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        Box(contentAlignment = Alignment.Center) {
            SpinningIconButton(
                icon = Icons.AutoMirrored.Rounded.Sort,
                contentDescription = stringResource(R.string.sort_action),
                onClick = {
                    if (pulseActive) return@SpinningIconButton
                    scope.launch {
                        pulseActive = true
                        delay(PILL_MODAL_ACTION_ANIM_MS)
                        showSortSheet = true
                        delay(PILL_RELEASE_SETTLE_MS)
                        pulseActive = false
                    }
                },
                tint = contentColor,
                iconSize = Dimens.Space20,
                enableSpin = true,
                interactionSource = interactionSource
            )
        }
    }

    if (showSortSheet) {
        ExpressiveSortBottomSheet(
            sortOptions = sortOptions,
            selectedSort = selectedSort,
            isSortAscending = isSortAscending,
            onToggleDirection = { onSelectSort(selectedSort) },
            onSelectSort = { option ->
                if (option != selectedSort) {
                    onSelectSort(option)
                }
                showSortSheet = false
            },
            onDismiss = { showSortSheet = false }
        )
    }
}

@Composable
fun <T> LibrarySortControlPill(
    sortOptions: List<Pair<T, String>>,
    selectedSort: T,
    isSortAscending: Boolean,
    onSelectSort: (T) -> Unit,
    leadingActions: List<PillIconAction> = emptyList()
) {
    var showSortSheet by remember { mutableStateOf(false) }

    MultiIconPillGroup(
        actions = leadingActions + listOf(
            PillIconAction(
                icon = Icons.AutoMirrored.Rounded.Sort,
                contentDescription = stringResource(R.string.sort_action),
                actionDelayMs = PILL_MODAL_ACTION_ANIM_MS,
                onClick = { showSortSheet = true }
            )
        )
    )

    if (showSortSheet) {
        ExpressiveSortBottomSheet(
            sortOptions = sortOptions,
            selectedSort = selectedSort,
            isSortAscending = isSortAscending,
            onToggleDirection = { onSelectSort(selectedSort) },
            onSelectSort = { option ->
                if (option != selectedSort) {
                    onSelectSort(option)
                }
                showSortSheet = false
            },
            onDismiss = { showSortSheet = false }
        )
    }
}

@Composable
fun <T> UniformLibraryControlPill(
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit,
    sortOptions: List<Pair<T, String>>,
    selectedSort: T,
    isSortAscending: Boolean,
    onSelectSort: (T) -> Unit
) {
    var showSortSheet by remember { mutableStateOf(false) }

    MultiIconPillGroup(
        actions = listOf(
            PillIconAction(
                icon = Icons.Rounded.PlayArrow,
                contentDescription = stringResource(R.string.play_action),
                actionDelayMs = PILL_PLAY_SHUFFLE_ANIM_MS,
                onClick = onPlayAll
            ),
            PillIconAction(
                icon = Icons.Rounded.Shuffle,
                contentDescription = stringResource(R.string.shuffle_action),
                actionDelayMs = PILL_PLAY_SHUFFLE_ANIM_MS,
                onClick = onShuffleAll
            ),
            PillIconAction(
                icon = Icons.AutoMirrored.Rounded.Sort,
                contentDescription = stringResource(R.string.sort_action),
                actionDelayMs = PILL_MODAL_ACTION_ANIM_MS,
                onClick = { showSortSheet = true }
            )
        )
    )

    if (showSortSheet) {
        ExpressiveSortBottomSheet(
            sortOptions = sortOptions,
            selectedSort = selectedSort,
            isSortAscending = isSortAscending,
            onToggleDirection = { onSelectSort(selectedSort) },
            onSelectSort = { option ->
                if (option != selectedSort) {
                    onSelectSort(option)
                }
                showSortSheet = false
            },
            onDismiss = { showSortSheet = false }
        )
    }
}
