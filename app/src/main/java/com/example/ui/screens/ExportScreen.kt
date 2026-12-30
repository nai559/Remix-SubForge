package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AudioSourceType
import com.example.model.ExportFormat
import com.example.model.ExportUiState
import com.example.model.RebassConfig
import com.example.model.RebassMode
import com.example.model.TrackMetadata
import com.example.ui.theme.ClipCrimson
import com.example.ui.theme.ClipCrimsonContainer
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.OscilloscopeCyan
import com.example.ui.theme.OscilloscopeCyanContainer
import com.example.ui.theme.RackHairline
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SignalEmeraldContainer
import com.example.ui.theme.SubAmber
import com.example.ui.theme.SubAmberBright
import com.example.ui.theme.SubAmberContainer
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ExportScreen(
    config: RebassConfig,
    trackMetadata: TrackMetadata,
    selectedFormat: ExportFormat,
    sampleRate: Int,
    exportState: ExportUiState,
    suggestedFileName: String,
    onSelectFormat: (ExportFormat) -> Unit,
    onSelectSampleRate: (Int) -> Unit,
    onLaunchExportPicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isRendering = exportState is ExportUiState.Rendering
    val canExport = !isRendering && trackMetadata.sourceType != AudioSourceType.LIVE_MIC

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
            item(key = "export_header") {
                Column {
                    Text(
                        text = stringResource(R.string.export_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Bakes your Rebass DSP, Speed, Vocal Preservation & 7-Band EQ directly into an audio file",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            // Active Mastering Chain Summary Card
            item(key = "chain_summary") {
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Layers,
                                contentDescription = null,
                                tint = SubAmberBright,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.export_chain_summary),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        ChainSummaryRow("Source Track", trackMetadata.title)
                        ChainSummaryRow(
                            "Synthesis Mode",
                            if (config.mode == RebassMode.FIXED_HZ) {
                                "Fixed Hz Lock @ ${config.fixedFrequencyHz.roundToInt()} Hz"
                            } else {
                                "${config.mode.label} (${config.lowCutoffHz.roundToInt()}–${config.highCutoffHz.roundToInt()} Hz)"
                            }
                        )
                        ChainSummaryRow(
                            "Bass Boost / Sub Mix",
                            String.format(
                                Locale.US,
                                "%+.1f dB  •  %d%% Sub",
                                config.bassBoostDb,
                                (config.subHarmonicMix * 100).roundToInt()
                            )
                        )
                        ChainSummaryRow(
                            "Speed & Vocal Safe",
                            String.format(
                                Locale.US,
                                "%.2fx  •  Vocal %s",
                                config.playbackSpeed,
                                if (config.vocalPreserveEnabled) "Protected" else "Off"
                            )
                        )
                        ChainSummaryRow("Output File", suggestedFileName)
                    }
                }
            }

            // Output Format Grid (WAV, FLAC, M4A, M4R)
            item(key = "format_picker") {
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.HighQuality,
                                contentDescription = null,
                                tint = OscilloscopeCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.export_format_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        val formats = ExportFormat.entries
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (rowStart in formats.indices step 2) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    for (col in 0..1) {
                                        val fmt = formats.getOrNull(rowStart + col)
                                        if (fmt != null) {
                                            val isSelected = fmt == selectedFormat
                                            Surface(
                                                onClick = { onSelectFormat(fmt) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("export_format_${fmt.extension}"),
                                                shape = RoundedCornerShape(14.dp),
                                                color = if (isSelected) SubAmberContainer else ObsidianCanvas,
                                                border = BorderStroke(
                                                    width = if (isSelected) 1.5.dp else 1.dp,
                                                    color = if (isSelected) SubAmberBright else RackHairline
                                                )
                                            ) {
                                                Column(modifier = Modifier.padding(14.dp)) {
                                                    Text(
                                                        text = fmt.displayName,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        color = if (isSelected) SubAmberBright else MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Text(
                                                        text = fmt.specLabel,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = TextSecondary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.export_sample_rate_title).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf(44100 to "44.1 kHz Studio", 48000 to "48.0 kHz Mastering").forEach { (sr, label) ->
                                val selected = sampleRate == sr
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectSampleRate(sr) },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("export_sr_$sr"),
                                    label = { Text(label, style = MaterialTheme.typography.labelLarge) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = OscilloscopeCyanContainer,
                                        selectedLabelColor = OscilloscopeCyan,
                                        containerColor = ObsidianCanvas,
                                        labelColor = TextSecondary
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Export Status / Progress Feedback
            item(key = "export_status") {
                when (exportState) {
                    is ExportUiState.Idle -> {
                        if (trackMetadata.sourceType == AudioSourceType.LIVE_MIC) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                color = SubAmberContainer.copy(alpha = 0.5f),
                                border = BorderStroke(1.dp, SubAmber)
                            ) {
                                Text(
                                    text = stringResource(R.string.export_live_warning),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SubAmberBright,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }
                    is ExportUiState.Rendering -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, OscilloscopeCyan)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = exportState.statusMessage,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = OscilloscopeCyan
                                    )
                                    Text(
                                        text = "${(exportState.progress * 100).roundToInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SubAmberBright
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { exportState.progress.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp),
                                    color = SubAmberBright,
                                    trackColor = ObsidianCanvas
                                )
                            }
                        }
                    }
                    is ExportUiState.Success -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            color = SignalEmeraldContainer,
                            border = BorderStroke(1.dp, SignalEmerald)
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = SignalEmerald,
                                    modifier = Modifier.size(26.dp)
                                )
                                Column {
                                    Text(
                                        text = "${stringResource(R.string.export_success)} (${exportState.format.displayName})",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = SignalEmerald
                                    )
                                    Text(
                                        text = "${exportState.fileName} • ${exportState.sizeKb} KB",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                    is ExportUiState.Error -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            color = ClipCrimsonContainer,
                            border = BorderStroke(1.dp, ClipCrimson)
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = ClipCrimson,
                                    modifier = Modifier.size(24.dp)
                                )
                                Text(
                                    text = exportState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Primary Export CTA
            item(key = "export_cta") {
                Button(
                    onClick = onLaunchExportPicker,
                    enabled = canExport,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("export_audio_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SubAmber,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.FileDownload,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isRendering) {
                            stringResource(R.string.export_rendering)
                        } else {
                            "${stringResource(R.string.export_button)} (.${selectedFormat.extension.uppercase()})"
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }

            item(key = "export_bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ChainSummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
