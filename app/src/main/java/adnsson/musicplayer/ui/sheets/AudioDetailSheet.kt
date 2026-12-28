package adnsson.musicplayer.ui.sheets

import androidx.compose.ui.unit.max
import androidx.compose.animation.core.animateDp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.RectangleShape
import adnsson.musicplayer.ui.components.feedback.ExpressiveLoadingIndicator
import adnsson.musicplayer.R
import adnsson.musicplayer.data.audio.startsWith
import adnsson.musicplayer.model.Song
import adnsson.musicplayer.player.audio.BitPerfectStatus
import adnsson.musicplayer.player.audio.DsdAudioRenderer
import adnsson.musicplayer.player.audio.EqualizerUiState
import adnsson.musicplayer.ui.components.sheet.AudioInfoSectionCard
import adnsson.musicplayer.ui.theme.Dimens
import adnsson.musicplayer.util.PreferenceCategoryHeader
import adnsson.musicplayer.util.formatDuration
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.media3.common.util.UnstableApi
import com.decent.usbaudio.UsbAudioDevice
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class TechnicalAudioInfo(
    val quality: String,
    val isLossless: Boolean,
    val format: String,
    val codec: String,
    val sampleRate: String,
    val bitDepth: String,
    val channels: String,
    val bitrate: String,
    val location: String,
    val signalPath: String,
    val isBitPerfectHighlight: Boolean,
    val dsdOutputModeLabel: String?,
    val isDsdModeHighlight: Boolean,
    val decoder: String,
    val outputDevice: String,
    val currentOutputFormat: String,
    val isOutputHighlight: Boolean,
    val deviceSampleRates: String,
    val deviceFormats: String
)

private fun queryFfmpegDecoderInfo(): String? {
    return try {
        val utilClass = Class.forName("androidx.media3.decoder.ffmpeg.FfmpegLibrary")
        val isAvail = utilClass.getMethod("isAvailable").invoke(null) as? Boolean ?: false
        if (!isAvail) return null
        val version = runCatching {
            utilClass.getMethod("getVersion").invoke(null) as? String
        }.getOrNull()
        if (!version.isNullOrBlank()) "Media3 FFmpeg ($version) • Software" else "Media3 FFmpeg • Software"
    } catch (_: Throwable) {
        null
    }
}

private fun isLibflacAvailable(): Boolean {
    return try {
        val flacClass = Class.forName("androidx.media3.decoder.flac.FlacLibrary")
        flacClass.getMethod("isAvailable").invoke(null) as? Boolean ?: false
    } catch (_: Throwable) {
        false
    }
}

private fun formatSampleRateHz(rateHz: Int): String {
    return if (rateHz % 1000 == 0) {
        "${rateHz / 1000} kHz"
    } else {
        String.format(Locale.US, "%.1f kHz", rateHz / 1000f)
    }
}

