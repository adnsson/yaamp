package adnsson.musicplayer.ui.components.home

import adnsson.musicplayer.ui.components.feedback.TapLock
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp

@Composable
fun HomeEditableSection(
    title: String,
    icon: ImageVector,
    headerTop: Dp,
    headerBottom: Dp,
    isEditMode: Boolean,
    draftEnabled: Boolean,
    onDraftChange: (Boolean) -> Unit,
    visible: Boolean,
    onHeaderClick: (() -> Unit)? = null,
    viewModeTrailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Column {
        ExpressiveSectionHeader(
            title = title,
            icon = icon,
            onHeaderClick = onHeaderClick,
            modifier = Modifier.padding(
                start = Dimens.Space16,
                end = Dimens.Space16,
                top = headerTop,
                bottom = headerBottom
            ),
            trailingContent = if (isEditMode || viewModeTrailing != null) {
                {
                    AnimatedContent(
                        targetState = isEditMode,
                        transitionSpec = {
                            (fadeIn(animationSpec = tween(durationMillis = 180)) +
                                scaleIn(
                                    initialScale = 0.72f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                ))
                                .togetherWith(
                                    fadeOut(animationSpec = tween(durationMillis = 120)) +
                                        scaleOut(
                                            targetScale = 0.72f,
                                            animationSpec = tween(durationMillis = 120)
                                        )
                                )
                                .using(
                                    SizeTransform(clip = false) { _, _ ->
                                        spring(
                                            dampingRatio = 0.8f,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    }
                                )
                        },
                        label = "home_section_trailing"
                    ) { editing ->
                        if (editing) {
                            Switch(
                                checked = draftEnabled,
                                onCheckedChange = onDraftChange
                            )
                        } else {
                            viewModeTrailing?.invoke()
                        }
                    }
                }
            } else null
        )
        AnimatedVisibility(
            visible = visible,
            enter = expandVertically(
                animationSpec = spring(
                    dampingRatio = 0.85f,
                    stiffness = Spring.StiffnessMediumLow
                ),
                expandFrom = Alignment.Top
            ) + fadeIn(animationSpec = tween(durationMillis = 220)),
            exit = shrinkVertically(
                animationSpec = spring(
                    dampingRatio = 0.9f,
                    stiffness = Spring.StiffnessMedium
                ),
                shrinkTowards = Alignment.Top
            ) + fadeOut(animationSpec = tween(durationMillis = 160))
        ) {
            TapLock(locked = isEditMode, content = content)
        }
    }
}
