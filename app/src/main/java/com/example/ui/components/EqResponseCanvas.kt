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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.audio.dsp.FftAnalyzer
import com.example.model.DEFAULT_EQ_BANDS
import com.example.model.RebassConfig
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.OscilloscopeCyan
import com.example.ui.theme.RackHairline
import com.example.ui.theme.SubAmber
import com.example.ui.theme.SubAmberBright
import com.example.ui.theme.TextMuted
import kotlin.math.pow

/**
 * Interactive Frequency Response Curve rendering the exact combined biquad magnitude
 * transfer function (7-band Hz EQ + DownLow cutoff boost + vocal clarity) from 20 Hz to 16 kHz.
 */
@Composable
fun EqResponseCard(
    config: RebassConfig,
    evaluateCurve: (FloatArray) -> FloatArray,
    modifier: Modifier = Modifier
) {
    val sampleFreqs = remember {
        val count = 96
        val minHz = 20.0
        val maxHz = 16000.0
        val ratio = maxHz / minHz
        FloatArray(count) { i ->
            (minHz * ratio.pow(i.toDouble() / (count - 1))).toFloat()
        }
    }
    val responseDb = remember(config) { evaluateCurve(sampleFreqs) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "COMBINED HZ RESPONSE CURVE",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "±18 dB",
                    style = MaterialTheme.typography.labelSmall,
                    color = OscilloscopeCyan
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ObsidianCanvas)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val midY = h * 0.5f
                    val dbRange = 20f

                    // Reference horizontal lines (+12, 0, -12 dB)
                    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 8f), 0f)
                    listOf(-12f, 0f, 12f).forEach { db ->
                        val y = midY - (db / dbRange) * (h * 0.44f)
                        drawLine(
                            color = if (db == 0f) RackHairline else RackHairline.copy(alpha = 0.45f),
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = if (db == 0f) 1.2.dp.toPx() else 1.dp.toPx(),
                            pathEffect = if (db == 0f) null else dash
                        )
                    }

                    // Build smooth transfer path & fill
                    val linePath = Path()
                    val fillPath = Path()

                    for (i in responseDb.indices) {
                        val x = (i.toFloat() / (responseDb.size - 1)) * w
                        val db = responseDb[i].coerceIn(-dbRange, dbRange)
                        val y = (midY - (db / dbRange) * (h * 0.44f)).coerceIn(4f, h - 4f)
                        if (i == 0) {
                            linePath.moveTo(x, y)
                            fillPath.moveTo(x, midY)
                            fillPath.lineTo(x, y)
                        } else {
                            linePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo(w, midY)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                SubAmber.copy(alpha = 0.30f),
                                SubAmber.copy(alpha = 0.14f),
                                OscilloscopeCyan.copy(alpha = 0.16f)
                            )
                        )
                    )

                    drawPath(
                        path = linePath,
                        brush = Brush.horizontalGradient(
                            colors = listOf(SubAmberBright, SubAmber, OscilloscopeCyan, OscilloscopeCyan)
                        ),
                        style = Stroke(
                            width = 2.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    // Draw individual 7-band control anchor dots
                    DEFAULT_EQ_BANDS.forEachIndexed { idx, band ->
                        val x = FftAnalyzer.freqToLogFraction(band.freqHz) * w
                        val gain = config.eqGainsDb.getOrElse(idx) { 0f }
                        val y = (midY - (gain / dbRange) * (h * 0.44f)).coerceIn(8f, h - 8f)
                        drawCircle(
                            color = ObsidianCanvas,
                            radius = 5.dp.toPx(),
                            center = Offset(x, y)
                        )
                        drawCircle(
                            color = if (idx <= 1) SubAmberBright else OscilloscopeCyan,
                            radius = 3.5.dp.toPx(),
                            center = Offset(x, y)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                DEFAULT_EQ_BANDS.forEach { band ->
                    Text(
                        text = "${band.label} Hz",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}
