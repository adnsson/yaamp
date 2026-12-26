package adnsson.musicplayer.ui.components.library

import adnsson.musicplayer.R
import adnsson.musicplayer.model.SearchFilter
import adnsson.musicplayer.ui.theme.Dimens
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
fun AnimatedInlineLibrarySearchBar(
    visible: Boolean,
    searchQuery: String,
    selectedFilter: SearchFilter = SearchFilter.ALL,
    onSearchQueryChange: (String) -> Unit,
    onSelectFilter: (SearchFilter) -> Unit = {},
    horizontalPadding: Dp = Dimens.Space16,
    placeholder: String = stringResource(R.string.search_hint),
    enabled: Boolean = true,
    autoFocus: Boolean = true,
    focusRequester: FocusRequester = remember { FocusRequester() },
    modifier: Modifier = Modifier
) {
    val searchOrigin = remember { TransformOrigin(0.92f, 0f) }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(visible) {
        if (!visible) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(
            expandFrom = Alignment.Top,
            animationSpec = spring(
                dampingRatio = 0.78f,
                stiffness = 420f
            )
        ) + scaleIn(
            initialScale = 0.76f,
            transformOrigin = searchOrigin,
            animationSpec = spring(
                dampingRatio = 0.70f,
                stiffness = 400f
            )
        ) + fadeIn(
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
        ),
        exit = shrinkVertically(
            shrinkTowards = Alignment.Top,
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
        ) + scaleOut(
            targetScale = 0.72f,
            transformOrigin = searchOrigin,
            animationSpec = tween(durationMillis = 210, easing = FastOutSlowInEasing)
        ) + fadeOut(
            animationSpec = tween(durationMillis = 170, easing = FastOutSlowInEasing)
        ),
        modifier = modifier
    ) {
        InlineLibrarySearchBar(
            searchQuery = searchQuery,
            selectedFilter = selectedFilter,
            onSearchQueryChange = onSearchQueryChange,
            onSelectFilter = onSelectFilter,
            horizontalPadding = horizontalPadding,
            placeholder = placeholder,
            enabled = enabled && visible,
            autoFocus = autoFocus,
            focusRequester = focusRequester,
            animateEntrance = false
        )
    }
}

@Composable
fun InlineLibrarySearchBar(
    searchQuery: String,
    selectedFilter: SearchFilter = SearchFilter.ALL,
    onSearchQueryChange: (String) -> Unit,
    onSelectFilter: (SearchFilter) -> Unit = {},
    horizontalPadding: Dp = Dimens.Space16,
    placeholder: String = stringResource(R.string.search_hint),
    enabled: Boolean = true,
    autoFocus: Boolean = true,
    focusRequester: FocusRequester = remember { FocusRequester() },
    animateEntrance: Boolean = true,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val hasQuery = searchQuery.isNotEmpty()
    var isFieldFocused by remember { mutableStateOf(false) }

    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    var wasImeVisible by remember { mutableStateOf(false) }

    val revealProgress = remember { Animatable(if (animateEntrance) 0f else 1f) }
    LaunchedEffect(animateEntrance) {
        if (animateEntrance) {
            revealProgress.snapTo(0f)
            revealProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.72f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        } else {
            revealProgress.snapTo(1f)
        }
    }

    LaunchedEffect(isImeVisible) {
        if (wasImeVisible && !isImeVisible && isFieldFocused) {
            focusManager.clearFocus()
        }
        wasImeVisible = isImeVisible
    }

    LaunchedEffect(enabled, autoFocus) {
        if (enabled && autoFocus) {
            delay(140L)
            runCatching {
                focusRequester.requestFocus()
                keyboardController?.show()
            }
        } else if (isFieldFocused) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    val slideOffsetPx = with(density) { 14.dp.toPx() }
    val p = revealProgress.value.coerceIn(0f, 1.08f)
    val alphaProgress = revealProgress.value.coerceIn(0f, 1f)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.Space8),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = Dimens.Space6)
            .graphicsLayer {
                transformOrigin = TransformOrigin(0.92f, 0f)
                scaleX = 0.80f + 0.20f * p
                scaleY = 0.86f + 0.14f * p
                translationY = -slideOffsetPx * (1f - alphaProgress)
                alpha = alphaProgress
            }
            .height(50.dp)
            .clip(CircleShape)
            .background(
                if (hasQuery) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.surfaceContainerHigh
            )
            .clickable(enabled = enabled) {
                runCatching {
                    focusRequester.requestFocus()
                    keyboardController?.show()
                }
            }
            .padding(start = Dimens.Space16, end = Dimens.Space8, top = Dimens.Space6, bottom = Dimens.Space6)
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = if (hasQuery) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer {
                    val iconPop = (0.75f + 0.25f * p).coerceAtLeast(0.75f)
                    scaleX = iconPop
                    scaleY = iconPop
                }
        )

        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier.weight(1f)
        ) {
            if (searchQuery.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                enabled = enabled,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { isFieldFocused = it.isFocused }
            )
        }

        if (hasQuery) {
            IconButton(
                onClick = {
                    onSearchQueryChange("")
                },
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
