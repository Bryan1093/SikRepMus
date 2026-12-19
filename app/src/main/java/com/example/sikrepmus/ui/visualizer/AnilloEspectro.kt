package com.example.sikrepmus.ui.visualizer

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.example.sikrepmus.playback.AudioVisualizerBus
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

enum class EstiloAnillo(val id: String, val etiqueta: String) {
    BARRAS("barras", "Barras"),
    ONDAS("ondas", "Ondas"),
    PUNTOS("puntos", "Puntos"),
    EXPANSIVAS("expansivas", "Expansivas")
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
    val bandasFiltradas = remember { FloatArray(32) }
    val trazos = remember { Array(3) { Path() } }
    val trazoOnda = remember { Path() }
    val puntosX = remember { FloatArray(64) }
    val puntosY = remember { FloatArray(64) }
    val ondasProgreso = remember { FloatArray(6) { -1f } }
    val ondasFuerza = remember { FloatArray(6) }
    val fase = remember { mutableFloatStateOf(0f) }
    val gravesSuaves = remember { mutableFloatStateOf(0f) }
    val reloj = remember { mutableLongStateOf(0L) }

    val tonos = remember(colorAcento) {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(colorAcento.toArgb(), hsv)
        val tono1 = Color.hsv((hsv[0] + 16f) % 360f, (hsv[1] * 0.9f).coerceIn(0.25f, 1f), (hsv[2] * 1.06f).coerceIn(0.4f, 1f))
        val tono2 = Color.hsv((hsv[0] + 340f) % 360f, (hsv[1] * 0.78f).coerceIn(0.2f, 1f), (hsv[2] * 0.86f).coerceIn(0.35f, 1f))
        val claro = lerp(colorAcento, Color.White, 0.35f)
        Triple(tono1, tono2, claro)
    }