@OptIn(UnstableApi::class)
private fun inspectTechnicalAudioInfo(
    context: Context,
    song: Song,
    specs: Triple<String, String, String>,
    bitPerfectStatus: BitPerfectStatus,
    dsdPlaybackInfo: DsdAudioRenderer.DsdPlaybackInfo?
): TechnicalAudioInfo {
    val fmtUpper = specs.first.uppercase(Locale.US)
    val isDsdTrack = fmtUpper in setOf("DSD", "DSF", "DFF")
    val isLossless = fmtUpper in listOf("FLAC", "WAV", "ALAC", "PCM", "AIFF", "DSD", "DSF", "DFF", "APE", "WV")
    val quality = context.getString(if (isLossless) R.string.audio_lossless else R.string.audio_lossy)

    var mimeType = "audio/${fmtUpper.lowercase(Locale.US)}"
    var channelCount = 2
    var extractedBitrateBps = 0

    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(context, song.uri, null)
        if (extractor.trackCount > 0) {
            val mf = extractor.getTrackFormat(0)
            if (mf.containsKey(MediaFormat.KEY_MIME)) {
                mimeType = mf.getString(MediaFormat.KEY_MIME) ?: mimeType
            }
            if (mf.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                channelCount = mf.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            }
            if (mf.containsKey(MediaFormat.KEY_BIT_RATE)) {
                extractedBitrateBps = mf.getInteger(MediaFormat.KEY_BIT_RATE)
            }
        }
    } catch (e: Exception) {
        android.util.Log.w("MusicPlayer.AudioDetailSheet", "Handled exception", e)
    } finally {
        try {
            extractor.release()
        } catch (e: Exception) {
            android.util.Log.w("MusicPlayer.AudioDetailSheet", "Handled exception", e)
        }
    }

    val durationSec = (song.durationMs / 1000.0).coerceAtLeast(1.0)
    val actualBitrateKbps = if (extractedBitrateBps > 0) {
        extractedBitrateBps / 1000
    } else {
        ((song.sizeBytes * 8.0) / durationSec / 1000.0).roundToInt()
    }

    val channelsLabel = when (channelCount) {
        1 -> context.getString(R.string.audio_mono)
        2 -> context.getString(R.string.audio_stereo)
        else -> context.getString(R.string.audio_channels_format, channelCount)
    }

    val ffmpegDecoderFormats = setOf(
        "APE", "WMA", "ALAC", "AC3", "EAC3", "DTS", "MP2", "MP3", "AAC", "M4A", "OGG", "OPUS", "VORBIS", "AIFF", "FLAC"
    )
    val ffmpegInfo = queryFfmpegDecoderInfo()

    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val sysSampleRateStr = audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)
    val sysRateHz = sysSampleRateStr?.toIntOrNull() ?: 48000

    val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    val preferredDevice = outputs.firstOrNull {
        it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
    } ?: outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER } ?: outputs.firstOrNull()

    val isUsbDac = bitPerfectStatus.isBitPerfectActive ||
            preferredDevice?.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
            preferredDevice?.type == AudioDeviceInfo.TYPE_USB_DEVICE
    val deviceTypeLabel = when {
        isUsbDac -> context.getString(R.string.audio_out_usb)
        preferredDevice?.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            preferredDevice?.type == AudioDeviceInfo.TYPE_WIRED_HEADSET -> context.getString(R.string.audio_out_wired)
        preferredDevice?.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP"
        else -> context.getString(R.string.audio_out_speaker)
    }
    val productName = bitPerfectStatus.usbDeviceName?.takeIf { it.isNotBlank() }
        ?: preferredDevice?.productName?.toString()?.takeIf { it.isNotBlank() }
        ?: Build.MODEL
    val outputDeviceText = "$deviceTypeLabel • $productName"

    val devRates = preferredDevice?.sampleRates?.takeIf { it.isNotEmpty() }
        ?.joinToString(", ") { r -> formatSampleRateHz(r) }
        ?: formatSampleRateHz(sysRateHz)

    val devFormats = preferredDevice?.encodings?.takeIf { it.isNotEmpty() }
        ?.toList()
        ?.mapNotNull { enc ->
            when (enc) {
                AudioFormat.ENCODING_PCM_16BIT -> "16-bit"
                AudioFormat.ENCODING_PCM_24BIT_PACKED -> "24-bit"
                AudioFormat.ENCODING_PCM_32BIT -> "32-bit"
                AudioFormat.ENCODING_PCM_FLOAT -> "Float"
                else -> null
            }
        }?.distinct()?.joinToString(", ")?.ifBlank { "16-bit" } ?: "16-bit"

    val dacPcmBitDepth = if (bitPerfectStatus.isBitPerfectActive) {
        UsbAudioDevice.getInstance(context).getBestPcmBitDepth()
    } else {
        16
    }

    val effectiveDsdMode = when {
        !isDsdTrack -> null
        !bitPerfectStatus.isBitPerfectActive -> DsdAudioRenderer.DsdOutputMode.PCM
        else -> dsdPlaybackInfo?.mode ?: DsdAudioRenderer.DsdOutputMode.PCM
    }

    val dsdOutputModeLabel = when (effectiveDsdMode) {
        DsdAudioRenderer.DsdOutputMode.NATIVE_DSD -> "Native DSD (Direct 1-bit)"
        DsdAudioRenderer.DsdOutputMode.DOP -> "DoP (DSD over PCM)"
        DsdAudioRenderer.DsdOutputMode.PCM -> "PCM (FIR Decimation)"
        null -> null
    }

    val isDsdModeHighlight = effectiveDsdMode == DsdAudioRenderer.DsdOutputMode.NATIVE_DSD ||
        effectiveDsdMode == DsdAudioRenderer.DsdOutputMode.DOP

    val decoderName = when {
        isDsdTrack -> when (effectiveDsdMode) {
            DsdAudioRenderer.DsdOutputMode.NATIVE_DSD -> "Native DSD (1-bit Raw) • Hardware"
            DsdAudioRenderer.DsdOutputMode.DOP -> "DSD over PCM (DoP) • Bit-Exact"
            else -> {
                val pcmDecRate = dsdPlaybackInfo?.outputSampleRate?.let { formatSampleRateHz(it) }
                if (pcmDecRate != null) {
                    "DSD → PCM ($pcmDecRate) • Software"
                } else {
                    "DSD → PCM (FIR Decimation) • Software"
                }
            }
        }
        fmtUpper == "FLAC" && isLibflacAvailable() -> context.getString(R.string.decoder_libflac)
        fmtUpper in setOf("APE", "WMA", "ALAC", "AC3", "EAC3", "DTS", "MP2") && ffmpegInfo != null -> ffmpegInfo
        else -> try {
            val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            val match = codecList.codecInfos.firstOrNull { info ->
                !info.isEncoder && info.supportedTypes.any { it.equals(mimeType, ignoreCase = true) }
            }
            if (match != null) {
                val isSw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    match.isSoftwareOnly
                } else {
                    match.name.startsWith("c2.android") || match.name.startsWith("OMX.google")
                }
                context.getString(R.string.decoder_format, match.name, context.getString(if (isSw) R.string.decoder_software else R.string.decoder_hardware))
            } else if (fmtUpper in ffmpegDecoderFormats && ffmpegInfo != null) {
                ffmpegInfo
            } else {
                context.getString(R.string.decoder_builtin)
            }
        } catch (e: Exception) {
            android.util.Log.w("MusicPlayer.AudioDetailSheet", "Handled exception", e)
            if (fmtUpper in ffmpegDecoderFormats && ffmpegInfo != null) ffmpegInfo else context.getString(R.string.decoder_builtin)
        }
    }

    val parentFolder = File(song.filePath).parentFile?.name ?: context.getString(R.string.audio_location_shared)

    val resolvedSignalPath = when {
        isDsdTrack && bitPerfectStatus.isBitPerfectActive -> when (effectiveDsdMode) {
            DsdAudioRenderer.DsdOutputMode.NATIVE_DSD -> "USB Bit-Perfect • Native DSD"
            DsdAudioRenderer.DsdOutputMode.DOP -> "USB Bit-Perfect • DoP"
            else -> context.getString(R.string.signal_usb_direct_dsd_pcm)
        }
        isDsdTrack && !bitPerfectStatus.isBitPerfectActive ->
            context.getString(R.string.signal_system_mixer_dsd_pcm)
        bitPerfectStatus.isBitPerfectActive && isUsbDac ->
            context.getString(R.string.signal_bit_perfect_exclusive)
        bitPerfectStatus.isBitPerfectActive ->
            context.getString(R.string.signal_bit_perfect_direct)
        isUsbDac ->
            context.getString(R.string.signal_usb_mixer)
        else ->
            context.getString(R.string.signal_system_mixer)
    }

    val currentOutputFormat = when {
        isDsdTrack && bitPerfectStatus.isBitPerfectActive -> when (effectiveDsdMode) {
            DsdAudioRenderer.DsdOutputMode.NATIVE_DSD ->
                "Native DSD • ${specs.second} • ${specs.third}"
            DsdAudioRenderer.DsdOutputMode.DOP -> {
                val dopRateStr = dsdPlaybackInfo?.outputSampleRate?.let { formatSampleRateHz(it) } ?: "176.4 kHz"
                "DoP • ${dacPcmBitDepth}-bit • $dopRateStr"
            }
            else -> {
                val pcmRateHz = dsdPlaybackInfo?.outputSampleRate
                    ?: if (specs.third.contains("3.1") || specs.third.contains("6.1")) 192000 else 176400
                "PCM • ${dacPcmBitDepth}-bit • ${formatSampleRateHz(pcmRateHz)}"
            }
        }
        isDsdTrack && !bitPerfectStatus.isBitPerfectActive ->
            "PCM • 16-bit • ${formatSampleRateHz(sysRateHz)}"
        bitPerfectStatus.isBitPerfectActive ->
            "${specs.second} • ${specs.third}"
        else ->
            "16-bit • ${formatSampleRateHz(sysRateHz)}"
    }

    val isSignalHighlight = if (isDsdTrack) {
        bitPerfectStatus.isBitPerfectActive && isDsdModeHighlight
    } else {
        bitPerfectStatus.isBitPerfectActive
    }

    val isOutputHighlight = if (isDsdTrack) {
        bitPerfectStatus.isBitPerfectActive && isDsdModeHighlight
    } else {
        bitPerfectStatus.isBitPerfectActive
    }

    return TechnicalAudioInfo(
        quality = quality,
        isLossless = isLossless,
        format = fmtUpper,
        codec = "$fmtUpper • $mimeType",
        sampleRate = specs.third,
        bitDepth = specs.second,
        channels = channelsLabel,
        bitrate = String.format(Locale.US, "%,d kbps", actualBitrateKbps),
        location = parentFolder,
        signalPath = resolvedSignalPath,
        isBitPerfectHighlight = isSignalHighlight,
        dsdOutputModeLabel = dsdOutputModeLabel,
        isDsdModeHighlight = isDsdModeHighlight,
        decoder = decoderName,
        outputDevice = outputDeviceText,
        currentOutputFormat = currentOutputFormat,
        isOutputHighlight = isOutputHighlight,
        deviceSampleRates = devRates,
        deviceFormats = devFormats
    )
}

