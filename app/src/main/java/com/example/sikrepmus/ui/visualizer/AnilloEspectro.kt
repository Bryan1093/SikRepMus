package com.example.sikrepmus.ui.visualizer

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.sikrepmus.playback.AudioVisualizerBus
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

enum class EstiloAnillo(val id: String, val etiqueta: String) {
    BARRAS("barras", "Barras"),
    ONDAS("ondas", "Ondas")
}

@Composable
fun AnilloEspectro(
    estilo: EstiloAnillo,
    reproduciendo: Boolean,
    colorAcento: Color,
    mostrarOndaPcm: Boolean = true,
    modifier: Modifier = Modifier
) {
    val datos by AudioVisualizerBus.data.collectAsState()
    val bandasSuaves = remember { FloatArray(32) }
    val trazos = remember { Array(4) { Path() } }
    val trazoOnda = remember { Path() }
    val puntosX = remember { FloatArray(64) }
    val puntosY = remember { FloatArray(64) }
    val fase = remember { mutableFloatStateOf(0f) }
    val gravesSuaves = remember { mutableFloatStateOf(0f) }
    val reloj = remember { mutableLongStateOf(0L) }

    LaunchedEffect(reproduciendo) {
        var ultimoNs = System.nanoTime()
        while (true) {
            withFrameNanos { ahora ->
                val dt = ((ahora - ultimoNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                ultimoNs = ahora
                val ataque = (dt * 24f).coerceAtMost(1f)
                val caida = (dt * 5.2f).coerceAtMost(1f)
                val bandas = datos.bands
                for (i in 0 until 32) {
                    val objetivo = if (reproduciendo) bandas.getOrElse(i) { 0f }.coerceIn(0f, 1.2f) else 0f
                    val actual = bandasSuaves[i]
                    bandasSuaves[i] = actual + (objetivo - actual) * if (objetivo > actual) ataque else caida
                }
                val objetivoGrave = if (reproduciendo) datos.bass.coerceIn(0f, 1.3f) else 0f
                val actualGrave = gravesSuaves.floatValue
                gravesSuaves.floatValue = actualGrave + (objetivoGrave - actualGrave) * if (objetivoGrave > actualGrave) ataque else caida
                fase.floatValue = (fase.floatValue + dt * if (reproduciendo) 0.9f else 0.18f) % 3600f
                reloj.longValue = ahora
            }
        }
    }

    Canvas(modifier = modifier) {
        reloj.longValue
        val centro = Offset(size.width * 0.5f, size.height * 0.5f)
        val radioBase = min(size.width, size.height) * 0.34f * (1f + gravesSuaves.floatValue * 0.08f)
        val alcanceMax = min(size.width, size.height) * 0.12f

        drawCircle(
            color = colorAcento.copy(alpha = 0.22f + gravesSuaves.floatValue * 0.25f),
            radius = radioBase * 1.015f,
            center = centro,
            style = Stroke(width = 4.5f)
        )

        if (estilo == EstiloAnillo.BARRAS) {
            val totalBarras = 64
            val medio = totalBarras / 2
            val anchoBarra = (min(size.width, size.height) * 0.0085f).coerceIn(2.5f, 6.5f)
            for (i in 0 until totalBarras) {
                val simetrico = if (i < medio) i else (totalBarras - 1 - i)
                val bandaIdx = ((simetrico.toFloat() / medio.toFloat()) * 31f).toInt().coerceIn(0, 31)
                val energia = bandasSuaves[bandaIdx]
                val largo = (min(size.width, size.height) * 0.014f) + energia * alcanceMax
                val angulo = (i.toFloat() / totalBarras.toFloat()) * (2.0 * PI).toFloat() - (PI / 2.0).toFloat()
                val cosA = cos(angulo)
                val sinA = sin(angulo)
                val inicio = Offset(centro.x + cosA * radioBase, centro.y + sinA * radioBase)
                val fin = Offset(centro.x + cosA * (radioBase + largo), centro.y + sinA * (radioBase + largo))
                drawLine(
                    color = colorAcento.copy(alpha = 0.28f + energia * 0.32f),
                    start = inicio,
                    end = fin,
                    strokeWidth = anchoBarra * 1.9f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.78f + energia * 0.22f),
                    start = inicio,
                    end = fin,
                    strokeWidth = anchoBarra,
                    cap = StrokeCap.Round
                )
            }
        } else {
            val totalPuntos = 64
            val medioPuntos = totalPuntos / 2
            for (capa in 0 until 4) {
                val trazo = trazos[capa]
                trazo.reset()
                val velocidad = (capa + 1) * 0.42f * if (capa % 2 == 0) 1f else -1f
                val giro = fase.floatValue * velocidad
                val matiz = (fase.floatValue * 18f + capa * 55f) % 360f
                val colorCapa = Color.hsv(matiz, 0.78f, 0.96f).copy(alpha = 0.72f - capa * 0.11f)
                val grosor = (5.5f - capa * 0.8f).coerceAtLeast(2.2f)
                val radioCapa = radioBase + capa * (min(size.width, size.height) * 0.012f) + gravesSuaves.floatValue * (6f + capa * 3f)

                for (p in 0 until totalPuntos) {
                    val simetrico = if (p < medioPuntos) p else (totalPuntos - 1 - p)
                    val bandaIdx = ((simetrico.toFloat() / medioPuntos.toFloat()) * 31f).toInt().coerceIn(0, 31)
                    val energia = bandasSuaves[(bandaIdx + capa * 3) % 32]
                    val onda = sin(p * 0.35f + giro * 2.2f) * (0.018f + energia * 0.05f)
                    val radio = radioCapa + energia * (alcanceMax * (0.85f - capa * 0.1f)) + onda * radioBase
                    val angulo = (p.toFloat() / totalPuntos.toFloat()) * (2.0 * PI).toFloat() + giro * 0.25f
                    puntosX[p] = centro.x + cos(angulo) * radio
                    puntosY[p] = centro.y + sin(angulo) * radio
                }

                val inicioX = (puntosX[totalPuntos - 1] + puntosX[0]) * 0.5f
                val inicioY = (puntosY[totalPuntos - 1] + puntosY[0]) * 0.5f
                trazo.moveTo(inicioX, inicioY)
                for (p in 0 until totalPuntos) {
                    val sig = (p + 1) % totalPuntos
                    val midX = (puntosX[p] + puntosX[sig]) * 0.5f
                    val midY = (puntosY[p] + puntosY[sig]) * 0.5f
                    trazo.quadraticTo(puntosX[p], puntosY[p], midX, midY)
                }
                trazo.close()
                drawPath(
                    path = trazo,
                    color = colorCapa,
                    style = Stroke(width = grosor, cap = StrokeCap.Round)
                )
            }
        }

        if (mostrarOndaPcm && reproduciendo && datos.waveform.isNotEmpty()) {
            val muestras = datos.waveform
            val totalOnda = 64
            val paso = (muestras.size / totalOnda).coerceAtLeast(1)
            val radioOndaBase = radioBase * 1.08f
            val ampOnda = min(size.width, size.height) * (0.045f + gravesSuaves.floatValue * 0.055f)
            trazoOnda.reset()
            for (p in 0 until totalOnda) {
                val m = muestras[(p * paso).coerceAtMost(muestras.lastIndex)]
                val r = radioOndaBase + m * ampOnda
                val ang = (p.toFloat() / totalOnda.toFloat()) * (2.0 * PI).toFloat() + fase.floatValue * 0.35f
                puntosX[p] = centro.x + cos(ang) * r
                puntosY[p] = centro.y + sin(ang) * r
            }
            val iniX = (puntosX[totalOnda - 1] + puntosX[0]) * 0.5f
            val iniY = (puntosY[totalOnda - 1] + puntosY[0]) * 0.5f
            trazoOnda.moveTo(iniX, iniY)
            for (p in 0 until totalOnda) {
                val sig = (p + 1) % totalOnda
                trazoOnda.quadraticTo(
                    puntosX[p],
                    puntosY[p],
                    (puntosX[p] + puntosX[sig]) * 0.5f,
                    (puntosY[p] + puntosY[sig]) * 0.5f
                )
            }
            trazoOnda.close()
            drawPath(
                path = trazoOnda,
                color = colorAcento.copy(alpha = 0.72f),
                style = Stroke(width = 3.0f, cap = StrokeCap.Round)
            )
        }
    }
}