    LaunchedEffect(reproduciendo, estilo) {
        var ultimoNs = System.nanoTime()
        var promedioGraves = 0f
        var ultimoGolpeNs = 0L
        var indiceOnda = 0

        while (true) {
            withFrameNanos { ahora ->
                val dt = ((ahora - ultimoNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                ultimoNs = ahora
                val ataque = (dt * 24f).coerceAtMost(1f)
                val caida = (dt * 5.2f).coerceAtMost(1f)
                val bandas = datos.bands

                for (i in 0 until 32) {
                    val objetivo = if (reproduciendo) bandas.getOrElse(i) { 0f }.coerceIn(0f, 1.15f) else 0f
                    val actual = bandasSuaves[i]
                    bandasSuaves[i] = actual + (objetivo - actual) * if (objetivo > actual) ataque else caida
                }
                for (i in 0 until 32) {
                    val ant = bandasSuaves[(i - 1).coerceAtLeast(0)]
                    val act = bandasSuaves[i]
                    val sig = bandasSuaves[(i + 1).coerceAtMost(31)]
                    bandasFiltradas[i] = ant * 0.25f + act * 0.50f + sig * 0.25f
                }

                val graveBruto = if (reproduciendo) datos.bass.coerceIn(0f, 1.25f) else 0f
                val actualGrave = gravesSuaves.floatValue
                gravesSuaves.floatValue = actualGrave + (graveBruto - actualGrave) * if (graveBruto > actualGrave) ataque else caida
                promedioGraves = promedioGraves * 0.92f + graveBruto * 0.08f

                if (reproduciendo && graveBruto - promedioGraves > 0.08f && graveBruto > 0.28f) {
                    if ((ahora - ultimoGolpeNs) >= 150_000_000L) {
                        ultimoGolpeNs = ahora
                        ondasProgreso[indiceOnda] = 0f
                        ondasFuerza[indiceOnda] = graveBruto.coerceIn(0.35f, 1.1f)
                        indiceOnda = (indiceOnda + 1) % ondasProgreso.size
                    }
                }

                for (w in ondasProgreso.indices) {
                    if (ondasProgreso[w] >= 0f) {
                        ondasProgreso[w] += dt * (0.72f + ondasFuerza[w] * 0.35f)
                        if (ondasProgreso[w] >= 1f) {
                            ondasProgreso[w] = -1f
                        }
                    }
                }

                fase.floatValue = (fase.floatValue + dt * if (reproduciendo) 0.9f else 0.18f) % 3600f
                reloj.longValue = ahora
            }
        }
    }

    Canvas(modifier = modifier) {
        reloj.longValue
        val dimMin = min(size.width, size.height)
        val centro = Offset(size.width * 0.5f, size.height * 0.5f)
        val radioBase = dimMin * 0.34f * (1f + gravesSuaves.floatValue * 0.075f)
        val espacioDisponible = (dimMin * 0.5f - radioBase - 6f).coerceAtLeast(8f)
        val alcanceMax = min(dimMin * 0.115f, espacioDisponible)

        drawCircle(
            color = colorAcento.copy(alpha = 0.22f + gravesSuaves.floatValue * 0.24f),
            radius = radioBase * 1.012f,
            center = centro,
            style = Stroke(width = 4f)
        )

        when (estilo) {
            EstiloAnillo.BARRAS -> {
                val totalBarras = 64
                val medio = totalBarras / 2
                val anchoBarra = (dimMin * 0.0085f).coerceIn(2.5f, 6.5f)
                for (i in 0 until totalBarras) {
                    val simetrico = if (i < medio) i else (totalBarras - 1 - i)
                    val bandaIdx = ((simetrico.toFloat() / medio.toFloat()) * 31f).toInt().coerceIn(0, 31)
                    val energia = bandasSuaves[bandaIdx]
                    val largo = (dimMin * 0.014f + energia * alcanceMax).coerceAtMost(espacioDisponible)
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
            }

            EstiloAnillo.ONDAS -> {
                val totalPuntos = 64
                val medioPuntos = totalPuntos / 2
                val brochaPrincipal = Brush.sweepGradient(
                    colors = listOf(colorAcento, tonos.first, tonos.second, colorAcento),
                    center = centro
                )

                for (capa in 2 downTo 0) {
                    val trazo = trazos[capa]
                    trazo.reset()
                    val esPrincipal = capa == 0
                    val desfase = capa * 0.62f
                    val bandOffset = capa * 2
                    val amplitudCapa = when (capa) {
                        2 -> alcanceMax * 1.0f
                        1 -> alcanceMax * 0.88f
                        else -> alcanceMax * 0.74f
                    }
                    val radioCapa = when (capa) {
                        2 -> radioBase + alcanceMax * 0.16f
                        1 -> radioBase + alcanceMax * 0.08f
                        else -> radioBase
                    }

                    for (p in 0 until totalPuntos) {
                        val simetrico = if (p < medioPuntos) p else (totalPuntos - 1 - p)
                        val bandaIdx = (((simetrico.toFloat() / medioPuntos.toFloat()) * 31f).toInt() + bandOffset).coerceIn(0, 31)
                        val energia = bandasFiltradas[bandaIdx]
                        val respiracion = sin(simetrico * 0.28f + fase.floatValue * 1.4f - desfase) * (0.014f + energia * 0.028f)
                        val desplazamiento = (energia * amplitudCapa * 0.84f + respiracion * radioBase).coerceIn(0f, espacioDisponible)
                        val radio = (radioCapa + desplazamiento).coerceAtMost(radioBase + espacioDisponible)
                        val angulo = (p.toFloat() / totalPuntos.toFloat()) * (2.0 * PI).toFloat() - (PI / 2.0).toFloat()
                        puntosX[p] = centro.x + cos(angulo) * radio
                        puntosY[p] = centro.y + sin(angulo) * radio
                    }

                    val iniX = (puntosX[totalPuntos - 1] + puntosX[0]) * 0.5f
                    val iniY = (puntosY[totalPuntos - 1] + puntosY[0]) * 0.5f
                    trazo.moveTo(iniX, iniY)
                    for (p in 0 until totalPuntos) {
                        val sig = (p + 1) % totalPuntos
                        val midX = (puntosX[p] + puntosX[sig]) * 0.5f
                        val midY = (puntosY[p] + puntosY[sig]) * 0.5f
                        trazo.quadraticTo(puntosX[p], puntosY[p], midX, midY)
                    }
                    trazo.close()

                    if (esPrincipal) {
                        drawPath(
                            path = trazo,
                            color = colorAcento.copy(alpha = 0.11f + gravesSuaves.floatValue * 0.07f),
                            style = Fill
                        )
                        drawPath(
                            path = trazo,
                            color = tonos.third.copy(alpha = 0.20f),
                            style = Stroke(width = 9.5f, cap = StrokeCap.Round)
                        )
                        drawPath(
                            path = trazo,
                            brush = brochaPrincipal,
                            style = Stroke(width = 5.5f, cap = StrokeCap.Round)
                        )
                    } else {
                        val colorSec = if (capa == 1) tonos.first else tonos.second
                        drawPath(
                            path = trazo,
                            color = colorSec.copy(alpha = if (capa == 1) 0.58f else 0.36f),
                            style = Stroke(width = if (capa == 1) 3.8f else 2.8f, cap = StrokeCap.Round)
                        )
                    }
                }
            }

            EstiloAnillo.PUNTOS -> {
                val totalPuntos = 84
                val medio = totalPuntos / 2
                val radioPuntoBase = (dimMin * 0.0052f).coerceIn(2.2f, 4.5f)
                for (i in 0 until totalPuntos) {
                    val simetrico = if (i < medio) i else (totalPuntos - 1 - i)
                    val bandaIdx = ((simetrico.toFloat() / medio.toFloat()) * 31f).toInt().coerceIn(0, 31)
                    val energia = bandasSuaves[bandaIdx]
                    val distancia = (dimMin * 0.016f + energia * alcanceMax * 0.92f).coerceAtMost(espacioDisponible)
                    val angulo = (i.toFloat() / totalPuntos.toFloat()) * (2.0 * PI).toFloat() - (PI / 2.0).toFloat()
                    val pos = Offset(
                        centro.x + cos(angulo) * (radioBase + distancia),
                        centro.y + sin(angulo) * (radioBase + distancia)
                    )
                    val tamano = radioPuntoBase * (1f + energia * 1.1f)
                    val colorPunto = lerp(tonos.third, Color.White, energia.coerceIn(0f, 1f))
                    val alfa = (0.45f + energia * 0.55f).coerceIn(0.45f, 1f)
                    drawCircle(
                        color = colorPunto.copy(alpha = alfa),
                        radius = tamano,
                        center = pos
                    )
                }
            }

            EstiloAnillo.EXPANSIVAS -> {
                drawCircle(
                    color = tonos.third.copy(alpha = 0.28f),
                    radius = radioBase + 3f,
                    center = centro,
                    style = Stroke(width = 2.2f)
                )
                var masReciente = -1
                var menorProgreso = 2f
                for (w in ondasProgreso.indices) {
                    val p = ondasProgreso[w]
                    if (p >= 0f && p < menorProgreso) {
                        menorProgreso = p
                        masReciente = w
                    }
                }
                for (w in ondasProgreso.indices) {
                    val p = ondasProgreso[w]
                    if (p < 0f) continue
                    val radioOnda = radioBase + p * espacioDisponible
                    val alfa = ((1f - p) * (1f - p) * (0.72f + ondasFuerza[w] * 0.25f)).coerceIn(0f, 1f)
                    val grosor = (6.5f * (1f - p * 0.72f)).coerceAtLeast(1.4f)
                    val colorOnda = if (w == masReciente) tonos.third else colorAcento
                    drawCircle(
                        color = colorOnda.copy(alpha = alfa),
                        radius = radioOnda,
                        center = centro,
                        style = Stroke(width = grosor)
                    )
                }
            }
        }

        if (mostrarOndaPcm && reproduciendo && datos.waveform.isNotEmpty()) {
            val muestras = datos.waveform
            val totalOnda = 64
            val paso = (muestras.size / totalOnda).coerceAtLeast(1)
            val radioOndaBase = radioBase * 1.07f
            val ampOnda = min(dimMin * (0.042f + gravesSuaves.floatValue * 0.048f), espacioDisponible * 0.85f)
            trazoOnda.reset()
            for (p in 0 until totalOnda) {
                val m = muestras[(p * paso).coerceAtMost(muestras.lastIndex)]
                val r = (radioOndaBase + m * ampOnda).coerceIn(radioBase, radioBase + espacioDisponible)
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
                color = colorAcento.copy(alpha = 0.65f),
                style = Stroke(width = 2.6f, cap = StrokeCap.Round)
            )
        }
    }
}
