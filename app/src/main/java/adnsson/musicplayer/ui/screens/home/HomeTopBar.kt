package adnsson.musicplayer.ui.screens.home

import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.unit.Dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import adnsson.musicplayer.util.LauncherIcon
import adnsson.musicplayer.ui.components.buttons.LibraryCoupledActionButtons
import adnsson.musicplayer.R
import adnsson.musicplayer.ui.components.feedback.ExpressiveAppNoteIcon
import adnsson.musicplayer.ui.components.buttons.SpinningIconButton
import adnsson.musicplayer.ui.theme.Dimens
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest

private val HEADER_TITLE_LIFT = 7.dp

private val MORPH_ARC_X = 24.dp
private val MORPH_ARC_Y = 22.dp

private const val MORPH_OUT_END = 0.9f
private const val MORPH_IN_START = 0.2f
private const val MORPH_SPAN = 1.0f


private const val TEXT_MORPH_DELAY = 0.35f
private const val TEXT_MORPH_OUT_END = 0.55f
private const val TEXT_MORPH_IN_START = 0.5f

private fun GraphicsLayerScope.arcOffset(phase: Float, dx: Dp, dy: Dp) {
    val angle = phase * (PI / 2).toFloat()
    translationX = dx.toPx() * sin(angle)
    translationY = dy.toPx() * (1f - cos(angle))
}

