package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.describeBassZone
import com.example.ui.theme.ClipCrimson
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.OscilloscopeCyan
import com.example.ui.theme.RackHairline
import com.example.ui.theme.RackSurfaceElevated
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SubAmber
import com.example.ui.theme.SubAmberBright
import com.example.ui.theme.SubAmberContainer
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Interactive Animated Virtual Subwoofer & Live Sine Wave Oscilloscope.
 *
 * Visually renders physical subwoofer cone excursion, flexible high-roll surround,
 * woven cone shading, glowing voice-coil ring, hex mounting bolts, and expanding
 * acoustic pressure waves synchronized with the live 20–80 Hz sine tone.
 */
@Composable
fun VirtualSubwooferCard(
    frequencyHz: Float,
    volume: Float,
    isPlaying: Boolean,
    isAutoSweeping: Boolean,
    isBassDropRunning: Boolean,
    outputLevel: Float,
    onSubwooferTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    var visualPhase by remember { mutableFloatStateOf(0f) }
    var waveScrollPhase by remember { mutableFloatStateOf(0f) }
    var smoothDrive by remember { mutableFloatStateOf(0f) }

    // High-refresh 60–120fps physics animation loop synced to live frequency & output energy
    LaunchedEffect(isPlaying) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = frameNanos

                val targetDrive = if (isPlaying) {
                    maxOf(outputLevel, volume * 0.85f).coerceIn(0.08f, 1f)
                } else {
                    0f
                }
                val lerpRate = if (targetDrive > smoothDrive) 18f else 9f
                smoothDrive += (targetDrive - smoothDrive) * (dt * lerpRate).coerceAtMost(1f)

                if (smoothDrive > 0.002f) {
                    // Anti-aliased visual excursion frequency:
                    // 20 Hz = heavy slow deep cone pumping (~3.8 visual cycles/sec)
                    // 80 Hz = rapid tight punchy cone buzz (~14.5 visual cycles/sec)
                    val normFreq = ((frequencyHz - 20f) / 60f).coerceIn(0f, 1f)
                    val visualHz = 3.8f + normFreq * 10.7f
                    visualPhase = (visualPhase + (2f * PI.toFloat()) * visualHz * dt) % (2f * PI.toFloat())
                    waveScrollPhase = (waveScrollPhase + (3.2f + normFreq * 7.5f) * dt) % (2f * PI.toFloat())
                }
            }
        }
    }

    val normFreq = ((frequencyHz - 20f) / 60f).coerceIn(0f, 1f)
    // Lower frequencies move more physical air (larger Xmax excursion)
    val xmaxFactor = 1.15f - normFreq * 0.42f
    val excursion = sin(visualPhase) * smoothDrive * xmaxFactor
    val absExcursion = abs(excursion)

    val (zoneTitle, zoneSubtitle) = describeBassZone(frequencyHz)
    val accentColor = when {
        isBassDropRunning -> ClipCrimson
        frequencyHz < 36f -> SubAmberBright
        frequencyHz < 56f -> SubAmber
        else -> OscilloscopeCyan
    }

    val subwooferCd = stringResource(R.string.tone_subwoofer_cd)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isPlaying) accentColor.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Telemetry Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isBassDropRunning -> ClipCrimson
                                    isPlaying -> SignalEmerald
                                    else -> TextMuted
                                }
                            )
                    )
                    Column {
                        Text(
                            text = zoneTitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isPlaying) accentColor else TextSecondary
                        )
                        Text(
                            text = zoneSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isPlaying) SubAmberContainer else ObsidianCanvas,
                    border = BorderStroke(1.dp, if (isPlaying) accentColor.copy(alpha = 0.5f) else RackHairline)
                ) {
                    Text(
                        text = when {
                            isBassDropRunning -> "DROP"
                            isAutoSweeping -> "SWEEP"
                            isPlaying -> "LIVE"
                            else -> "IDLE"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isPlaying) accentColor else TextMuted,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Animated Virtual Subwoofer Chassis (Tap to Play / Stop)
            Box(
                modifier = Modifier
                    .widthIn(max = 264.dp)
                    .fillMaxWidth(0.74f)
                    .aspectRatio(1f)
                    .clip(CircleShape)
                    .semantics { contentDescription = subwooferCd }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = true, color = accentColor),
                        role = Role.Button,
                        onClick = onSubwooferTap
                    )
                    .testTag("virtual_subwoofer_canvas"),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    val center = Offset(cx, cy)
                    val maxRadius = size.minDimension * 0.49f

                    // 1. Acoustic Air-Pressure Shockwaves radiating outward when active
                    if (smoothDrive > 0.02f) {
                        for (ringIdx in 0..2) {
                            val ringPhase = ((visualPhase / (2f * PI.toFloat())) + ringIdx * 0.33f) % 1f
                            val waveRadius = maxRadius * (0.74f + ringPhase * 0.26f)
                            val waveAlpha = (1f - ringPhase) * smoothDrive * 0.48f
                            drawCircle(
                                color = accentColor.copy(alpha = waveAlpha),
                                radius = waveRadius,
                                center = center,
                                style = Stroke(width = (3.5f - ringPhase * 2.2f).dp.toPx())
                            )
                        }
                    }

                    // 2. Outer Enclosure Shadow & Brushed Cast-Aluminum Mounting Gasket
                    val gasketRadius = maxRadius * 0.90f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF28313F),
                                Color(0xFF171D26),
                                Color(0xFF0C0F14)
                            ),
                            center = center,
                            radius = gasketRadius
                        ),
                        radius = gasketRadius,
                        center = center
                    )
                    drawCircle(
                        color = if (isPlaying) accentColor.copy(alpha = 0.25f + absExcursion * 0.35f) else RackHairline,
                        radius = gasketRadius,
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )

                    // 8 Recessed Hex Mounting Bolts around chassis perimeter
                    val boltRingRadius = gasketRadius * 0.915f
                    val boltRadius = gasketRadius * 0.045f
                    for (b in 0 until 8) {
                        val angle = (b * PI / 4.0) + (PI / 8.0)
                        val bx = cx + (boltRingRadius * cos(angle)).toFloat()
                        val by = cy + (boltRingRadius * sin(angle)).toFloat()
                        val boltCenter = Offset(bx, by)
                        drawCircle(
                            color = Color(0xFF090B0E),
                            radius = boltRadius * 1.25f,
                            center = boltCenter
                        )
                        drawCircle(
                            brush = Brush.linearGradient(
                                colors = listOf(Color(0xFF56657D), Color(0xFF222A36)),
                                start = Offset(bx - boltRadius, by - boltRadius),
                                end = Offset(bx + boltRadius, by + boltRadius)
                            ),
                            radius = boltRadius,
                            center = boltCenter
                        )
                        drawCircle(
                            color = Color(0xFF11151B),
                            radius = boltRadius * 0.45f,
                            center = boltCenter
                        )
                    }

                    // 3. High-Roll Flexing Rubber Surround (moves dynamically with cone excursion)
                    val surroundOuterRadius = gasketRadius * 0.82f
                    val surroundStrokeWidth = gasketRadius * (0.145f + excursion * 0.025f)
                    val surroundMidRadius = surroundOuterRadius - surroundStrokeWidth * 0.5f

                    drawCircle(
                        color = Color(0xFF080A0D),
                        radius = surroundOuterRadius,
                        center = center
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.62f to Color(0xFF0F131A),
                                0.78f to Color(0xFF2D3645).copy(alpha = (0.75f + excursion * 0.25f).coerceIn(0.45f, 1f)),
                                0.90f to Color(0xFF151B24),
                                1.0f to Color(0xFF07090C)
                            ),
                            center = center,
                            radius = surroundOuterRadius
                        ),
                        radius = surroundMidRadius,
                        center = center,
                        style = Stroke(width = surroundStrokeWidth)
                    )

                    // Surround stitched seam accent ring
                    drawCircle(
                        color = accentColor.copy(alpha = 0.28f + absExcursion * 0.45f),
                        radius = surroundOuterRadius - surroundStrokeWidth * 0.92f,
                        center = center,
                        style = Stroke(width = 1.4.dp.toPx())
                    )

                    // 4. Moving Carbon-Fiber Woofer Cone (scales & shifts shading with live excursion)
                    val coneScale = 1f + excursion * 0.095f
                    val coneRadius = (surroundOuterRadius - surroundStrokeWidth) * coneScale

                    val coneLightAlpha = (0.28f + excursion * 0.16f).coerceIn(0.12f, 0.52f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF0D1117),
                                Color(0xFF1F2733),
                                Color(0xFF333F52).copy(alpha = coneLightAlpha + 0.5f),
                                Color(0xFF141922)
                            ),
                            center = Offset(cx - coneRadius * 0.14f, cy - coneRadius * 0.14f),
                            radius = coneRadius * 1.15f
                        ),
                        radius = coneRadius,
                        center = center
                    )

                    // Subtle concentric structural cone ribs that expand/contract with excursion
                    for (rib in 1..4) {
                        val ribRadius = coneRadius * (0.48f + rib * 0.115f)
                        drawCircle(
                            color = Color(0xFF47566E).copy(alpha = 0.18f + absExcursion * 0.12f),
                            radius = ribRadius,
                            center = center,
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }

                    // 5. Glowing Voice-Coil Perimeter Ring
                    val dustCapRadius = coneRadius * 0.44f
                    if (smoothDrive > 0.02f) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = (0.55f * smoothDrive + absExcursion * 0.35f).coerceIn(0f, 0.9f)),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = dustCapRadius * 1.55f
                            ),
                            radius = dustCapRadius * 1.55f,
                            center = center
                        )
                    }

                    // 6. Central Domed Metallic Dust Cap (moves slightly more forward for 3D depth)
                    val capOffset = excursion * 4.5f.dp.toPx()
                    val capCenter = Offset(cx, cy - capOffset * 0.25f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF3B4759),
                                Color(0xFF1C232E),
                                Color(0xFF0A0D12)
                            ),
                            center = Offset(capCenter.x - dustCapRadius * 0.28f, capCenter.y - dustCapRadius * 0.28f),
                            radius = dustCapRadius * 1.35f
                        ),
                        radius = dustCapRadius,
                        center = capCenter
                    )
                    drawCircle(
                        color = if (isPlaying) accentColor.copy(alpha = 0.72f + absExcursion * 0.28f) else RackHairline,
                        radius = dustCapRadius,
                        center = capCenter,
                        style = Stroke(width = (1.6f + absExcursion * 1.4f).dp.toPx())
                    )
                }

                // Centered Precision Hz Readout over the Dust Cap
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = String.format(Locale.US, "%.1f", frequencyHz),
                        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = MonoFontFamily),
                        color = if (isPlaying) Color.White else TextSecondary,
                        modifier = Modifier.testTag("tone_frequency_readout")
                    )
                    Text(
                        text = if (isPlaying) "Hz SINE" else "TAP TO PLAY",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isPlaying) accentColor else TextMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Live Sine Wave Oscilloscope Strip (shows exact wavelength tightening 20Hz -> 80Hz)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ObsidianCanvas)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val midY = h * 0.5f

                    // Center zero-crossing grid line
                    drawLine(
                        color = RackHairline.copy(alpha = 0.55f),
                        start = Offset(0f, midY),
                        end = Offset(w, midY),
                        strokeWidth = 1.dp.toPx()
                    )

                    // Number of visible sine cycles scales proportionally with 20Hz..80Hz (1.5 cycles -> 6 cycles)
                    val cycles = 1.5f + normFreq * 4.5f
                    val amp = (h * 0.40f) * (if (isPlaying) smoothDrive.coerceAtLeast(0.12f) else 0.22f)

                    val path = Path()
                    val steps = 120
                    for (i in 0..steps) {
                        val t = i.toFloat() / steps.toFloat()
                        val x = t * w
                        val angle = t * cycles * (2f * PI.toFloat()) - waveScrollPhase
                        val y = midY - sin(angle) * amp
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }

                    // Soft glow under active sine trace
                    if (isPlaying) {
                        drawPath(
                            path = path,
                            color = accentColor.copy(alpha = 0.28f),
                            style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    drawPath(
                        path = path,
                        color = if (isPlaying) accentColor else TextMuted.copy(alpha = 0.65f),
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopEnd),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "PURE SINE WAVE",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                    // Wavelength in air (speed of sound ~343 m/s -> feet)
                    val wavelengthFt = 1125.3f / frequencyHz.coerceAtLeast(20f)
                    Text(
                        text = String.format(Locale.US, "λ %.1f ft", wavelengthFt),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isPlaying) accentColor else TextMuted
                    )
                }
            }
        }
    }
}