@OptIn(UnstableApi::class)
@Composable
@kotlin.OptIn(androidx.compose.animation.ExperimentalAnimationApi::class)
internal fun AudioDetailSheet(
    visible: Boolean,
    song: Song,
    specs: Triple<String, String, String>,
    bitPerfectStatus: BitPerfectStatus,
    eqState: EqualizerUiState,
    onDismiss: () -> Unit,
    onCoverChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val dsdPlaybackInfo by DsdAudioRenderer.activePlaybackInfo.collectAsState()

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        modifier = Modifier.zIndex(6f)
    ) {
        var techInfo by remember(song.id, specs, bitPerfectStatus, dsdPlaybackInfo) {
            mutableStateOf<TechnicalAudioInfo?>(null)
        }
        LaunchedEffect(song.id, specs, bitPerfectStatus, dsdPlaybackInfo) {
            techInfo = withContext(Dispatchers.IO) {
                inspectTechnicalAudioInfo(context, song, specs, bitPerfectStatus, dsdPlaybackInfo)
            }
        }

        val listState = rememberLazyListState()
        val slideCorner by transition.animateDp(label = "audio_detail_corner") {
            if (it == EnterExitState.Visible) 0.dp else 48.dp
        }
        val sheetOffsetY = remember { Animatable(0f) }
        val dismissThresholdPx = 140f

        // The content behind is skipped only while the sheet rests fully open.
        val covering by remember {
            derivedStateOf {
                transition.currentState == EnterExitState.Visible &&
                    transition.targetState == EnterExitState.Visible &&
                    sheetOffsetY.value <= 0.5f
            }
        }
        val currentOnCoverChange by rememberUpdatedState(onCoverChange)
        LaunchedEffect(covering) { currentOnCoverChange(covering) }
        DisposableEffect(Unit) { onDispose { currentOnCoverChange(false) } }

        val finishDrag: (Float) -> Unit = { velocityY ->
            if (sheetOffsetY.value > dismissThresholdPx || velocityY > 900f) {
                currentOnDismiss()
            } else {
                scope.launch {
                    sheetOffsetY.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    )
                }
            }
        }

        val sheetNestedScroll = remember(listState) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (source == NestedScrollSource.UserInput && available.y < 0f && sheetOffsetY.value > 0f) {
                        val newOffset = (sheetOffsetY.value + available.y).coerceAtLeast(0f)
                        val consumedY = newOffset - sheetOffsetY.value
                        scope.launch { sheetOffsetY.snapTo(newOffset) }
                        return Offset(0f, consumedY)
                    }
                    return Offset.Zero
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource
                ): Offset {
                    val isAtTop = listState.firstVisibleItemIndex == 0 &&
                        listState.firstVisibleItemScrollOffset == 0
                    if (source == NestedScrollSource.UserInput && available.y > 0f && isAtTop) {
                        val newOffset = (sheetOffsetY.value + available.y).coerceAtLeast(0f)
                        scope.launch { sheetOffsetY.snapTo(newOffset) }
                        return Offset(0f, available.y)
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (sheetOffsetY.value > 0f) {
                        finishDrag(available.y)
                        return available
                    }
                    return Velocity.Zero
                }

                override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                    if (sheetOffsetY.value > 0f) {
                        finishDrag(available.y)
                        return available
                    }
                    return Velocity.Zero
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RectangleShape,
            tonalElevation = 3.dp,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val offsetY = sheetOffsetY.value.coerceAtLeast(0f)
                    translationY = offsetY
                    // Sudut membulat bertahap mengikuti tarikan.
                    val dragCorner = 48.dp * (offsetY / (size.height * 0.35f)).coerceIn(0f, 1f)
                    val corner = max(dragCorner, slideCorner).coerceAtLeast(0.dp)
                    shape = RoundedCornerShape(topStart = corner, topEnd = corner)
                    clip = true
                }
                .nestedScroll(sheetNestedScroll)
                .pointerInput(Unit) {}
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragEnd = { finishDrag(0f) },
                                onDragCancel = { finishDrag(0f) },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    val newOffset = (sheetOffsetY.value + dragAmount).coerceAtLeast(0f)
                                    scope.launch { sheetOffsetY.snapTo(newOffset) }
                                }
                            )
                        }
                        .padding(top = Dimens.Space12, bottom = Dimens.Space6)
                ) {
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(Dimens.Space4)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                    )
                }

                val info = techInfo
                if (info == null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        ExpressiveLoadingIndicator(size = 48.dp)
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(bottom = Dimens.Space32),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Dimens.Space24, vertical = Dimens.Space6)
                            ) {
                                Text(
                                    text = stringResource(R.string.detail_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(Dimens.Space4))
                                Text(
                                    text = "${specs.first} • ${specs.second} • ${specs.third}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        item {
                            PreferenceCategoryHeader(stringResource(R.string.info_section_source))
                            val sourceItems = listOf(
                                Triple(stringResource(R.string.detail_label_quality), info.quality, info.isLossless),
                                Triple(stringResource(R.string.detail_label_format), info.format, false),
                                Triple(stringResource(R.string.detail_label_codec), info.codec, false),
                                Triple(stringResource(R.string.detail_label_sample_rate), info.sampleRate, false),
                                Triple(stringResource(R.string.detail_label_bit_depth), info.bitDepth, false),
                                Triple(stringResource(R.string.detail_label_channels), info.channels, false),
                                Triple(stringResource(R.string.detail_label_bitrate), info.bitrate, false),
                                Triple(stringResource(R.string.detail_label_duration), formatDuration(song.durationMs), false),
                                Triple(
                                    stringResource(R.string.detail_label_size),
                                    String.format(Locale.US, "%.1f MB", song.sizeBytes / (1024.0 * 1024.0)),
                                    false
                                ),
                                Triple(stringResource(R.string.detail_label_location), info.location, false),
                                Triple(stringResource(R.string.detail_label_path), song.filePath, false)
                            )
                            AudioInfoSectionCard(items = sourceItems)
                        }

                        item {
                            PreferenceCategoryHeader(stringResource(R.string.info_section_processing))
                            val eqStatusLabel = when {
                                bitPerfectStatus.isBitPerfectActive -> stringResource(R.string.eq_status_bypassed_bit_perfect)
                                eqState.isEnabled -> stringResource(R.string.eq_status_on_format, eqState.activePresetName)
                                else -> stringResource(R.string.eq_status_off)
                            }
                            val dsdModeRowLabel = stringResource(R.string.detail_label_dsd_output_mode)
                            val processingItems = buildList {
                                add(Triple(stringResource(R.string.detail_label_signal_path), info.signalPath, info.isBitPerfectHighlight))
                                if (info.dsdOutputModeLabel != null) {
                                    add(Triple(dsdModeRowLabel, info.dsdOutputModeLabel, info.isDsdModeHighlight))
                                }
                                add(Triple(stringResource(R.string.detail_label_decoder), info.decoder, false))
                                add(
                                    Triple(
                                        stringResource(R.string.detail_label_equalizer),
                                        eqStatusLabel,
                                        eqState.isEnabled && !bitPerfectStatus.isBitPerfectActive
                                    )
                                )
                            }
                            AudioInfoSectionCard(items = processingItems)
                        }

                        item {
                            PreferenceCategoryHeader(stringResource(R.string.info_section_output))
                            val currentOutputLabel = stringResource(R.string.detail_label_current_output)
                            val outputItems = listOf(
                                Triple(stringResource(R.string.detail_label_device), info.outputDevice, false),
                                Triple(currentOutputLabel, info.currentOutputFormat, info.isOutputHighlight),
                                Triple(stringResource(R.string.detail_label_device_rates), info.deviceSampleRates, false),
                                Triple(stringResource(R.string.detail_label_device_formats), info.deviceFormats, false)
                            )
                            AudioInfoSectionCard(items = outputItems)
                        }
                    }
                }
            }
        }
    }
}
