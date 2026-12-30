package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AudioSourceType
import com.example.model.RebassConfig
import com.example.model.RebassMode
import com.example.model.ReferenceTrack
import com.example.model.SpectrumSnapshot
import com.example.model.TrackMetadata
import com.example.ui.components.SpectrumAnalyzerCard
import com.example.ui.theme.ClipCrimson
import com.example.ui.theme.ClipCrimsonContainer
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.OscilloscopeCyan
import com.example.ui.theme.OscilloscopeCyanContainer
import com.example.ui.theme.RackHairline
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SubAmber
import com.example.ui.theme.SubAmberBright
import com.example.ui.theme.SubAmberContainer
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun StudioScreen(
    config: RebassConfig,
    trackMetadata: TrackMetadata,
    isLoadingTrack: Boolean,
    isPlaying: Boolean,
    isLiveListening: Boolean,
    playbackProgress: Float,
    positionMs: Long,
    spectrum: SpectrumSnapshot,
    onImportAudioClick: () -> Unit,
    onLiveListenToggle: () -> Unit,
    onSelectReferenceTrack: (ReferenceTrack) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeek: (Float) -> Unit,
    onAutoRebassClick: () -> Unit,
    onUpdateConfig: ((RebassConfig) -> RebassConfig) -> Unit,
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
            // 1. Studio Source Hero Deck
            item(key = "source_deck") {
                SourceDeckHeroCard(
                    trackMetadata = trackMetadata,
                    isLoadingTrack = isLoadingTrack,
                    isLiveListening = isLiveListening,
                    onImportAudioClick = onImportAudioClick,
                    onLiveListenToggle = onLiveListenToggle,
                    onSelectReferenceTrack = onSelectReferenceTrack
                )
            }

            // 2. Real-Time Hz Frequency Spectrum Visualizer
            item(key = "spectrum") {
                SpectrumAnalyzerCard(
                    snapshot = spectrum,
                    config = config,
                    isActive = isPlaying,
                    isLiveMic = isLiveListening
                )
            }

            // 3. Transport + A/B Bypass + Auto Rebass Strip
            item(key = "transport") {
                TransportControlRack(
                    config = config,
                    trackMetadata = trackMetadata,
                    isPlaying = isPlaying,
                    isLiveListening = isLiveListening,
                    playbackProgress = playbackProgress,
                    positionMs = positionMs,
                    onTogglePlayPause = onTogglePlayPause,
                    onSeek = onSeek,
                    onToggleBypass = {
                        onUpdateConfig { it.copy(bypassed = !it.bypassed) }
                    },
                    onAutoRebassClick = onAutoRebassClick
                )
            }

            // 4. Sub-Bass Synthesis Mode & Fixed Hz Lock Rack
            item(key = "synthesis_mode") {
                SynthesisModeRack(
                    config = config,
                    onUpdateConfig = onUpdateConfig
                )
            }

            // 5. DownLow Low/High Cutoff & Bass Boost dB Rack
            item(key = "cutoff_boost") {
                CutoffAndBoostRack(
                    config = config,
                    onUpdateConfig = onUpdateConfig
                )
            }

            // 6. REBOOM Speed Control & Vocal Preservation Rack
            item(key = "speed_vocal") {
                SpeedAndVocalRack(
                    config = config,
                    onUpdateConfig = onUpdateConfig
                )
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SourceDeckHeroCard(
    trackMetadata: TrackMetadata,
    isLoadingTrack: Boolean,
    isLiveListening: Boolean,
    onImportAudioClick: () -> Unit,
    onLiveListenToggle: () -> Unit,
    onSelectReferenceTrack: (ReferenceTrack) -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_studio_subwoofer_1798472552021)
    } else null

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(142.dp)
            ) {
                AsyncImage(
                    model = R.drawable.img_studio_subwoofer_1798472552021,
                    contentDescription = "SubForge studio subwoofer monitor",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    ObsidianCanvas.copy(alpha = 0.94f),
                                    ObsidianCanvas.copy(alpha = 0.78f),
                                    ObsidianCanvas.copy(alpha = 0.32f)
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isLiveListening) "LIVE MICROPHONE INPUT" else "ACTIVE AUDIO DECK",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isLiveListening) ClipCrimson else SubAmberBright
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (isLiveListening) "Real-Time Auto Rebass Monitor" else trackMetadata.title,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isLiveListening) {
                                    "Listening live • Use headphones to prevent feedback"
                                } else {
                                    "${trackMetadata.subtitle} • ${trackMetadata.sampleRate / 1000f} kHz"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onImportAudioClick,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("import_audio_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SubAmber,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AudioFile,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.source_import_audio),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        OutlinedButton(
                            onClick = onLiveListenToggle,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("live_listen_button"),
                            border = BorderStroke(
                                1.dp,
                                if (isLiveListening) ClipCrimson else OscilloscopeCyan.copy(alpha = 0.7f)
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (isLiveListening) ClipCrimsonContainer else ObsidianCanvas.copy(alpha = 0.65f),
                                contentColor = if (isLiveListening) ClipCrimson else OscilloscopeCyan
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp)
                        ) {
                            Icon(
                                imageVector = if (isLiveListening) Icons.Filled.Stop else Icons.Filled.Mic,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    if (isLiveListening) R.string.source_live_stop else R.string.source_live_listen
                                ),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            if (isLoadingTrack) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = SubAmber,
                    trackColor = ObsidianCanvas
                )
            }

            // Built-in Studio Reference Tracks Row
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    text = stringResource(R.string.source_reference_tracks).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ReferenceTrack.entries) { refTrack ->
                        val selected = trackMetadata.sourceType == AudioSourceType.REFERENCE_TRACK &&
                            trackMetadata.referenceTrack == refTrack && !isLiveListening
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectReferenceTrack(refTrack) },
                            modifier = Modifier.testTag("ref_track_${refTrack.id}"),
                            label = {
                                Text(
                                    text = refTrack.title,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SubAmberContainer,
                                selectedLabelColor = SubAmberBright,
                                containerColor = ObsidianCanvas,
                                labelColor = TextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = RackHairline,
                                selectedBorderColor = SubAmber
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TransportControlRack(
    config: RebassConfig,
    trackMetadata: TrackMetadata,
    isPlaying: Boolean,
    isLiveListening: Boolean,
    playbackProgress: Float,
    positionMs: Long,
    onTogglePlayPause: () -> Unit,
    onSeek: (Float) -> Unit,
    onToggleBypass: () -> Unit,
    onAutoRebassClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Play / Pause Master Button (56dp)
                Button(
                    onClick = onTogglePlayPause,
                    modifier = Modifier
                        .size(54.dp)
                        .testTag("play_pause_button"),
                    shape = CircleShape,
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isPlaying) SubAmberBright else SubAmber,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = stringResource(if (isPlaying) R.string.action_pause else R.string.action_play),
                        modifier = Modifier.size(28.dp)
                    )
                }

                // Scrubber + Timestamp
                Column(modifier = Modifier.weight(1f)) {
                    Slider(
                        value = if (isLiveListening) 1f else playbackProgress,
                        onValueChange = { if (!isLiveListening) onSeek(it) },
                        enabled = !isLiveListening,
                        modifier = Modifier.testTag("track_seek_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = SubAmberBright,
                            activeTrackColor = SubAmber,
                            inactiveTrackColor = RackHairline
                        )
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isLiveListening) "LIVE" else formatDuration(positionMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isLiveListening) ClipCrimson else TextSecondary
                        )
                        Text(
                            text = if (isLiveListening) "REAL-TIME" else formatDuration(trackMetadata.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Secondary Master Actions: A/B Bypass & Auto Rebass One-Tap
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onToggleBypass,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("bypass_toggle_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (config.bypassed) TextMuted else SignalEmerald
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (config.bypassed) ObsidianCanvas else MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = if (config.bypassed) TextSecondary else SignalEmerald
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.PowerSettingsNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (config.bypassed) "BYPASSED (RAW)" else "DSP ACTIVE (A/B)",
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                Button(
                    onClick = onAutoRebassClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("auto_rebass_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OscilloscopeCyanContainer,
                        contentColor = OscilloscopeCyan
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_auto_tune),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun SynthesisModeRack(
    config: RebassConfig,
    onUpdateConfig: ((RebassConfig) -> RebassConfig) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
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
                    text = stringResource(R.string.rebass_mode_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RebassMode.entries.forEach { mode ->
                    val selected = config.mode == mode
                    FilterChip(
                        selected = selected,
                        onClick = { onUpdateConfig { it.copy(mode = mode, bypassed = false) } },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("mode_chip_${mode.name.lowercase()}"),
                        label = {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.shortLabel,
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

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = config.mode.description,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            AnimatedVisibility(visible = config.mode == RebassMode.FIXED_HZ) {
                Column(modifier = Modifier.padding(top = 14.dp)) {
                    ParameterSlider(
                        label = stringResource(R.string.fixed_freq_label),
                        valueDisplay = "${config.fixedFrequencyHz.roundToInt()} Hz",
                        value = config.fixedFrequencyHz,
                        valueRange = 20f..65f,
                        accent = SubAmberBright,
                        testTagName = "fixed_hz_slider",
                        onValueChange = { hz ->
                            onUpdateConfig { it.copy(fixedFrequencyHz = hz.roundToInt().toFloat()) }
                        }
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf(26f, 30f, 32f, 35f, 40f, 45f)) { targetHz ->
                            val isSelected = config.fixedFrequencyHz.roundToInt() == targetHz.toInt()
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    onUpdateConfig { it.copy(fixedFrequencyHz = targetHz) }
                                },
                                modifier = Modifier.testTag("fixed_preset_${targetHz.toInt()}hz"),
                                label = {
                                    Text(
                                        text = "${targetHz.toInt()} Hz",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SubAmberContainer,
                                    selectedLabelColor = SubAmberBright,
                                    containerColor = ObsidianCanvas,
                                    labelColor = TextSecondary
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CutoffAndBoostRack(
    config: RebassConfig,
    onUpdateConfig: ((RebassConfig) -> RebassConfig) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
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
                    Text(
                        text = stringResource(R.string.cutoff_range_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "${config.lowCutoffHz.roundToInt()}–${config.highCutoffHz.roundToInt()} Hz",
                    style = MaterialTheme.typography.labelMedium,
                    color = SubAmberBright
                )
            }

            ParameterSlider(
                label = stringResource(R.string.low_cutoff_label),
                valueDisplay = "${config.lowCutoffHz.roundToInt()} Hz",
                value = config.lowCutoffHz,
                valueRange = 20f..85f,
                accent = SubAmber,
                testTagName = "low_cutoff_slider",
                onValueChange = { low ->
                    val rounded = low.roundToInt().toFloat()
                    onUpdateConfig { current ->
                        current.copy(
                            lowCutoffHz = rounded,
                            highCutoffHz = current.highCutoffHz.coerceAtLeast(rounded + 5f)
                        )
                    }
                }
            )

            ParameterSlider(
                label = stringResource(R.string.high_cutoff_label),
                valueDisplay = "${config.highCutoffHz.roundToInt()} Hz",
                value = config.highCutoffHz,
                valueRange = 25f..120f,
                accent = SubAmberBright,
                testTagName = "high_cutoff_slider",
                onValueChange = { high ->
                    val rounded = high.roundToInt().toFloat()
                    onUpdateConfig { current ->
                        current.copy(
                            highCutoffHz = rounded,
                            lowCutoffHz = current.lowCutoffHz.coerceAtMost((rounded - 5f).coerceAtLeast(20f))
                        )
                    }
                }
            )

            ParameterSlider(
                label = stringResource(R.string.bass_boost_label),
                valueDisplay = String.format(Locale.US, "%+.1f dB", config.bassBoostDb),
                value = config.bassBoostDb,
                valueRange = -12f..18f,
                accent = if (config.bassBoostDb >= 12f) ClipCrimson else SubAmberBright,
                testTagName = "bass_boost_slider",
                onValueChange = { db ->
                    val snapped = (db * 2f).roundToInt() / 2f
                    onUpdateConfig { it.copy(bassBoostDb = snapped) }
                }
            )

            ParameterSlider(
                label = stringResource(R.string.sub_mix_label),
                valueDisplay = "${(config.subHarmonicMix * 100).roundToInt()}%",
                value = config.subHarmonicMix,
                valueRange = 0f..1f,
                accent = OscilloscopeCyan,
                testTagName = "sub_mix_slider",
                onValueChange = { mix ->
                    onUpdateConfig { it.copy(subHarmonicMix = mix) }
                }
            )
        }
    }
}

@Composable
private fun SpeedAndVocalRack(
    config: RebassConfig,
    onUpdateConfig: ((RebassConfig) -> RebassConfig) -> Unit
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
            // Speed Controls (REBOOM style)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Speed,
                    contentDescription = null,
                    tint = OscilloscopeCyan,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.speed_control_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            ParameterSlider(
                label = "Speed Ratio",
                valueDisplay = String.format(Locale.US, "%.2fx", config.playbackSpeed),
                value = config.playbackSpeed,
                valueRange = 0.50f..1.50f,
                accent = OscilloscopeCyan,
                testTagName = "speed_slider",
                onValueChange = { spd ->
                    val snapped = (spd * 100f).roundToInt() / 100f
                    onUpdateConfig { it.copy(playbackSpeed = snapped) }
                }
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(
                    listOf(
                        0.75f to "0.75x Chopped",
                        0.85f to "0.85x Slowed",
                        1.00f to "1.00x Normal",
                        1.15f to "1.15x Sped"
                    )
                ) { (speedVal, label) ->
                    val selected = kotlin.math.abs(config.playbackSpeed - speedVal) < 0.015f
                    FilterChip(
                        selected = selected,
                        onClick = { onUpdateConfig { it.copy(playbackSpeed = speedVal) } },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = OscilloscopeCyanContainer,
                            selectedLabelColor = OscilloscopeCyan,
                            containerColor = ObsidianCanvas,
                            labelColor = TextSecondary
                        )
                    )
                }
            }

            // Vocal Preservation Crossover Switch & Strength
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ObsidianCanvas,
                border = BorderStroke(
                    1.dp,
                    if (config.vocalPreserveEnabled) OscilloscopeCyan.copy(alpha = 0.5f) else RackHairline
                )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RecordVoiceOver,
                                contentDescription = null,
                                tint = if (config.vocalPreserveEnabled) OscilloscopeCyan else TextMuted,
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.vocal_preserve_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.vocal_preserve_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                        Switch(
                            checked = config.vocalPreserveEnabled,
                            onCheckedChange = { enabled ->
                                onUpdateConfig { it.copy(vocalPreserveEnabled = enabled) }
                            },
                            modifier = Modifier.testTag("vocal_preserve_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
                                checkedTrackColor = OscilloscopeCyan
                            )
                        )
                    }

                    AnimatedVisibility(visible = config.vocalPreserveEnabled) {
                        Column(modifier = Modifier.padding(top = 8.dp)) {
                            ParameterSlider(
                                label = "Vocal Clarity Isolation",
                                valueDisplay = "${(config.vocalPreserveStrength * 100).roundToInt()}%",
                                value = config.vocalPreserveStrength,
                                valueRange = 0f..1f,
                                accent = OscilloscopeCyan,
                                testTagName = "vocal_strength_slider",
                                onValueChange = { strength ->
                                    onUpdateConfig { it.copy(vocalPreserveStrength = strength) }
                                }
                            )
                        }
                    }
                }
            }

            // Soft-Clip Brickwall Limiter Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ObsidianCanvas)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = if (config.limiterEnabled) SignalEmerald else TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.limiter_label),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Prevents digital clipping at high dB boosts",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
                Switch(
                    checked = config.limiterEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateConfig { it.copy(limiterEnabled = enabled) }
                    },
                    modifier = Modifier.testTag("limiter_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
                        checkedTrackColor = SignalEmerald
                    )
                )
            }
        }
    }
}

@Composable
internal fun ParameterSlider(
    label: String,
    valueDisplay: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accent: Color,
    testTagName: String,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = TextSecondary
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = ObsidianCanvas,
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
            ) {
                Text(
                    text = valueDisplay,
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                    color = accent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.testTag(testTagName),
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = RackHairline
            )
        )
    }
}

private fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSeconds / 60L
    val secs = totalSeconds % 60L
    return String.format(Locale.US, "%d:%02d", mins, secs)
}
