package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.dsp.FftAnalyzer
import com.example.model.RebassConfig
import com.example.model.RebassMode
import com.example.model.SpectrumSnapshot
import com.example.ui.theme.ClipCrimson
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.OscilloscopeCyan
import com.example.ui.theme.RackHairline
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SubAmber
import com.example.ui.theme.SubAmberBright
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import java.util.Locale

/**
 * Live 48-band logarithmic Hz Frequency Spectrum Analyzer (20 Hz - 16 kHz)
 * with visual target bass cutoff band, Fixed-Hz lock marker, vocal preservation indicator,
 * peak-hold caps, and real-time peak Hz / Sub-Energy / Limiter GR telemetry.
 */
@Composable
fun SpectrumAnalyzerCard(
    snapshot: SpectrumSnapshot,
    config: RebassConfig,
    isActive: Boolean,
    isLiveMic: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("spectrum_analyzer_card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Telemetry Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val statusColor = when {
                        config.bypassed -> TextMuted
                        isLiveMic -> ClipCrimson
                        isActive -> SignalEmerald
                        else -> SubAmber
                    }
                    Box(
                        modifier = Modifier
                            .height(8.dp)
                            .fillMaxWidth(0.02f)
                            .clip(RoundedCornerShape(4.dp))
                            .background(statusColor)
                    )
                    Text(
                        text = stringResource(R.string.spectrum_title).uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // Target Band Pill
                val badgeText = when {
                    config.bypassed -> "BYPASSED"
                    config.mode == RebassMode.FIXED_HZ -> "LOCK ${config.fixedFrequencyHz.toInt()} Hz"
                    else -> "BAND ${config.lowCutoffHz.toInt()}–${config.highCutoffHz.toInt()} Hz"
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (config.bypassed) {
                        MaterialTheme.colorScheme.surfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    }
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (config.bypassed) {
                            TextSecondary
                        } else {
                            SubAmberBright
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Numeric Readouts Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryChip(
                    label = stringResource(R.string.spectrum_peak_label),
                    value = if (snapshot.peakFreqHz > 18f) {
                        String.format(Locale.US, "%.1f Hz", snapshot.peakFreqHz)
                    } else {
                        "-- Hz"
                    },
                    accent = SubAmberBright,
                    modifier = Modifier.weight(1f)
                )
                TelemetryChip(
                    label = stringResource(R.string.spectrum_sub_energy),
                    value = String.format(Locale.US, "%.1f dB", snapshot.subEnergyDb),
                    accent = if (snapshot.subEnergyDb > -18f) SubAmber else OscilloscopeCyan,
                    modifier = Modifier.weight(1f)
                )
                TelemetryChip(
                    label = "LIM GR",
                    value = String.format(Locale.US, "-%.1f dB", snapshot.limiterGainReductionDb),
                    accent = if (snapshot.limiterGainReductionDb > 2.5f) ClipCrimson else SignalEmerald,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Spectrum Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ObsidianCanvas)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val bottomPad = 6.dp.toPx()
                    val topPad = 8.dp.toPx()
                    val chartH = (h - topPad - bottomPad).coerceAtLeast(1f)

                    // Horizontal dB grid lines
                    val gridDash = PathEffect.dashPathEffect(floatArrayOf(6f, 8f), 0f)
                    for (i in 1..3) {
                        val y = topPad + chartH * (i / 4f)
                        drawLine(
                            color = RackHairline.copy(alpha = 0.45f),
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = gridDash
                        )
                    }

                    // Vertical log-Hz grid lines
                    val gridFreqs = floatArrayOf(32f, 64f, 125f, 250f, 1000f, 4000f)
                    for (freq in gridFreqs) {
                        val x = FftAnalyzer.freqToLogFraction(freq) * w
                        drawLine(
                            color = RackHairline.copy(alpha = 0.4f),
                            start = Offset(x, topPad),
                            end = Offset(x, topPad + chartH),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    // Highlight DownLow Target Bass Band (e.g. 30-35 Hz)
                    val lowX = FftAnalyzer.freqToLogFraction(config.lowCutoffHz) * w
                    val highX = FftAnalyzer.freqToLogFraction(config.highCutoffHz) * w
                    val bandWidth = (highX - lowX).coerceAtLeast(8.dp.toPx())
                    if (!config.bypassed) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    SubAmber.copy(alpha = 0.24f),
                                    SubAmber.copy(alpha = 0.05f)
                                )
                            ),
                            topLeft = Offset(lowX, topPad),
                            size = Size(bandWidth, chartH)
                        )
                        drawLine(
                            color = SubAmberBright.copy(alpha = 0.75f),
                            start = Offset(lowX, topPad),
                            end = Offset(lowX, topPad + chartH),
                            strokeWidth = 1.2.dp.toPx()
                        )
                        drawLine(
                            color = SubAmberBright.copy(alpha = 0.75f),
                            start = Offset(lowX + bandWidth, topPad),
                            end = Offset(lowX + bandWidth, topPad + chartH),
                            strokeWidth = 1.2.dp.toPx()
                        )
                    }

                    // Highlight Vocal Preservation Zone (300 Hz - 3.8 kHz) top rail
                    if (config.vocalPreserveEnabled && !config.bypassed) {
                        val vocStart = FftAnalyzer.freqToLogFraction(300f) * w
                        val vocEnd = FftAnalyzer.freqToLogFraction(3800f) * w
                        drawRect(
                            color = OscilloscopeCyan.copy(alpha = 0.06f),
                            topLeft = Offset(vocStart, topPad),
                            size = Size(vocEnd - vocStart, chartH)
                        )
                        drawLine(
                            color = OscilloscopeCyan.copy(alpha = 0.65f),
                            start = Offset(vocStart, topPad),
                            end = Offset(vocEnd, topPad),
                            strokeWidth = 2.dp.toPx()
                        )
                    }

                    // Draw 48 Real-Time FFT Spectrum Bars + Peak Hold Caps
                    val count = snapshot.magnitudes.size.coerceAtLeast(1)
                    val gap = 2.dp.toPx()
                    val barW = ((w - gap * (count + 1)) / count).coerceAtLeast(2f)
                    val subBoundaryX = FftAnalyzer.freqToLogFraction(110f) * w

                    for (i in 0 until count) {
                        val mag = snapshot.magnitudes[i].coerceIn(0f, 1f)
                        val peak = snapshot.peakHolds.getOrElse(i) { mag }.coerceIn(0f, 1f)
                        val x = gap + i * (barW + gap)
                        val barH = (mag * chartH).coerceAtLeast(2.dp.toPx())
                        val topY = topPad + chartH - barH

                        val isSubZone = x <= subBoundaryX
                        val barBrush = if (config.bypassed) {
                            Brush.verticalGradient(
                                colors = listOf(TextSecondary.copy(alpha = 0.65f), RackHairline),
                                startY = topY,
                                endY = topPad + chartH
                            )
                        } else if (isSubZone) {
                            Brush.verticalGradient(
                                colors = listOf(SubAmberBright, SubAmber, SubAmber.copy(alpha = 0.35f)),
                                startY = topY,
                                endY = topPad + chartH
                            )
                        } else {
                            Brush.verticalGradient(
                                colors = listOf(OscilloscopeCyan, OscilloscopeCyan.copy(alpha = 0.3f)),
                                startY = topY,
                                endY = topPad + chartH
                            )
                        }

                        drawRoundRect(
                            brush = barBrush,
                            topLeft = Offset(x, topY),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                        )

                        // Peak-hold cap
                        if (peak > 0.04f) {
                            val peakY = topPad + chartH - (peak * chartH)
                            drawRect(
                                color = if (isSubZone && !config.bypassed) SubAmberBright else Color.White.copy(alpha = 0.85f),
                                topLeft = Offset(x, peakY - 1.5.dp.toPx()),
                                size = Size(barW, 2.dp.toPx())
                            )
                        }
                    }

                    // Fixed-Hz Lock Laser Marker (e.g. 32 Hz)
                    if (config.mode == RebassMode.FIXED_HZ && !config.bypassed) {
                        val lockX = FftAnalyzer.freqToLogFraction(config.fixedFrequencyHz) * w
                        drawLine(
                            color = SubAmberBright,
                            start = Offset(lockX, topPad),
                            end = Offset(lockX, topPad + chartH),
                            strokeWidth = 2.dp.toPx()
                        )
                        drawCircle(
                            color = SubAmberBright,
                            radius = 4.dp.toPx(),
                            center = Offset(lockX, topPad + 6.dp.toPx())
                        )
                    }
                }

                // Empty/Idle Tip Overlay when paused & no signal
                if (!isActive && !isLiveMic && snapshot.rmsLevel < 0.005f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ObsidianCanvas.copy(alpha = 0.78f))
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "Press Play or Live Listen to inspect live Hz spectrum",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Frequency Axis Labels
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("20", "32", "64", "125", "250", "1k", "4k", "16k").forEach { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (label == "32" && !config.bypassed) SubAmberBright else TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = ObsidianCanvas,
        border = BorderStroke(1.dp, RackHairline.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                color = accent,
                maxLines = 1
            )
        }
    }
}