@Composable
fun HomeMorphingTopBar(
    userName: String,
    userAvatarUri: Uri?,
    collapseProgress: Float,
    onAvatarClick: () -> Unit,
    isPlaying: Boolean = false,
    isEditMode: Boolean = false,
    onEnterEditMode: () -> Unit = {},
    onCancelEditMode: () -> Unit = {},
    onDoneEditMode: () -> Unit = {},
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val context = LocalContext.current
    val defaultUserName = stringResource(R.string.default_user_name)
    val trimmedUserName = userName.trim()
    val hasCustomUserName = trimmedUserName.isNotEmpty() &&
        !trimmedUserName.equals(defaultUserName, ignoreCase = true)
    val launcherIcon = remember(LauncherIcon.revision) { LauncherIcon.current(context) }
    val appName = stringResource(launcherIcon.labelRes)

    val smoothProgress by animateFloatAsState(
        targetValue = collapseProgress.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = 0.9f,
            stiffness = 120f
        ),
        label = "home_topbar_morph"
    )

    val hasAvatar = userAvatarUri != null
    fun outPhase(p: Float) = (p / MORPH_OUT_END).coerceIn(0f, 1f)
    fun inPhase(p: Float) = 1f - ((p - MORPH_IN_START) / (1f - MORPH_IN_START)).coerceIn(0f, 1f)

    fun textOutPhase(p: Float) = (p / TEXT_MORPH_OUT_END).coerceIn(0f, 1f)
    fun textInPhase(p: Float) = 1f - ((p - TEXT_MORPH_IN_START) / (1f - TEXT_MORPH_IN_START)).coerceIn(0f, 1f)

    val photoProgress = (smoothProgress / MORPH_SPAN).coerceIn(0f, 1f)
    val textProgress = ((smoothProgress - TEXT_MORPH_DELAY) / (1f - TEXT_MORPH_DELAY)).coerceIn(0f, 1f)
    val appIconAlpha = if (hasAvatar) 1f - outPhase(photoProgress) else 1f
    val avatarAlpha = if (hasAvatar) 1f - inPhase(photoProgress) else 0f

    val avatarSpinAnim = remember { Animatable(0f) }
    LaunchedEffect(isPlaying, userAvatarUri, avatarAlpha) {
        if (isPlaying && userAvatarUri != null && avatarAlpha > 0.05f) {
            while (true) {
                val startVal = avatarSpinAnim.value % 360f
                avatarSpinAnim.snapTo(startVal)
                avatarSpinAnim.animateTo(
                    targetValue = startVal + 360f,
                    animationSpec = tween(durationMillis = 6000, easing = LinearEasing)
                )
            }
        }
    }

    val actionBounceScale = remember { Animatable(1f) }
    LaunchedEffect(isEditMode) {
        actionBounceScale.snapTo(0.84f)
        actionBounceScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(
                start = Dimens.Space20,
                end = Dimens.Space16,
                top = Dimens.Space12 - HEADER_TITLE_LIFT,
                bottom = Dimens.Space16 + HEADER_TITLE_LIFT
            )
            .defaultMinSize(minHeight = 54.dp)
    ) {
        if (leadingIcon != null) {
            leadingIcon()
        } else {
            Box(contentAlignment = Alignment.Center) {
                val iconOutPhase = if (hasAvatar) outPhase(photoProgress) else 0f
                val avatarInPhase = inPhase(photoProgress)

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 42.dp, minHeight = 42.dp)
                        .graphicsLayer {
                            alpha = appIconAlpha
                            transformOrigin = TransformOrigin(0f, 1f)
                            arcOffset(iconOutPhase, -MORPH_ARC_X, MORPH_ARC_Y)
                            rotationZ = -90f * iconOutPhase
                        }
                        .clip(CircleShape)
                        .clickable(enabled = !isEditMode, onClick = onAvatarClick)
                ) {
                    ExpressiveAppNoteIcon(isPlaying = isPlaying)
                }
                if (userAvatarUri != null) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .size(42.dp)
                            .graphicsLayer {
                                alpha = avatarAlpha
                                arcOffset(avatarInPhase, MORPH_ARC_X, MORPH_ARC_Y)
                                rotationZ = avatarSpinAnim.value + (90f * avatarInPhase)
                            }
                            .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                            .clip(CircleShape)
                            .clickable(enabled = !isEditMode && avatarAlpha > 0.1f, onClick = onAvatarClick)
                    ) {
                        AsyncImage(
                            model = remember(userAvatarUri) {
                                ImageRequest.Builder(context)
                                    .data(userAvatarUri)
                                    .size(160)
                                    .crossfade(false)
                                    .build()
                            },
                            contentDescription = stringResource(R.string.profile_desc),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(Dimens.Space12))

        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = appName,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer {
                    if (hasCustomUserName) {
                        alpha = 1f - textOutPhase(textProgress)
                        arcOffset(textOutPhase(textProgress), MORPH_ARC_X, -MORPH_ARC_Y)
                    } else {
                        alpha = 1f
                        arcOffset(0f, dx = 0.dp, dy = 0.dp)
                    }
                }
            )
            if (hasCustomUserName) {
                Text(
                    text = trimmedUserName,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.graphicsLayer {
                        alpha = 1f - textInPhase(textProgress)
                        arcOffset(textInPhase(textProgress), MORPH_ARC_X, MORPH_ARC_Y)
                    }
                )
            }
        }

        Spacer(modifier = Modifier.width(Dimens.Space8))

        Box(
            contentAlignment = Alignment.CenterEnd,
            modifier = Modifier.graphicsLayer {
                scaleX = actionBounceScale.value
                scaleY = actionBounceScale.value
            }
        ) {
            AnimatedContent(
                targetState = isEditMode,
                transitionSpec = {
                    (fadeIn(animationSpec = tween(160, easing = FastOutSlowInEasing)) +
                        scaleIn(
                            initialScale = 0.85f,
                            animationSpec = tween(180, easing = FastOutSlowInEasing)
                        ))
                        .togetherWith(
                            fadeOut(animationSpec = tween(110, easing = FastOutSlowInEasing)) +
                                scaleOut(
                                    targetScale = 0.88f,
                                    animationSpec = tween(110, easing = FastOutSlowInEasing)
                                )
                        )
                        .using(
                            SizeTransform(clip = false) { _, _ ->
                                tween(durationMillis = 180, easing = FastOutSlowInEasing)
                            }
                        )
                },
                label = "home_edit_mode_actions"
            ) { editing ->
                if (editing) {
                    LibraryCoupledActionButtons(
                        primaryLabel = stringResource(R.string.action_done),
                        primaryIcon = Icons.Rounded.Check,
                        onPrimaryClick = onDoneEditMode,
                        secondaryLabel = stringResource(R.string.btn_cancel),
                        secondaryIcon = Icons.Rounded.Close,
                        onSecondaryClick = onCancelEditMode,
                        primaryOnEnd = true
                    )
                } else {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        tonalElevation = Dimens.Space2
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(Dimens.Space2)
                        ) {
                            SpinningIconButton(
                                icon = Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.cd_edit_home),
                                onClick = onEnterEditMode,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                iconSize = Dimens.Space20
                            )
                        }
                    }
                }
            }
        }
    }
}
