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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.DEFAULT_EQ_BANDS
import com.example.model.RebassConfig
import com.example.ui.components.EqResponseCard
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.OscilloscopeCyan
import com.example.ui.theme.OscilloscopeCyanContainer
import com.example.ui.theme.RackHairline
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SubAmber
import com.example.ui.theme.SubAmberBright
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.roundToInt

private data class QuickEqCurve(
    val id: String,
    val label: String,
    val gains: List<Float>
)

private val QUICK_EQ_CURVES = listOf(
    QuickEqCurve("flat", "Flat", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f)),
    QuickEqCurve("sub_heavy", "Sub Heavy", listOf(8.5f, 5.0f, 1.0f, -1.5f, 0.5f, 1.5f, 1.0f)),
    QuickEqCurve("downlow_32", "DownLow 32Hz", listOf(10.0f, 3.0f, -2.0f, -1.0f, 1.5f, 2.0f, 0.5f)),
    QuickEqCurve("vocal_clear", "Vocal Clear", listOf(3.0f, 1.0f, -2.0f, 0.5f, 4.0f, 4.5f, 2.5f)),
    QuickEqCurve("car_spl", "Car SPL", listOf(7.5f, 8.0f, 2.5f, -2.0f, 1.0f, 3.0f, 3.5f))
)

@Composable
fun EqualizerScreen(
    config: RebassConfig,
    evaluateCurve: (FloatArray) -> FloatArray,
    onUpdateBand: (Int, Float) -> Unit,
    onApplyQuickCurve: (List<Float>) -> Unit,
    onUpdatePreamp: (Float) -> Unit,
    onFlattenEq: () -> Unit,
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
            // Header
            item(key = "eq_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.eq_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Precision Hz frequency shaping paired with Rebass DSP",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    OutlinedButton(
                        onClick = onFlattenEq,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("flatten_eq_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, RackHairline)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.eq_reset))
                    }
                }
            }

            // Mathematical Transfer Curve
            item(key = "eq_curve") {
                EqResponseCard(
                    config = config,
                    evaluateCurve = evaluateCurve
                )
            }

            // Quick Curves Strip
            item(key = "quick_curves") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(QUICK_EQ_CURVES, key = { it.id }) { curve ->
                        val isMatch = config.eqGainsDb.zip(curve.gains)
                            .all { (a, b) -> kotlin.math.abs(a - b) < 0.25f }
                        FilterChip(
                            selected = isMatch,
                            onClick = { onApplyQuickCurve(curve.gains) },
                            modifier = Modifier.testTag("eq_curve_${curve.id}"),
                            label = { Text(curve.label, style = MaterialTheme.typography.labelLarge) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OscilloscopeCyanContainer,
                                selectedLabelColor = OscilloscopeCyan,
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }
            }

            // 7-Band Parametric/Graphic Fader Rack
            item(key = "eq_faders") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Equalizer,
                                contentDescription = null,
                                tint = OscilloscopeCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Frequency Bands (32 Hz – 12 kHz)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        DEFAULT_EQ_BANDS.forEachIndexed { idx, band ->
                            val gain = config.eqGainsDb.getOrElse(idx) { 0f }
                            val roleHint = when (idx) {
                                0 -> "Sub-Bass"
                                1 -> "Punch / 808"
                                2 -> "Upper Bass"
                                3 -> "Low-Mid Body"
                                4 -> "Vocal Core"
                                5 -> "Vocal Presence"
                                else -> "Air & Sparkle"
                            }
                            val accent = when {
                                idx <= 1 -> SubAmberBright
                                idx in 4..5 -> OscilloscopeCyan
                                else -> SignalEmerald
                            }
                            ParameterSlider(
                                label = "${band.label} Hz  •  $roleHint",
                                valueDisplay = String.format(Locale.US, "%+.1f dB", gain),
                                value = gain,
                                valueRange = -12f..12f,
                                accent = accent,
                                testTagName = "eq_band_${band.label}",
                                onValueChange = { newVal ->
                                    val snapped = (newVal * 2f).roundToInt() / 2f
                                    onUpdateBand(idx, snapped)
                                }
                            )
                        }
                    }
                }
            }

            // Master Output Preamp
            item(key = "preamp") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        ParameterSlider(
                            label = stringResource(R.string.eq_preamp),
                            valueDisplay = String.format(Locale.US, "%+.1f dB", config.preampDb),
                            value = config.preampDb,
                            valueRange = -12f..12f,
                            accent = SubAmber,
                            testTagName = "preamp_slider",
                            onValueChange = { v ->
                                val snapped = (v * 2f).roundToInt() / 2f
                                onUpdatePreamp(snapped)
                            }
                        )
                    }
                }
            }

            item(key = "eq_bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
