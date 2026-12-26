package adnsson.musicplayer.ui.overlays

import adnsson.musicplayer.R
import adnsson.musicplayer.ui.components.home.GreetingBannerCard
import adnsson.musicplayer.ui.theme.Dimens
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditProfileOverlay(
    visible: Boolean,
    initialName: String,
    initialAvatarUri: Uri?,
    initialBannerUri: Uri? = null,
    fallbackBannerArtUri: Uri? = null,
    onDismiss: () -> Unit,
    onSave: (String, Uri?) -> Unit,
    onSaveBanner: (Uri?) -> Unit = {}
) {
    if (!visible) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val defaultUserName = stringResource(R.string.default_user_name)

    val initialEditableName = remember(initialName, defaultUserName) {
        if (initialName.trim().equals(defaultUserName, ignoreCase = true)) "" else initialName
    }
    var nameInput by remember(initialName) { mutableStateOf(initialEditableName) }
    var selectedAvatarUri by remember(initialAvatarUri) { mutableStateOf(initialAvatarUri) }
    var selectedBannerUri by remember(initialBannerUri) { mutableStateOf(initialBannerUri) }

    // Cegah window digeser (pan) saat keyboard muncul; jaraknya cukup diatur oleh insets.
    DisposableEffect(context) {
        val window = context.findActivity()?.window
        val previousMode = window?.attributes?.softInputMode
        @Suppress("DEPRECATION")
        window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        onDispose {
            if (previousMode != null) window.setSoftInputMode(previousMode)
        }
    }
    val isKeyboardVisible = WindowInsets.isImeVisible
    // 0f = tengah layar, 1f = menempel ke bawah (dekat keyboard).
    val verticalBias by animateFloatAsState(
        targetValue = if (isKeyboardVisible) 1f else 0f,
        label = "editProfileBias"
    )
    // Jarak dialog ke keyboard: kecilkan agar makin turun.
    val keyboardGap = 40.dp

    val transitionProgress = remember { Animatable(0f) }
    var isClosing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        isClosing = false
        transitionProgress.snapTo(0f)
        transitionProgress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.82f,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }

    val animateAndClose: (onComplete: () -> Unit) -> Unit = { onComplete ->
        if (!isClosing) {
            isClosing = true
            scope.launch {
                transitionProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
                )
                onComplete()
            }
        }
    }

    BackHandler(enabled = visible) {
        animateAndClose(onDismiss)
    }

    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: Exception) {
                android.util.Log.w("MusicPlayer.EditProfileOverlay", "Handled exception", e)
            }
            selectedAvatarUri = uri
        }
    }

    val bannerPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: Exception) {
                android.util.Log.w("MusicPlayer.EditProfileOverlay", "Handled exception", e)
            }
            selectedBannerUri = uri
        }
    }

    val progress = transitionProgress.value.coerceIn(0f, 1.05f)
    val clampedAlpha = progress.coerceIn(0f, 1f)

    Box(
        contentAlignment = BiasAlignment(0f, verticalBias),
        modifier = Modifier
            .fillMaxSize()
            .zIndex(999f)
            .background(Color.Black.copy(alpha = 0.68f * clampedAlpha))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { animateAndClose(onDismiss) }
            )
            .safeDrawingPadding()
            .padding(
                start = Dimens.Space18,
                end = Dimens.Space18,
                top = Dimens.Space24,
                bottom = if (isKeyboardVisible) keyboardGap else Dimens.Space24
            )
    ) {
        Surface(
            shape = RoundedCornerShape(Dimens.Space32),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = Dimens.Space8,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val scale = 0.90f + (0.10f * progress)
                    scaleX = scale
                    scaleY = scale
                    alpha = clampedAlpha
                    translationY = (1f - progress) * 28.dp.toPx()
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(Dimens.Space20)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.profile_edit_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { animateAndClose(onDismiss) }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.btn_cancel)
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    // Preview disembunyikan saat mengetik agar kartu tetap ringkas.
                    AnimatedVisibility(visible = !isKeyboardVisible) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Spacer(modifier = Modifier.height(Dimens.Space10))

                            GreetingBannerCard(
                                userName = nameInput.ifBlank { defaultUserName },
                                avatarUri = selectedAvatarUri,
                                bannerArtUri = selectedBannerUri ?: fallbackBannerArtUri,
                                hasCustomBanner = selectedBannerUri != null,
                                collapseProgress = 0f,
                                onEditProfile = {
                                    bannerPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onAvatarClick = {
                                    avatarPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onBannerClick = {
                                    bannerPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                showEditButton = false,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(Dimens.Space10))

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(Dimens.Space8),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        avatarPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = Dimens.Space12, vertical = Dimens.Space8),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AccountCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(Dimens.Space18)
                                    )
                                    Spacer(modifier = Modifier.width(Dimens.Space6))
                                    Text(
                                        text = stringResource(R.string.profile_change_photo_desc),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1
                                    )
                                }
                                FilledTonalButton(
                                    onClick = {
                                        bannerPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = Dimens.Space12, vertical = Dimens.Space8),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Wallpaper,
                                        contentDescription = null,
                                        modifier = Modifier.size(Dimens.Space18)
                                    )
                                    Spacer(modifier = Modifier.width(Dimens.Space6))
                                    Text(
                                        text = stringResource(R.string.profile_change_banner),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1
                                    )
                                }
                            }

                            if (selectedAvatarUri != null || selectedBannerUri != null) {
                                Spacer(modifier = Modifier.height(Dimens.Space6))
                                Row(
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (selectedAvatarUri != null) {
                                        TextButton(onClick = { selectedAvatarUri = null }) {
                                            Icon(
                                                imageVector = Icons.Rounded.RestartAlt,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(Dimens.Space4))
                                            Text(
                                                text = stringResource(R.string.profile_reset_photo),
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                    if (selectedBannerUri != null) {
                                        TextButton(onClick = { selectedBannerUri = null }) {
                                            Icon(
                                                imageVector = Icons.Rounded.RestartAlt,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(Dimens.Space4))
                                            Text(
                                                text = stringResource(R.string.profile_reset_banner),
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(Dimens.Space10))

                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text(stringResource(R.string.profile_display_name_label)) },
                        placeholder = { Text(defaultUserName) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Person, contentDescription = null)
                        },
                        trailingIcon = {
                            if (nameInput.isNotEmpty()) {
                                IconButton(onClick = { nameInput = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = null)
                                }
                            }
                        },
                        singleLine = true,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(Dimens.Space18))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.Space10),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = { animateAndClose(onDismiss) },
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Text(stringResource(R.string.btn_cancel))
                    }
                    Button(
                        onClick = {
                            val trimmed = nameInput.trim()
                            val cleanName = if (trimmed.equals(defaultUserName, ignoreCase = true)) {
                                ""
                            } else {
                                trimmed
                            }
                            animateAndClose {
                                onSaveBanner(selectedBannerUri)
                                onSave(cleanName, selectedAvatarUri)
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Text(stringResource(R.string.btn_save), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun EditProfileDialog(
    initialName: String,
    initialAvatarUri: Uri?,
    initialBannerUri: Uri? = null,
    fallbackBannerArtUri: Uri? = null,
    onDismiss: () -> Unit,
    onSave: (String, Uri?) -> Unit,
    onSaveBanner: (Uri?) -> Unit = {}
) {
    EditProfileOverlay(
        visible = true,
        initialName = initialName,
        initialAvatarUri = initialAvatarUri,
        initialBannerUri = initialBannerUri,
        fallbackBannerArtUri = fallbackBannerArtUri,
        onDismiss = onDismiss,
        onSave = onSave,
        onSaveBanner = onSaveBanner
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
