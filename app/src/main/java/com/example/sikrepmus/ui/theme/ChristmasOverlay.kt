package com.example.sikrepmus.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private data class Snowflake(
    val xFrac: Float,
    var yFrac: Float,
    val speed: Float,
    val radiusDp: Float,
    val swayAmp: Float,
    val swayPhase: Float,
    val alpha: Float
)

@Composable
fun ChristmasAtmosphereOverlay(modifier: Modifier = Modifier) {
    val snowflakes = remember {
        val rng = Random(2026)
        List(38) {
            Snowflake(
                xFrac = rng.nextFloat(),
                yFrac = rng.nextFloat(),
                speed = 0.045f + rng.nextFloat() * 0.075f,
                radiusDp = 1.6f + rng.nextFloat() * 2.8f,
                swayAmp = 0.012f + rng.nextFloat() * 0.02f,
                swayPhase = rng.nextFloat() * (2f * PI.toFloat()),
                alpha = 0.35f + rng.nextFloat() * 0.5f
            )
        }
    }

    var timeSec by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (isActive) {
            withFrameNanos { nanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = nanos
                timeSec += dt
                for (flake in snowflakes) {
                    flake.yFrac += flake.speed * dt
                    if (flake.yFrac > 1.03f) flake.yFrac = -0.03f
                }
            }
        }
    }

    val bulbColors = remember {
        listOf(
            Color(0xFFFF4D5A),
            Color(0xFFFFD166),
            Color(0xFF2EC4B6),
            Color(0xFFFFF3D6)
        )
    }

    val density = LocalDensity.current
    val statusBarTopPx = WindowInsets.statusBars.getTop(density).toFloat()

    Canvas(modifier = modifier.fillMaxSize()) {
        // 1. Falling Snowflakes
        for (flake in snowflakes) {
            val swayX = sin(timeSec * 1.4f + flake.swayPhase) * flake.swayAmp
            val x = ((flake.xFrac + swayX) * size.width).coerceIn(0f, size.width)
            val y = flake.yFrac * size.height
            drawCircle(
                color = Color.White.copy(alpha = flake.alpha),
                radius = flake.radiusDp.dp.toPx(),
                center = Offset(x, y)
            )
        }

        // 2. Top Garland Scallops & Twinkling Fairy Lights
        val scallops = 6
        val scallopWidth = size.width / scallops
        val topY = statusBarTopPx + 2.dp.toPx()
        val sagY = statusBarTopPx + 22.dp.toPx()

        val garlandPath = Path()
        for (i in 0 until scallops) {
            val startX = i * scallopWidth
            val endX = (i + 1) * scallopWidth
            val midX = (startX + endX) / 2f
            if (i == 0) garlandPath.moveTo(startX, topY)
            garlandPath.quadraticTo(midX, sagY, endX, topY)
        }

        drawPath(
            path = garlandPath,
            color = Color(0xFF1B4332),
            style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
        )
        drawPath(
            path = garlandPath,
            color = Color(0xFF2D6A4F),
            style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
        )

        val bulbCount = 12
        for (i in 0 until bulbCount) {
            val tGlobal = (i + 0.5f) / bulbCount
            val x = tGlobal * size.width
            val localT = (tGlobal * scallops) % 1f
            val yOffset = 4f * localT * (1f - localT) * (sagY - topY)
            val y = topY + yOffset + 4.dp.toPx()

            val color = bulbColors[i % bulbColors.size]
            val pulse = 0.45f + 0.55f * (0.5f + 0.5f * sin(timeSec * 3.2f + i * 0.9f))

            // Soft glow halo
            drawCircle(
                color = color.copy(alpha = 0.28f * pulse),
                radius = 9.dp.toPx(),
                center = Offset(x, y)
            )
            // Bulb core
            drawCircle(
                color = color.copy(alpha = 0.6f + 0.4f * pulse),
                radius = 3.2.dp.toPx(),
                center = Offset(x, y)
            )
        }
    }
}

@Composable
fun SantaHatOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        rotate(degrees = -18f, pivot = Offset(w * 0.5f, h * 0.5f)) {
            // Red curved hat body
            val hatPath = Path().apply {
                moveTo(w * 0.14f, h * 0.72f)
                quadraticTo(w * 0.42f, h * 0.08f, w * 0.88f, h * 0.34f)
                quadraticTo(w * 0.64f, h * 0.45f, w * 0.84f, h * 0.72f)
                close()
            }
            drawPath(path = hatPath, color = Color(0xFFD90429))

            // Subtle highlight fold
            val highlightPath = Path().apply {
                moveTo(w * 0.24f, h * 0.68f)
                quadraticTo(w * 0.44f, h * 0.22f, w * 0.74f, h * 0.34f)
                quadraticTo(w * 0.48f, h * 0.35f, w * 0.38f, h * 0.68f)
                close()
            }
            drawPath(path = highlightPath, color = Color(0xFFEF233C))

            // Fluffy white trim band
            drawRoundRect(
                color = Color(0xFFF8F9FA),
                topLeft = Offset(w * 0.08f, h * 0.64f),
                size = Size(w * 0.80f, h * 0.22f),
                cornerRadius = CornerRadius(h * 0.11f, h * 0.11f)
            )

            // White pom-pom
            drawCircle(
                color = Color.White,
                radius = w * 0.12f,
                center = Offset(w * 0.88f, h * 0.35f)
            )
        }
    }
}
