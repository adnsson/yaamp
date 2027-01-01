package adnsson.musicplayer.ui.screens.settings

import adnsson.musicplayer.ui.components.settings.ArcTopAppBar
import androidx.compose.ui.input.nestedscroll.nestedScroll
import adnsson.musicplayer.R
import adnsson.musicplayer.ui.components.buttons.TopBarActionButton
import adnsson.musicplayer.ui.components.settings.AboutRow
import adnsson.musicplayer.ui.components.settings.AppIconImage
import adnsson.musicplayer.ui.components.settings.UpdaterIconButton
import adnsson.musicplayer.ui.components.settings.hasOnlineServices
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.GroupPosition
import adnsson.musicplayer.util.LauncherIcon
import android.content.Context
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animate
import androidx.activity.compose.PredictiveBackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class AboutItem(
    val name: String,
    val icon: ImageVector,
    val url: String?,
    @StringRes val descRes: Int
)

private sealed interface NoticeSource {
    data class AssetFiles(val files: List<String>) : NoticeSource
    data class Section(val file: String, val heading: String) : NoticeSource
}

private data class NoticeEntry(
    val title: String,
    val license: String,
    val icon: ImageVector,
    val source: NoticeSource,
    val onlineOnly: Boolean = false
)

private val thanks = listOf(
    AboutItem(
        "decent-player",
        Icons.Rounded.Usb,
        "https://github.com/Ma145/decent-player",
        R.string.about_desc_decent_player
    )
)

private val library = listOf(
    AboutItem(
        "Jellyfin AndroidX Media",
        Icons.Rounded.Extension,
        "https://github.com/jellyfin/jellyfin-androidx-media",
        R.string.about_desc_jellyfin_media
    ),
    AboutItem(
        "FFmpeg",
        Icons.Rounded.Extension,
        "https://ffmpeg.org",
        R.string.about_desc_ffmpeg
    ),
    AboutItem(
        "libFLAC",
        Icons.Rounded.Extension,
        "https://github.com/xiph/flac",
        R.string.about_desc_libflac
    )
)

private val services = listOf(
    AboutItem(
        "Wikipedia",
        Icons.Rounded.Public,
        "https://www.wikipedia.org",
        R.string.about_desc_wikipedia
    ),
    AboutItem(
        "Deezer",
        Icons.Rounded.Album,
        "https://www.deezer.com",
        R.string.about_desc_deezer
    ),
    AboutItem(
        "iTunes Search",
        Icons.Rounded.MusicNote,
        "https://www.apple.com/itunes/",
        R.string.about_desc_itunes
    ),
    AboutItem(
        "LRCLIB",
        Icons.Rounded.Lyrics,
        "https://lrclib.net",
        R.string.about_desc_lyrics
    ),
    AboutItem(
        "LyricsPlus",
        Icons.Rounded.Lyrics,
        "https://github.com/ibratabian17/lyricsplus",
        R.string.about_desc_lyrics
    ),
    AboutItem(
        "lrc.red",
        Icons.Rounded.Lyrics,
        "https://lrc.red",
        R.string.about_desc_lyrics
    ),
    AboutItem(
        "Zarz-LRC",
        Icons.Rounded.Lyrics,
        "https://lyrics.zarz.moe/",
        R.string.about_desc_lyrics
    )
)

private val mentions = listOf(
    AboutItem(
        "Retro Music",
        Icons.Rounded.MusicNote,
        "https://github.com/RetroMusicPlayer/RetroMusicPlayer",
        R.string.about_desc_retro
    ),
    AboutItem(
        "Mornye",
        Icons.Rounded.Download,
        "https://github.com/mornyeapp/Mornye",
        R.string.about_desc_mornye
    ),
    AboutItem(
        "PixelPlayerOSS",
        Icons.Rounded.PlayCircle,
        "https://github.com/PixelPlayerHQ/PixelPlayerOSS",
        R.string.about_desc_pixelplayer
    )
)

