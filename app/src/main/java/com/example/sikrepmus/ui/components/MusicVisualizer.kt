package com.example.sikrepmus.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.sikrepmus.playback.VisualizerData
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.sin

enum class VisualizerStyle(val label: String) {
    BARS("Barras"),
    WAVE("Ondas"),
    OFF("Apagado")
}

@Composable
fun MusicVisualizer(
    data: VisualizerData,
    isPlaying: Boolean,
    style: VisualizerStyle,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    if (style == VisualizerStyle.OFF) return

    val currentData by rememberUpdatedState(data)
    val playingState by rememberUpdatedState(isPlaying)

    val smoothedBands = remember { mutableStateListOf<Float>().apply { repeat(32) { add(0f) } } }
    val peakCaps = remember { mutableStateListOf<Float>().apply { repeat(32) { add(0f) } } }
    var phase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(style) {
        var lastNanos = 0L
        while (isActive) {
            withFrameNanos { nanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = nanos

                val targetBands = currentData.bands
                for (i in 0 until 32) {
                    val target = if (playingState) targetBands.getOrElse(i) { 0f } else 0f
                    val cur = smoothedBands[i]
                    val next = if (target > cur) {
                        cur + (target - cur) * (dt * 24f).coerceAtMost(1f)
                    } else {
                        (cur - dt * 1.8f).coerceAtLeast(target)
                    }
                    smoothedBands[i] = next.coerceIn(0f, 1f)

                    if (next >= peakCaps[i]) {
                        peakCaps[i] = next
                    } else {
                        peakCaps[i] = (peakCaps[i] - dt * 0.7f).coerceAtLeast(next)
                    }
                }

                if (playingState) {
                    phase += dt * (3.2f + currentData.bass * 4f)
                }
            }
        }
    }

    val primary = accentColor
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary

    Canvas(modifier = modifier.fillMaxSize()) {
        when (style) {
            VisualizerStyle.BARS -> {
                val count = smoothedBands.size
                val slotWidth = size.width / count
                val barWidth = (slotWidth * 0.62f).coerceAtLeast(2.dp.toPx())
                val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
                val barBrush = Brush.verticalGradient(listOf(secondary, primary))

                for (i in 0 until count) {
                    val amp = smoothedBands[i]
                    val barHeight = (size.height * amp).coerceAtLeast(2.dp.toPx())
                    val left = i * slotWidth + (slotWidth - barWidth) / 2f
                    val top = size.height - barHeight

                    drawRoundRect(
                        brush = barBrush,
                        topLeft = Offset(left, top),
                        size = Size(barWidth, barHeight),
                        cornerRadius = radius
                    )

                    val peakY = (size.height - size.height * peakCaps[i] - 3.dp.toPx())
                        .coerceIn(0f, size.height - 2.dp.toPx())
                    if (peakCaps[i] > 0.04f) {
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.75f),
                            topLeft = Offset(left, peakY),
                            size = Size(barWidth, 2.dp.toPx()),
                            cornerRadius = radius
                        )
                    }
                }
            }
            VisualizerStyle.WAVE -> {
                val midY = size.height / 2f
                val maxAmp = size.height * 0.42f
                val bassAmp = (0.12f + currentData.bass * 0.88f).coerceIn(0.1f, 1f)
                val midAmp = (0.12f + currentData.mid * 0.88f).coerceIn(0.1f, 1f)
                val trebleAmp = (0.12f + currentData.treble * 0.88f).coerceIn(0.1f, 1f)

                drawWaveLayer(
                    width = size.width,
                    midY = midY,
                    amplitude = maxAmp * bassAmp,
                    cycles = 2.0f,
                    phase = phase,
                    color = primary.copy(alpha = 0.85f),
                    strokeWidth = 3.dp.toPx()
                )
                drawWaveLayer(
                    width = size.width,
                    midY = midY,
                    amplitude = maxAmp * midAmp * 0.75f,
                    cycles = 3.5f,
                    phase = -phase * 1.3f,
                    color = secondary.copy(alpha = 0.65f),
                    strokeWidth = 2.2.dp.toPx()
                )
                drawWaveLayer(
                    width = size.width,
                    midY = midY,
                    amplitude = maxAmp * trebleAmp * 0.55f,
                    cycles = 5.0f,
                    phase = phase * 1.8f,
                    color = tertiary.copy(alpha = 0.5f),
                    strokeWidth = 1.6.dp.toPx()
                )
            }
            VisualizerStyle.OFF -> Unit
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawWaveLayer(
    width: Float,
    midY: Float,
    amplitude: Float,
    cycles: Float,
    phase: Float,
    color: Color,
    strokeWidth: Float
) {
    val path = Path()
    val steps = 64
    for (step in 0..steps) {
        val t = step.toFloat() / steps
        val x = t * width
        // Window envelope so wave tapers smoothly at both edges
        val envelope = sin(PI * t).toFloat()
        val y = midY + sin(2.0 * PI * cycles * t + phase).toFloat() * amplitude * envelope
        if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
    )
}
