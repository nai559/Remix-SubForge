package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.SineToneGeneratorEngine
import com.example.model.BassPresetPadMode
import com.example.model.QUICK_BASS_PRESETS
import com.example.model.QuickBassPreset
import com.example.ui.components.VirtualSubwooferCard
import com.example.ui.theme.ClipCrimson
import com.example.ui.theme.ClipCrimsonContainer
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.OscilloscopeCyan
import com.example.ui.theme.OscilloscopeCyanContainer
import com.example.ui.theme.RackHairline
import com.example.ui.theme.RackSurfaceElevated
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SubAmber
import com.example.ui.theme.SubAmberBright
import com.example.ui.theme.SubAmberContainer
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ToneGeneratorScreen(
    frequencyHz: Float,
    volume: Float,
    isPlaying: Boolean,
    isAutoSweeping: Boolean,
    smoothGlide: Boolean,
    padMode: BassPresetPadMode,
    activePadHz: Float?,
    isBassDropRunning: Boolean,
    outputLevel: Float,
    onTogglePlayStop: () -> Unit,
    onSetFrequency: (Float) -> Unit,
    onStepFrequency: (Float) -> Unit,
    onSetVolume: (Float) -> Unit,
    onSetSmoothGlide: (Boolean) -> Unit,
    onSetPadMode: (BassPresetPadMode) -> Unit,
    onToggleAutoSweep: () -> Unit,
    onTriggerBassDrop: () -> Unit,
    onPresetPadPress: (Float) -> Unit,
    onPresetPadRelease: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Animated Virtual Subwoofer + Live Sine Wave Oscilloscope
            item(key = "virtual_subwoofer") {
                VirtualSubwooferCard(
                    frequencyHz = frequencyHz,
                    volume = volume,
                    isPlaying = isPlaying,
                    isAutoSweeping = isAutoSweeping,
                    isBassDropRunning = isBassDropRunning,
                    outputLevel = outputLevel,
                    onSubwooferTap = onTogglePlayStop
                )
            }

            // 2. Master Play/Stop + 20–80 Hz Frequency Sweep Slider + Volume Control
            item(key = "sweep_control") {
                FrequencySweepRack(
                    frequencyHz = frequencyHz,
                    volume = volume,
                    isPlaying = isPlaying,
                    isAutoSweeping = isAutoSweeping,
                    smoothGlide = smoothGlide,
                    onTogglePlayStop = onTogglePlayStop,
                    onSetFrequency = onSetFrequency,
                    onStepFrequency = onStepFrequency,
                    onSetVolume = onSetVolume,
                    onSetSmoothGlide = onSetSmoothGlide,
                    onToggleAutoSweep = onToggleAutoSweep
                )
            }

            // 3. Quick Bass Presets & On-the-Fly Bass-Drop / Beat Pad Deck
            item(key = "quick_presets") {
                QuickBassPresetsRack(
                    currentFreqHz = frequencyHz,
                    isPlaying = isPlaying,
                    padMode = padMode,
                    activePadHz = activePadHz,
                    isBassDropRunning = isBassDropRunning,
                    onSetPadMode = onSetPadMode,
                    onTriggerBassDrop = onTriggerBassDrop,
                    onPresetPadPress = onPresetPadPress,
                    onPresetPadRelease = onPresetPadRelease
                )
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun FrequencySweepRack(
    frequencyHz: Float,
    volume: Float,
    isPlaying: Boolean,
    isAutoSweeping: Boolean,
    smoothGlide: Boolean,
    onTogglePlayStop: () -> Unit,
    onSetFrequency: (Float) -> Unit,
    onStepFrequency: (Float) -> Unit,
    onSetVolume: (Float) -> Unit,
    onSetSmoothGlide: (Boolean) -> Unit,
    onToggleAutoSweep: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Primary Transport Row: Play/Stop Tone + Auto Sweep 20-80Hz
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onTogglePlayStop,
                    modifier = Modifier
                        .weight(1.15f)
                        .height(52.dp)
                        .testTag("tone_play_stop_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isPlaying) ClipCrimson else SubAmber,
                        contentColor = if (isPlaying) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(if (isPlaying) R.string.tone_stop else R.string.tone_play),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }

                OutlinedButton(
                    onClick = onToggleAutoSweep,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("tone_auto_sweep_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isAutoSweeping) OscilloscopeCyan else RackHairline
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isAutoSweeping) OscilloscopeCyanContainer else ObsidianCanvas,
                        contentColor = if (isAutoSweeping) OscilloscopeCyan else TextSecondary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.SwapHoriz,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (isAutoSweeping) R.string.tone_stop_sweep else R.string.tone_auto_sweep
                        ),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            // Frequency Header + Precision -1 Hz / +1 Hz Steppers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        tint = SubAmberBright,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.tone_sweep_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "20 Hz – 80 Hz Car Audio Band",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = { onStepFrequency(-1f) },
                        modifier = Modifier.testTag("tone_freq_minus_button"),
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = ObsidianCanvas,
                            contentColor = SubAmberBright
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Remove,
                            contentDescription = "Decrease frequency by 1 Hz",
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ObsidianCanvas,
                        border = BorderStroke(1.dp, SubAmber.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.1f Hz", frequencyHz),
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                            color = SubAmberBright,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    IconButton(
                        onClick = { onStepFrequency(1f) },
                        modifier = Modifier.testTag("tone_freq_plus_button"),
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = ObsidianCanvas,
                            contentColor = SubAmberBright
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Increase frequency by 1 Hz",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // 20 Hz - 80 Hz Smooth Sweep Slider + Calibrated Scale Ticks
            Column(modifier = Modifier.fillMaxWidth()) {
                Slider(
                    value = frequencyHz.coerceIn(
                        SineToneGeneratorEngine.MIN_FREQ_HZ,
                        SineToneGeneratorEngine.MAX_FREQ_HZ
                    ),
                    onValueChange = { raw ->
                        val snapped = (raw * 2f).roundToInt() / 2f // 0.5 Hz resolution
                        onSetFrequency(snapped)
                    },
                    valueRange = SineToneGeneratorEngine.MIN_FREQ_HZ..SineToneGeneratorEngine.MAX_FREQ_HZ,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tone_frequency_sweep_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = SubAmberBright,
                        activeTrackColor = SubAmber,
                        inactiveTrackColor = RackHairline
                    )
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    listOf("20", "30", "40", "50", "60", "70", "80 Hz").forEach { tick ->
                        Text(
                            text = tick,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }
            }

            // Master Output Level Slider
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VolumeUp,
                            contentDescription = null,
                            tint = OscilloscopeCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.tone_output_level),
                            style = MaterialTheme.typography.labelLarge,
                            color = TextSecondary
                        )
                    }
                    Text(
                        text = "${(volume * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                        color = OscilloscopeCyan
                    )
                }
                Slider(
                    value = volume.coerceIn(0f, 1f),
                    onValueChange = onSetVolume,
                    valueRange = 0f..1f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tone_volume_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = OscilloscopeCyan,
                        activeTrackColor = OscilloscopeCyan,
                        inactiveTrackColor = RackHairline
                    )
                )
            }

            // Smooth Glide Toggle Row
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ObsidianCanvas,
                border = BorderStroke(1.dp, RackHairline)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.tone_smooth_glide),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Silky analog pitch glide between frequencies without clicks",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Switch(
                        checked = smoothGlide,
                        onCheckedChange = onSetSmoothGlide,
                        modifier = Modifier.testTag("tone_smooth_glide_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
                            checkedTrackColor = SignalEmerald
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickBassPresetsRack(
    currentFreqHz: Float,
    isPlaying: Boolean,
    padMode: BassPresetPadMode,
    activePadHz: Float?,
    isBassDropRunning: Boolean,
    onSetPadMode: (BassPresetPadMode) -> Unit,
    onTriggerBassDrop: () -> Unit,
    onPresetPadPress: (Float) -> Unit,
    onPresetPadRelease: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.GraphicEq,
                    contentDescription = null,
                    tint = SubAmberBright,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.tone_presets_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Mode Switcher: Continuous Tune vs Beat & Drop Pads
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BassPresetPadMode.entries.forEach { mode ->
                    val selected = padMode == mode
                    FilterChip(
                        selected = selected,
                        onClick = { onSetPadMode(mode) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("pad_mode_${mode.name.lowercase()}"),
                        label = {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1
                                )
                            }
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SubAmber,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            containerColor = ObsidianCanvas,
                            labelColor = TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = RackHairline,
                            selectedBorderColor = SubAmberBright
                        )
                    )
                }
            }

            Text(
                text = padMode.description,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            // Instant Bass Drop Performance Button (78 -> 28 Hz exponential dive)
            Button(
                onClick = onTriggerBassDrop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("bass_drop_trigger_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isBassDropRunning) ClipCrimson else ClipCrimsonContainer,
                    contentColor = if (isBassDropRunning) MaterialTheme.colorScheme.onError else ClipCrimson
                )
            ) {
                Icon(
                    imageVector = Icons.Filled.Bolt,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isBassDropRunning) "DROPPING 78 → 28 Hz…" else stringResource(R.string.tone_bass_drop),
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily)
                )
            }

            // Tactile Quick Bass Frequency Pad Grid (2 columns on compact, 5 on wide)
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val columns = if (maxWidth >= 520.dp) 5 else 2
                val rows = QUICK_BASS_PRESETS.chunked(columns)

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    rows.forEach { rowPresets ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowPresets.forEach { preset ->
                                val isMatchedFreq = abs(currentFreqHz - preset.freqHz) < 0.6f
                                val isActivePad = (activePadHz != null && abs(activePadHz - preset.freqHz) < 0.6f && isPlaying) ||
                                    (padMode == BassPresetPadMode.LATCH_TUNE && isMatchedFreq && isPlaying)

                                BassPresetPad(
                                    preset = preset,
                                    isActive = isActivePad,
                                    isBeatPadMode = padMode == BassPresetPadMode.BEAT_PAD,
                                    onPress = { onPresetPadPress(preset.freqHz) },
                                    onRelease = onPresetPadRelease,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            // Fill any trailing empty slots for balanced alignment
                            repeat(columns - rowPresets.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BassPresetPad(
    preset: QuickBassPreset,
    isActive: Boolean,
    isBeatPadMode: Boolean,
    onPress: () -> Unit,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isPressedLocally by remember { mutableStateOf(false) }
    val highlighted = isActive || isPressedLocally

    val accent = when {
        preset.freqHz <= 35f -> SubAmberBright
        preset.freqHz <= 50f -> SubAmber
        else -> OscilloscopeCyan
    }

    val containerColor = when {
        highlighted && preset.freqHz <= 50f -> SubAmberContainer
        highlighted -> OscilloscopeCyanContainer
        else -> RackSurfaceElevated
    }

    val borderColor = if (highlighted) accent else RackHairline

    val padModifier = if (isBeatPadMode) {
        modifier
            .height(64.dp)
            .semantics {
                role = Role.Button
                onClick {
                    onPress()
                    true
                }
            }
            .pointerInput(preset.freqHz, true) {
                detectTapGestures(
                    onPress = {
                        isPressedLocally = true
                        onPress()
                        try {
                            tryAwaitRelease()
                        } finally {
                            isPressedLocally = false
                            onRelease()
                        }
                    }
                )
            }
            .testTag("bass_preset_${preset.freqHz.toInt()}hz")
    } else {
        modifier
            .height(64.dp)
            .testTag("bass_preset_${preset.freqHz.toInt()}hz")
    }

    val padContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.Center) {
                Text(
                    text = preset.label,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (highlighted) accent else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = preset.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (highlighted) accent.copy(alpha = 0.85f) else TextSecondary
                )
            }

            Surface(
                shape = RoundedCornerShape(6.dp),
                color = ObsidianCanvas.copy(alpha = 0.7f)
            ) {
                Text(
                    text = if (isBeatPadMode) "HOLD" else preset.zoneName.take(4).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (highlighted) accent else TextMuted,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
        }
    }

    if (isBeatPadMode) {
        Surface(
            modifier = padModifier,
            shape = RoundedCornerShape(14.dp),
            color = containerColor,
            border = BorderStroke(if (highlighted) 1.5.dp else 1.dp, borderColor),
            content = padContent
        )
    } else {
        Surface(
            onClick = onPress,
            modifier = padModifier,
            shape = RoundedCornerShape(14.dp),
            color = containerColor,
            border = BorderStroke(if (highlighted) 1.5.dp else 1.dp, borderColor),
            content = padContent
        )
    }
}