private val noticeEntries = listOf(
    NoticeEntry(
        title = "Overview",
        license = "All components & credits",
        icon = Icons.Rounded.Description,
        source = NoticeSource.Section("third_party_notices.txt", "# Third-party notices")
    ),
    NoticeEntry(
        title = "decent-player",
        license = "MIT License",
        icon = Icons.Rounded.Usb,
        source = NoticeSource.Section("third_party_notices.txt", "## decent-player")
    ),
    NoticeEntry(
        title = "libFLAC 1.4.3",
        license = "BSD-3-Clause",
        icon = Icons.Rounded.Extension,
        source = NoticeSource.Section("third_party_notices.txt", "## libFLAC")
    ),
    NoticeEntry(
        title = "Jellyfin Media3 FFmpeg & FFmpeg",
        license = "GPL-3.0 / LGPL-2.1-or-later",
        icon = Icons.Rounded.Extension,
        source = NoticeSource.AssetFiles(listOf("gpl-3.0.txt"))
    ),
    NoticeEntry(
        title = "AndroidX, Kotlin, Coil, OkHttp & others",
        license = "Apache License 2.0",
        icon = Icons.Rounded.Extension,
        source = NoticeSource.AssetFiles(listOf("apache-2.0.txt"))
    ),
    NoticeEntry(
        title = "Online services",
        license = "Terms of respective providers / CC BY-SA",
        icon = Icons.Rounded.Public,
        source = NoticeSource.Section("third_party_notices.txt", "## Online services (online version only)"),
        onlineOnly = true
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val info = remember { context.packageManager.getPackageInfo(context.packageName, 0) }
    val iconRes = remember { LauncherIcon.current(context).iconRes }
    val visibleNotices = remember {
        noticeEntries.filter { hasOnlineServices || !it.onlineOnly }
    }
    var showNoticesList by remember { mutableStateOf(false) }
    var document by remember { mutableStateOf<Pair<String, NoticeSource>?>(null) }
    val overlayVisible = showNoticesList || document != null

    val screenBack = predictiveBackSlide(enabled = !overlayVisible, onBack = onBack)

    fun link(url: String?): (() -> Unit)? =
        url?.let { { runCatching { uriHandler.openUri(it) }; Unit } }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())

    Scaffold(
        modifier = screenBack.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            ArcTopAppBar(
                title = stringResource(R.string.settings_category_about),
                onBack = onBack,
                scrollBehavior = scrollBehavior
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .verticalScroll(rememberScrollState())
                .padding(Dimens.Space16)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(Dimens.Space16)
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    AppIconImage(iconRes = iconRes, size = 96.dp)

                    Spacer(Modifier.height(Dimens.Space12))
                    Text("Plug&Play", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)

                    Spacer(Modifier.height(Dimens.Space12))
                    Text(
                        stringResource(R.string.about_tagline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Spacer(Modifier.height(Dimens.Space12))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.Space8),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.Space6),
                                modifier = Modifier.padding(horizontal = Dimens.Space12)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "v${info.versionName} beta",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                        if (hasOnlineServices) {
                            UpdaterIconButton(
                                modifier = Modifier.fillMaxHeight()
                            )
                        }
                    }
                }
            }

            AboutGroup(R.string.about_thanks) {
                thanks.forEachIndexed { i, item ->
                    AboutRow(
                        title = item.name,
                        icon = item.icon,
                        position = positionOf(i, thanks.size),
                        subtitle = stringResource(item.descRes),
                        onClick = link(item.url)
                    )
                }
            }
            AboutGroup(R.string.about_library) {
                library.forEachIndexed { i, item ->
                    AboutRow(
                        title = item.name,
                        icon = item.icon,
                        position = positionOf(i, library.size),
                        subtitle = stringResource(item.descRes),
                        onClick = link(item.url)
                    )
                }
            }
            if (hasOnlineServices) {
                AboutGroup(R.string.about_third_party) {
                    services.forEachIndexed { i, item ->
                        AboutRow(
                            title = item.name,
                            icon = item.icon,
                            position = positionOf(i, services.size),
                            subtitle = stringResource(item.descRes),
                            onClick = link(item.url)
                        )
                    }
                }
            }
            AboutGroup(R.string.about_mentions) {
                mentions.forEachIndexed { i, item ->
                    AboutRow(
                        title = item.name,
                        icon = item.icon,
                        position = positionOf(i, mentions.size),
                        subtitle = stringResource(item.descRes),
                        onClick = link(item.url)
                    )
                }
            }
            AboutGroup(R.string.about_license) {
                val license = stringResource(R.string.about_license)
                AboutRow(license, Icons.Rounded.Gavel, GroupPosition.TOP, "GNU GPL v3.0") {
                    document = license to NoticeSource.AssetFiles(listOf("gpl-3.0.txt"))
                }
                val notices = stringResource(R.string.about_notices)
                AboutRow(
                    notices,
                    Icons.Rounded.Description,
                    GroupPosition.BOTTOM,
                    stringResource(R.string.about_notices_desc)
                ) {
                    showNoticesList = true
                }
            }
        }
    }

    // Simpan dokumen terakhir supaya isinya tidak berganti saat animasi keluar
    var lastDocument by remember { mutableStateOf<Pair<String, NoticeSource>?>(null) }
    if (overlayVisible) lastDocument = document
    AnimatedVisibility(
        visible = overlayVisible,
        enter = slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { it },
        exit = slideOutHorizontally(tween(230, easing = FastOutSlowInEasing)) { it }
    ) {
        val requestClose = {
            document = null
            showNoticesList = false
        }
        val activeDoc = lastDocument
        val headerTitle = activeDoc?.first ?: stringResource(R.string.about_notices)

        val handleBack: () -> Unit = {
            if (activeDoc != null && showNoticesList) {
                document = null
            } else {
                requestClose()
            }
        }

        val backToList = activeDoc != null && showNoticesList
        var detailBackProgress by remember { mutableFloatStateOf(0f) }
        val detailScope = rememberCoroutineScope()

        PredictiveBackHandler(enabled = overlayVisible && backToList) { events ->
            try {
                events.collect { detailBackProgress = it.progress }
                document = null
                detailBackProgress = 0f
            } catch (e: CancellationException) {
                detailScope.launch {
                    animate(detailBackProgress, 0f) { value, _ -> detailBackProgress = value }
                }
                throw e
            }
        }

        val overlayBack = predictiveBackSlide(
            enabled = overlayVisible && !backToList,
            onBack = handleBack
        )

        Scaffold(
            modifier = overlayBack,
            containerColor = MaterialTheme.colorScheme.surface,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    title = {
                        AnimatedContent(
                            targetState = headerTitle,
                            transitionSpec = {
                                val isOpeningDetail = activeDoc != null
                                if (isOpeningDetail) {
                                    (slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { it / 4 } +
                                        fadeIn(tween(220))) togetherWith
                                        (slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { -it / 4 } +
                                            fadeOut(tween(150)))
                                } else {
                                    (slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { -it / 4 } +
                                        fadeIn(tween(220))) togetherWith
                                        (slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { it / 4 } +
                                            fadeOut(tween(150)))
                                }
                            },
                            label = "LicenseHeaderTitle"
                        ) { title ->
                            Text(
                                title,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    },
                    navigationIcon = {
                        Box(Modifier.padding(start = Dimens.Space12, end = Dimens.Space8)) {
                            TopBarActionButton(
                                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.back_desc),
                                onClick = handleBack,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                )
            }
        ) { overlayPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = overlayPadding.calculateTopPadding())
            ) {
                // Layer bawah: daftar notices (selalu ada saat showNoticesList = true)
                if (showNoticesList) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = Dimens.Space16,
                            end = Dimens.Space16,
                            top = Dimens.Space8,
                            bottom = Dimens.Space16
                        ),
                        verticalArrangement = Arrangement.spacedBy(Dimens.Space2)
                    ) {
                        items(visibleNotices.indices.toList()) { i ->
                            val entry = visibleNotices[i]
                            AboutRow(
                                title = entry.title,
                                icon = entry.icon,
                                position = positionOf(i, visibleNotices.size),
                                subtitle = entry.license,
                                onClick = { document = entry.title to entry.source }
                            )
                        }
                        item {
                            Spacer(Modifier.navigationBarsPadding())
                        }
                    }
                }

                // Layer atas: teks lisensi/notice dengan animasi masuk & peek gesture back
                AnimatedVisibility(
                    visible = document != null,
                    enter = slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { it } +
                        fadeIn(tween(220)),
                    exit = slideOutHorizontally(tween(230, easing = FastOutSlowInEasing)) { it } +
                        fadeOut(tween(180))
                ) {
                    val doc = activeDoc
                    if (doc != null) {
                        val paragraphs by produceState<List<String>>(
                            initialValue = emptyList(),
                            key1 = doc.second
                        ) {
                            value = withContext(Dispatchers.IO) {
                                readNoticeText(context, doc.second)
                            }
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    translationX = detailBackProgress * size.width * 0.85f
                                }
                        ) {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = Dimens.Space16,
                                    end = Dimens.Space16,
                                    top = Dimens.Space8,
                                    bottom = Dimens.Space16
                                ),
                                verticalArrangement = Arrangement.spacedBy(Dimens.Space12)
                            ) {
                                items(paragraphs) { paragraph ->
                                    Text(
                                        paragraph,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                item {
                                    Spacer(Modifier.navigationBarsPadding())
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Layar ikut bergeser selama gesture back; kembali ke tempat kalau gesture dibatalkan. */
@Composable
private fun predictiveBackSlide(enabled: Boolean, onBack: () -> Unit): Modifier {
    var progress by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    PredictiveBackHandler(enabled = enabled) { events ->
        try {
            events.collect { progress = it.progress }
            onBack()
        } catch (e: CancellationException) {
            scope.launch {
                animate(progress, 0f) { value, _ -> progress = value }
            }
            throw e
        }
    }
    return Modifier.graphicsLayer { translationX = progress * size.width * 0.85f }
}

@Composable
private fun AboutGroup(title: Int, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = Dimens.Space16, bottom = Dimens.Space6)
        )
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.Space2), content = content)
    }
}

private fun readNoticeText(
    context: Context,
    source: NoticeSource
): List<String> = when (source) {
    is NoticeSource.AssetFiles -> source.files.flatMap { file ->
        context.assets.open(file).bufferedReader().use { it.readText() }.split("\n\n")
    }
    is NoticeSource.Section -> {
        val raw = context.assets.open(source.file).bufferedReader().use { it.readText() }
        val start = raw.indexOf(source.heading)
        if (start == -1) return listOf(raw)
        val afterHeading = raw.indexOf('\n', start).let { if (it == -1) raw.length else it + 1 }
        val nextHeading = raw.indexOf("\n## ", afterHeading)
        val sectionBody = if (nextHeading == -1) {
            raw.substring(afterHeading)
        } else {
            raw.substring(afterHeading, nextHeading)
        }
        sectionBody.trim().split("\n\n")
    }
}

private fun positionOf(index: Int, size: Int) = when {
    size == 1 -> GroupPosition.SINGLE
    index == 0 -> GroupPosition.TOP
    index == size - 1 -> GroupPosition.BOTTOM
    else -> GroupPosition.MIDDLE
}
