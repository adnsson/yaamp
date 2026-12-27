package adnsson.musicplayer.ui.screens.player

import androidx.compose.ui.draw.alpha
import adnsson.musicplayer.R
import adnsson.musicplayer.player.audio.AudioEqualizerManager
import adnsson.musicplayer.player.audio.EqPreset
import adnsson.musicplayer.player.audio.EqualizerUiState
import adnsson.musicplayer.ui.components.buttons.SpinningIconButton
import adnsson.musicplayer.ui.components.equalizer.EqBandFaderColumn
import adnsson.musicplayer.ui.components.equalizer.FrequencyResponseCurve
import adnsson.musicplayer.ui.theme.Dimens
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerScreen(
    eqState: EqualizerUiState,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (EqPreset) -> Unit,
    onPreampChange: (Float) -> Unit,
    onBandLevelChange: (Int, Float) -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit,
    swipeRightToClose: Boolean = true,
    carouselPageOffset: Animatable<Float, AnimationVector1D>? = null,
    carouselStepPx: Float = 0f
) {
    val scope = rememberCoroutineScope()
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.tertiary
    val outlineColor = MaterialTheme.colorScheme.outlineVariant

    var isDraggingCarouselBack by remember { mutableStateOf(false) }

    BackHandler(enabled = !isDraggingCarouselBack) {
        onClose()
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(carouselPageOffset, carouselStepPx, swipeRightToClose) {
                var totalDx = 0f
                var isHorizontalSwipe: Boolean? = null

                detectDragGestures(
                    onDragStart = {
                        totalDx = 0f
                        isHorizontalSwipe = null
                        isDraggingCarouselBack = false
                    },
                    onDrag = { change, dragAmount ->
                        if (isHorizontalSwipe == null && (abs(dragAmount.x) > 10f || abs(dragAmount.y) > 10f)) {
                            isHorizontalSwipe = abs(dragAmount.x) > abs(dragAmount.y)
                        }
                        if (isHorizontalSwipe == true) {
                            change.consume()
                            totalDx += dragAmount.x
                            val pager = carouselPageOffset
                            val step = if (carouselStepPx > 1f) carouselStepPx else size.width.toFloat().coerceAtLeast(1f)
                            if (pager != null) {
                                isDraggingCarouselBack = true
                                // Panel EQ ada di posisi 0f; geser kiri (dragAmount.x < 0) mengarah ke 1f (Now Playing)
                                val nextPos = (pager.value - dragAmount.x / step).coerceIn(0f, 1f)
                                scope.launch { pager.snapTo(nextPos) }
                            }
                        }
                    },
                    onDragEnd = {
                        val threshold = 75f
                        if (isHorizontalSwipe == true) {
                            val pager = carouselPageOffset
                            if (pager != null) {
                                val goToNowPlaying = totalDx < -threshold || pager.value >= 0.45f
                                scope.launch {
                                    pager.animateTo(
                                        targetValue = if (goToNowPlaying) 1f else 0f,
                                        animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f)
                                    )
                                    isDraggingCarouselBack = false
                                }
                            } else {
                                isDraggingCarouselBack = false
                                if (swipeRightToClose && totalDx > threshold) {
                                    onClose()
                                } else if (totalDx < -threshold) {
                                    onClose()
                                }
                            }
                        } else {
                            isDraggingCarouselBack = false
                        }
                        isHorizontalSwipe = null
                    },
                    onDragCancel = {
                        val pager = carouselPageOffset
                        if (pager != null && isHorizontalSwipe == true) {
                            scope.launch {
                                pager.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f)
                                )
                                isDraggingCarouselBack = false
                            }
                        } else {
                            isDraggingCarouselBack = false
                        }
                        isHorizontalSwipe = null
                    }
                )
            }
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Dimens.Space16, vertical = Dimens.Space12),
                verticalArrangement = Arrangement.spacedBy(Dimens.Space12)
            ) {
                Surface(
                    shape = RoundedCornerShape(Dimens.Space20),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Dimens.Space20))
                        .clickable(enabled = !eqState.isLocked) {
                            onToggleEnabled(!eqState.isEnabled)
                        }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.Space16, vertical = Dimens.Space14)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.eq_screen_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(Dimens.Space2))
                            Text(
                                text = if (eqState.isLocked) stringResource(R.string.eq_locked_status)
                                else stringResource(
                                    R.string.eq_status_format,
                                    eqState.activePresetName,
                                    stringResource(if (eqState.isEnabled) R.string.eq_state_active else R.string.eq_state_bypassed)
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (eqState.isEnabled) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.width(Dimens.Space8))

                        SpinningIconButton(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.eq_reset_flat_desc),
                            onClick = onReset
                        )

                        Spacer(modifier = Modifier.width(Dimens.Space4))

                        Switch(
                            checked = eqState.isEnabled,
                            enabled = !eqState.isLocked,
                            onCheckedChange = onToggleEnabled
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(Dimens.Space24),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.Space16, vertical = Dimens.Space16)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "+15 dB",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = stringResource(R.string.eq_double_tap_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                            )
                            Text(
                                text = "-15 dB",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.height(Dimens.Space8))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(Dimens.Space6),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            AudioEqualizerManager.BAND_LABELS.forEachIndexed { idx, freqLabel ->
                                val dbVal = eqState.bandLevelsDb.getOrElse(idx) { 0f }
                                EqBandFaderColumn(
                                    freqLabel = freqLabel,
                                    dbValue = dbVal,
                                    enabled = eqState.isEnabled,
                                    onDbChange = { newDb -> onBandLevelChange(idx, newDb) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(Dimens.Space24),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = true)
                        .heightIn(min = 148.dp)
                ) {
                    FrequencyResponseCurve(
                        bandLevelsDb = eqState.bandLevelsDb,
                        isEnabled = eqState.isEnabled,
                        primaryColor = primaryColor,
                        secondaryColor = secondaryColor,
                        gridColor = outlineColor,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = Dimens.Space20, vertical = Dimens.Space16)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(Dimens.Space20),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(Dimens.Space14)) {
                        Text(
                            text = stringResource(R.string.eq_presets_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(Dimens.Space10))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(Dimens.Space8),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState(), enabled = !eqState.isLocked)
                                .alpha(if (eqState.isLocked) 0.38f else 1f)
                        ) {
                            AudioEqualizerManager.PRESETS.forEach { preset ->
                                val selected = eqState.activePresetName.equals(preset.name, ignoreCase = true)
                                Surface(
                                    shape = RoundedCornerShape(Dimens.Space10),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(Dimens.Space10))
                                        .clickable(enabled = !eqState.isLocked) { onSelectPreset(preset) }
                                ) {
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(vertical = Dimens.Space8, horizontal = Dimens.Space12)
                                    )
                                }
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(Dimens.Space20),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = Dimens.Space16, vertical = Dimens.Space12)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(R.string.eq_preamp_gain),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                val sign = if (eqState.preampDb > 0.05f) "+" else ""
                                Text(
                                    text = "$sign${String.format("%.1f", eqState.preampDb)} dB",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = Dimens.Space10, vertical = Dimens.Space3)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(Dimens.Space4))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.Space8),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FilledTonalIconButton(
                                onClick = {
                                    val stepped = (((eqState.preampDb - 0.5f) * 2f).roundToInt() / 2f)
                                        .coerceIn(-12f, 12f)
                                    onPreampChange(stepped)
                                },
                                enabled = eqState.isEnabled && eqState.preampDb > -12f,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Remove,
                                    contentDescription = "-0.5 dB",
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            Slider(
                                value = eqState.preampDb,
                                onValueChange = onPreampChange,
                                valueRange = -12f..12f,
                                enabled = eqState.isEnabled,
                                modifier = Modifier.weight(1f)
                            )

                            FilledTonalIconButton(
                                onClick = {
                                    val stepped = (((eqState.preampDb + 0.5f) * 2f).roundToInt() / 2f)
                                        .coerceIn(-12f, 12f)
                                    onPreampChange(stepped)
                                },
                                enabled = eqState.isEnabled && eqState.preampDb < 12f,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "+0.5 dB",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
