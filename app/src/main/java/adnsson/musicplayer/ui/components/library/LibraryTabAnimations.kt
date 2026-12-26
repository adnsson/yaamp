package adnsson.musicplayer.ui.components.library

import androidx.compose.ui.res.stringResource
import adnsson.musicplayer.R
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

fun Modifier.expressivePressScale(
    pressedScale: Float = 0.92f
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "press_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

private data class PillActionSpec(
    val isPlaylistMode: Boolean,
    val primaryIcon: ImageVector,
    val primaryLabel: String,
    val secondaryIcon: ImageVector,
    val secondaryLabel: String
)

@Composable
fun AnimatedLibraryActionPill(
    selectedTabIndex: Int,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit,
    onCreatePlaylist: () -> Unit,
    onImportPlaylist: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val isPlaylistTab = selectedTabIndex == 4
    var previousTabIndex by remember { mutableIntStateOf(selectedTabIndex) }
    val movingForward = selectedTabIndex >= previousTabIndex

    // Interaction & pulse state berpasangan (-1 = kiri, 1 = kanan, 0 = netral)
    val leftInteraction = remember { MutableInteractionSource() }
    val rightInteraction = remember { MutableInteractionSource() }
    val leftPressed by leftInteraction.collectIsPressedAsState()
    val rightPressed by rightInteraction.collectIsPressedAsState()
    var activePulse by remember { mutableIntStateOf(0) }

    val triggerPulse: (Int, () -> Unit) -> Unit = { side, action ->
        action()
        scope.launch {
            activePulse = side
            delay(140L)
            if (activePulse == side) activePulse = 0
        }
    }

    val activeSide = when {
        leftPressed || activePulse == -1 -> -1
        rightPressed || activePulse == 1 -> 1
        else -> 0
    }

    val paddingSpec = spring<Dp>(
        dampingRatio = 0.62f,
        stiffness = 420f
    )
    val leftHorizontalPadding by animateDpAsState(
        targetValue = when (activeSide) {
            -1 -> 18.dp
            1 -> 4.dp
            else -> Dimens.Space10
        },
        animationSpec = paddingSpec,
        label = "library_pill_left_pad"
    )
    val rightHorizontalPadding by animateDpAsState(
        targetValue = when (activeSide) {
            1 -> 18.dp
            -1 -> 4.dp
            else -> Dimens.Space10
        },
        animationSpec = paddingSpec,
        label = "library_pill_right_pad"
    )

    val tabNudge = remember { Animatable(1f) }
    LaunchedEffect(selectedTabIndex) {
        if (previousTabIndex != selectedTabIndex) {
            tabNudge.snapTo(0.88f)
            tabNudge.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f)
            )
            previousTabIndex = selectedTabIndex
        }
    }

    val createLabel = stringResource(R.string.btn_create)
    val importLabel = stringResource(R.string.import_m3u_action)
    val playLabel = stringResource(R.string.play_action)
    val shuffleLabel = stringResource(R.string.shuffle_action)
    val spec = remember(isPlaylistTab, createLabel, importLabel, playLabel, shuffleLabel) {
        if (isPlaylistTab) {
            PillActionSpec(
                isPlaylistMode = true,
                primaryIcon = Icons.Rounded.Add,
                primaryLabel = createLabel,
                secondaryIcon = Icons.Rounded.FileOpen,
                secondaryLabel = importLabel
            )
        } else {
            PillActionSpec(
                isPlaylistMode = false,
                primaryIcon = Icons.Rounded.PlayArrow,
                primaryLabel = playLabel,
                secondaryIcon = Icons.Rounded.Shuffle,
                secondaryLabel = shuffleLabel
            )
        }
    }

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier
            .height(Dimens.Space38)
            .animateContentSize(
                animationSpec = spring(dampingRatio = 0.76f, stiffness = 380f)
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = Dimens.Space4)
        ) {
            AnimatedPillSegment(
                specKey = spec.isPlaylistMode,
                movingForward = movingForward,
                icon = spec.primaryIcon,
                label = spec.primaryLabel,
                nudgeScale = tabNudge.value,
                horizontalPadding = leftHorizontalPadding,
                isExpanded = activeSide == -1,
                interactionSource = leftInteraction,
                onClick = {
                    triggerPulse(
                        -1,
                        if (spec.isPlaylistMode) onCreatePlaylist else onPlayAll
                    )
                }
            )

            VerticalDivider(
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.22f),
                modifier = Modifier
                    .height(Dimens.Space16)
                    .padding(horizontal = Dimens.Space2)
            )

            AnimatedPillSegment(
                specKey = spec.isPlaylistMode,
                movingForward = movingForward,
                icon = spec.secondaryIcon,
                label = spec.secondaryLabel,
                nudgeScale = tabNudge.value,
                horizontalPadding = rightHorizontalPadding,
                isExpanded = activeSide == 1,
                interactionSource = rightInteraction,
                onClick = {
                    triggerPulse(
                        1,
                        if (spec.isPlaylistMode) onImportPlaylist else onShuffleAll
                    )
                }
            )
        }
    }
}

@Composable
private fun AnimatedPillSegment(
    specKey: Boolean,
    movingForward: Boolean,
    icon: ImageVector,
    label: String,
    nudgeScale: Float,
    horizontalPadding: Dp,
    isExpanded: Boolean,
    interactionSource: MutableInteractionSource,
    onClick: () -> Unit
) {
    val cornerRadius by animateDpAsState(
        targetValue = if (isExpanded) Dimens.Space12 else 24.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "segment_corner"
    )
    val segmentShape = RoundedCornerShape(cornerRadius)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(segmentShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            )
            .padding(horizontal = horizontalPadding, vertical = Dimens.Space6)
    ) {
        AnimatedContent(
            targetState = specKey,
            transitionSpec = {
                val direction = if (movingForward) 1 else -1
                (slideInHorizontally(
                    animationSpec = tween(240, easing = FastOutSlowInEasing),
                    initialOffsetX = { fullWidth -> direction * (fullWidth / 2) }
                ) + fadeIn(tween(200)) + scaleIn(
                    initialScale = 0.80f,
                    animationSpec = spring(dampingRatio = 0.7f, stiffness = 400f)
                )).togetherWith(
                    slideOutHorizontally(
                        animationSpec = tween(180, easing = FastOutSlowInEasing),
                        targetOffsetX = { fullWidth -> -direction * (fullWidth / 2) }
                    ) + fadeOut(tween(150)) + scaleOut(targetScale = 0.80f)
                )
            },
            label = "pill_segment_content"
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.Space4),
                modifier = Modifier.graphicsLayer {
                    scaleX = nudgeScale
                    scaleY = nudgeScale
                }
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    modifier = Modifier.size(Dimens.Space18)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun AnimatedLibraryTabItem(
    title: String,
    selected: Boolean,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val textColor by animateColorAsState(
        targetValue = if (selected) activeColor else inactiveColor,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "tab_text_color"
    )

    val textScale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.93f
            selected -> 1.06f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 420f),
        label = "tab_text_scale"
    )

    val dotWidth by animateDpAsState(
        targetValue = if (selected) 14.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 400f),
        label = "tab_dot_width"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = Dimens.Space10, vertical = Dimens.Space6)
            .graphicsLayer {
                scaleX = textScale
                scaleY = textScale
            }
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = textColor,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .width(dotWidth)
                .height(3.dp)
                .clip(CircleShape)
                .background(if (selected) activeColor else Color.Transparent)
        )
    }
}
