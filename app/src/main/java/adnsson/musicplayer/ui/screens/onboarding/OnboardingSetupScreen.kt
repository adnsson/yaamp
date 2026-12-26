package adnsson.musicplayer.ui.screens.onboarding

import adnsson.musicplayer.R
import adnsson.musicplayer.ui.components.onboarding.CornerExpressiveShapesBackdrop
import adnsson.musicplayer.ui.components.onboarding.PermissionStepContent
import adnsson.musicplayer.ui.components.onboarding.RestoreBackupsStepContent
import adnsson.musicplayer.ui.components.onboarding.WelcomeStepContent
import adnsson.musicplayer.ui.dialogs.RestoreBackupConfirmSheet
import adnsson.musicplayer.ui.theme.Dimens
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File
import java.io.FileInputStream
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class SetupStep {
    WELCOME,
    MEDIA,
    NOTIFICATIONS,
    ALL_FILES,
    RESTORE
}

@Composable
fun OnboardingSetupScreen(
    onComplete: () -> Unit,
    onRestoreBackup: (Uri) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current

    val steps = remember {
        buildList {
            add(SetupStep.WELCOME)
            add(SetupStep.MEDIA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(SetupStep.NOTIFICATIONS)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(SetupStep.ALL_FILES)
            }
            add(SetupStep.RESTORE)
        }
    }

    var currentIndex by remember { mutableIntStateOf(0) }
    val currentStep = steps[currentIndex]

    BackHandler(enabled = true) {
        if (currentIndex > 0) {
            currentIndex--
        } else {
            activity?.finish()
        }
    }

    val mediaPermission = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    fun checkMediaGranted(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            mediaPermission
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun checkNotificationGranted(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun checkAllFilesGranted(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }

    var isMediaGranted by remember { mutableStateOf(checkMediaGranted()) }
    var isNotificationGranted by remember { mutableStateOf(checkNotificationGranted()) }
    var isAllFilesGranted by remember { mutableStateOf(checkAllFilesGranted()) }
    var isBackupRestored by remember { mutableStateOf(false) }
    var detectedBackups by remember { mutableStateOf<List<File>>(emptyList()) }
    var pendingRestoreFile by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(currentStep, isAllFilesGranted) {
        if (currentStep == SetupStep.RESTORE && isAllFilesGranted) {
            detectedBackups = withContext(Dispatchers.IO) {
                runCatching {
                    val musicDir = Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_MUSIC
                    )
                    musicDir.listFiles()
                        ?.filter { file ->
                            if (!file.isFile) return@filter false
                            when (file.extension.lowercase(Locale.ROOT)) {
                                "json" -> true
                                "zip" -> isValidBackupZip(file)
                                else -> false
                            }
                        }
                        ?.sortedByDescending { it.lastModified() }
                        ?: emptyList()
                }.getOrDefault(emptyList())
            }
        } else if (!isAllFilesGranted) {
            detectedBackups = emptyList()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val media = checkMediaGranted()
                if (media != isMediaGranted) isMediaGranted = media

                val notif = checkNotificationGranted()
                if (notif != isNotificationGranted) isNotificationGranted = notif

                val files = checkAllFilesGranted()
                if (files != isAllFilesGranted) isAllFilesGranted = files
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun advanceOrFinish() {
        if (currentIndex < steps.lastIndex) {
            currentIndex++
        } else {
            onComplete()
        }
    }

    val mediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val next = granted || checkMediaGranted()
        if (next != isMediaGranted) isMediaGranted = next
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val next = granted || checkNotificationGranted()
        if (next != isNotificationGranted) isNotificationGranted = next
    }

    val allFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val next = checkAllFilesGranted()
        if (next != isAllFilesGranted) isAllFilesGranted = next
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onRestoreBackup(uri)
            isBackupRestored = true
        }
    }

    fun requestAllFilesAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
            runCatching {
                allFilesLauncher.launch(intent)
            }.onFailure {
                val fallback = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                runCatching { allFilesLauncher.launch(fallback) }
            }
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            CornerExpressiveShapesBackdrop()

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = Dimens.Space20, vertical = Dimens.Space16)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.CenterStart) {
                        if (currentIndex > 0) {
                            IconButton(onClick = { currentIndex-- }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.back_desc),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Dimens.Space6),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        steps.forEachIndexed { index, _ ->
                            val isActive = index == currentIndex
                            val isDone = index < currentIndex
                            val pillWidth by animateDpAsState(
                                targetValue = if (isActive) 28.dp else 8.dp,
                                animationSpec = spring(
                                    dampingRatio = 0.72f,
                                    stiffness = Spring.StiffnessMediumLow
                                ),
                                label = "step_pill_w"
                            )
                            Box(
                                modifier = Modifier
                                    .height(8.dp)
                                    .width(pillWidth)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            isActive -> MaterialTheme.colorScheme.primary
                                            isDone -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                            else -> MaterialTheme.colorScheme.surfaceContainerHighest
                                        }
                                    )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))
                    Spacer(modifier = Modifier.size(40.dp))
                }

                Spacer(modifier = Modifier.height(Dimens.Space12))

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = currentStep,
                        contentAlignment = Alignment.Center,
                        transitionSpec = {
                            val isForward = targetState.ordinal >= initialState.ordinal
                            val slideSpec = spring<IntOffset>(
                                dampingRatio = 0.86f,
                                stiffness = Spring.StiffnessMediumLow
                            )
                            val scaleSpec = spring<Float>(
                                dampingRatio = 0.86f,
                                stiffness = Spring.StiffnessMediumLow
                            )

                            val slideIn = slideInHorizontally(
                                animationSpec = slideSpec
                            ) { fullWidth ->
                                if (isForward) fullWidth else -fullWidth
                            } + scaleIn(
                                initialScale = 0.95f,
                                animationSpec = scaleSpec
                            ) + fadeIn(
                                animationSpec = tween(220, easing = FastOutSlowInEasing)
                            )

                            val slideOut = slideOutHorizontally(
                                animationSpec = tween(220, easing = FastOutSlowInEasing)
                            ) { fullWidth ->
                                if (isForward) -fullWidth / 3 else fullWidth / 3
                            } + scaleOut(
                                targetScale = 0.95f,
                                animationSpec = tween(220, easing = FastOutSlowInEasing)
                            ) + fadeOut(
                                animationSpec = tween(180, easing = FastOutSlowInEasing)
                            )

                            slideIn togetherWith slideOut using SizeTransform(clip = false)
                        },
                        label = "onboarding_step_content"
                    ) { step ->
                        when (step) {
                            SetupStep.WELCOME -> WelcomeStepContent()

                            SetupStep.MEDIA -> PermissionStepContent(
                                icon = Icons.Rounded.LibraryMusic,
                                iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                                title = stringResource(R.string.onboarding_media_title),
                                subtitle = stringResource(R.string.onboarding_media_subtitle),
                                highlights = listOf(
                                    stringResource(R.string.onboarding_media_bullet_1),
                                    stringResource(R.string.onboarding_media_bullet_2)
                                ),
                                isGranted = isMediaGranted,
                                grantedLabel = stringResource(R.string.onboarding_media_granted)
                            )

                            SetupStep.NOTIFICATIONS -> PermissionStepContent(
                                icon = Icons.Rounded.NotificationsActive,
                                iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                                title = stringResource(R.string.onboarding_notif_title),
                                subtitle = stringResource(R.string.onboarding_notif_subtitle),
                                highlights = listOf(
                                    stringResource(R.string.onboarding_notif_bullet_1),
                                    stringResource(R.string.onboarding_notif_bullet_2)
                                ),
                                isGranted = isNotificationGranted,
                                grantedLabel = stringResource(R.string.onboarding_notif_granted)
                            )

                            SetupStep.ALL_FILES -> PermissionStepContent(
                                icon = Icons.Rounded.FolderOpen,
                                iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                                title = stringResource(R.string.onboarding_files_title),
                                subtitle = stringResource(R.string.onboarding_files_subtitle),
                                highlights = listOf(
                                    stringResource(R.string.onboarding_files_bullet_1),
                                    stringResource(R.string.onboarding_files_bullet_2)
                                ),
                                isGranted = isAllFilesGranted,
                                grantedLabel = stringResource(R.string.onboarding_files_granted)
                            )

                            SetupStep.RESTORE -> {
                                if (!isBackupRestored && isAllFilesGranted && detectedBackups.isNotEmpty()) {
                                    RestoreBackupsStepContent(
    backups = detectedBackups,
    title = stringResource(R.string.onboarding_restore_title),
    subtitle = stringResource(R.string.onboarding_restore_subtitle),
    onSelectBackup = { file ->
        pendingRestoreFile = file
    }
)

                                } else {
                                    PermissionStepContent(
                                        icon = Icons.Rounded.SettingsBackupRestore,
                                        iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        title = stringResource(R.string.onboarding_restore_title),
                                        subtitle = stringResource(R.string.onboarding_restore_subtitle),
                                        highlights = listOf(
                                            stringResource(R.string.onboarding_restore_bullet_1),
                                            stringResource(R.string.onboarding_restore_bullet_2)
                                        ),
                                        isGranted = isBackupRestored,
                                        grantedLabel = stringResource(R.string.onboarding_restore_done)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(Dimens.Space16))

                val primaryLabel = stringResource(
                    when (currentStep) {
                        SetupStep.WELCOME -> R.string.onboarding_start_action
                        SetupStep.MEDIA -> {
                            if (isMediaGranted) R.string.onboarding_continue_action
                            else R.string.onboarding_media_action
                        }
                        SetupStep.NOTIFICATIONS -> {
                            if (isNotificationGranted) R.string.onboarding_continue_action
                            else R.string.onboarding_notif_action
                        }
                        SetupStep.ALL_FILES -> {
                            if (isAllFilesGranted) R.string.onboarding_continue_action
                            else R.string.onboarding_open_settings_action
                        }
                        SetupStep.RESTORE -> {
                            if (isBackupRestored) R.string.onboarding_done_action
                            else R.string.onboarding_restore_action
                        }
                    }
                )

                val showSkipButton = (currentStep == SetupStep.NOTIFICATIONS && !isNotificationGranted) ||
                    (currentStep == SetupStep.ALL_FILES && !isAllFilesGranted) ||
                    (currentStep == SetupStep.RESTORE && !isBackupRestored)

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Dimens.Space8),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Button(
                        onClick = {
                            when (currentStep) {
                                SetupStep.WELCOME -> advanceOrFinish()
                                SetupStep.MEDIA -> {
                                    if (isMediaGranted) advanceOrFinish()
                                    else mediaLauncher.launch(mediaPermission)
                                }
                                SetupStep.NOTIFICATIONS -> {
                                    if (isNotificationGranted) advanceOrFinish()
                                    else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        isNotificationGranted = true
                                    }
                                }
                                SetupStep.ALL_FILES -> {
                                    if (isAllFilesGranted) advanceOrFinish()
                                    else requestAllFilesAccess()
                                }
                                SetupStep.RESTORE -> {
                                    if (isBackupRestored) onComplete()
                                    else restoreLauncher.launch(arrayOf("application/zip", "application/json", "*/*"))
                                }
                            }
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                    ) {
                        Text(
                            text = primaryLabel,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (showSkipButton) {
                        TextButton(
                            onClick = { advanceOrFinish() },
                            modifier = Modifier.height(44.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    if (currentStep == SetupStep.RESTORE) R.string.onboarding_finish_later_action
                                    else R.string.onboarding_skip_action
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.height(44.dp))
                    }
                }
            }
        }
    }
    
    pendingRestoreFile?.let { file ->
    RestoreBackupConfirmSheet(
        fileName = file.name,
        onDismiss = { pendingRestoreFile = null },
        onConfirm = {
            onRestoreBackup(Uri.fromFile(file))
            isBackupRestored = true
            pendingRestoreFile = null
        }
    )
    }
}

private fun isValidBackupZip(file: File): Boolean = runCatching {
    ZipInputStream(FileInputStream(file)).use { zip ->
        var entry = zip.nextEntry
        while (entry != null) {
            if (!entry.isDirectory && entry.name == "backup.json") {
                return@runCatching true
            }
            zip.closeEntry()
            entry = zip.nextEntry
        }
    }
    false
}.getOrDefault(false)
