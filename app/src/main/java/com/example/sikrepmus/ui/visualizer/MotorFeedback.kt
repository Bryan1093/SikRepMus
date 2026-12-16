package com.example.sikrepmus.ui.visualizer

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal enum class FeedbackWaveStyle {
    NONE,
    HORIZONTAL,
    CIRCULAR
}

internal class MotorFeedback {

    private val texturas = IntArray(3)
    private val marcos = IntArray(3)
    private var programaMezcla = 0
    private var programaCopia = 0
    private var programaOnda = 0
    private var actual = 0

    private var screenWidth = 1
    private var screenHeight = 1
    private var fboWidth = 1
    private var fboHeight = 1
    private var listo = false

    private val waveCoords = FloatArray(WAVE_POINTS * 2)
    private val waveBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(WAVE_POINTS * 2 * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()

    val renderWidth: Int
        get() = if (listo) fboWidth else screenWidth

    val renderHeight: Int
        get() = if (listo) fboHeight else screenHeight

    fun crear() {
        texturas.fill(0)
        marcos.fill(0)
        listo = false
        programaMezcla = crearPrograma(VERTICE, FRAGMENTO_MEZCLA)
        programaCopia = crearPrograma(VERTICE, FRAGMENTO_COPIA)
        programaOnda = crearPrograma(VERTICE_ONDA, FRAGMENTO_ONDA)
    }

    fun redimensionar(ancho: Int, alto: Int) {
        screenWidth = ancho.coerceAtLeast(1)
        screenHeight = alto.coerceAtLeast(1)
        fboWidth = (screenWidth / 2).coerceAtLeast(1)
        fboHeight = (screenHeight / 2).coerceAtLeast(1)
        actual = 0

        if (programaMezcla == 0 || programaCopia == 0) {
            listo = false
            return
        }

        GLES20.glDeleteTextures(3, texturas, 0)
        GLES20.glDeleteFramebuffers(3, marcos, 0)
        GLES20.glGenTextures(3, texturas, 0)
        GLES20.glGenFramebuffers(3, marcos, 0)

        var allComplete = true
        for (i in 0 until 3) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texturas[i])
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D,
                0,
                GLES20.GL_RGBA,
                fboWidth,
                fboHeight,
                0,
                GLES20.GL_RGBA,
                GLES20.GL_UNSIGNED_BYTE,
                null
            )
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, marcos[i])
            GLES20.glFramebufferTexture2D(
                GLES20.GL_FRAMEBUFFER,
                GLES20.GL_COLOR_ATTACHMENT0,
                GLES20.GL_TEXTURE_2D,
                texturas[i],
                0
            )
            if (GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) != GLES20.GL_FRAMEBUFFER_COMPLETE) {
                allComplete = false
            } else {
                GLES20.glViewport(0, 0, fboWidth, fboHeight)
                GLES20.glClearColor(0.035f, 0.035f, 0.043f, 1f)
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            }
        }

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, screenWidth, screenHeight)
        listo = allComplete
    }

    fun limpiarEstelas() {
        if (!listo) return
        GLES20.glViewport(0, 0, fboWidth, fboHeight)
        for (i in 0..1) {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, marcos[i])
            GLES20.glClearColor(0.035f, 0.035f, 0.043f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, screenWidth, screenHeight)
    }

    fun iniciarEscena() {
        if (!listo) {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glViewport(0, 0, screenWidth, screenHeight)
            return
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, marcos[2])
        GLES20.glViewport(0, 0, fboWidth, fboHeight)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
    }

    fun componer(
        tiempo: Float,
        bajo: Float,
        medio: Float,
        vertices: FloatBuffer,
        waveform: List<Float> = emptyList(),
        colorR: Float = 1f,
        colorG: Float = 0.54f,
        colorB: Float = 0.17f,
        isPlaying: Boolean = false,
        transitionBoost: Float = 0f,
        waveStyle: FeedbackWaveStyle = FeedbackWaveStyle.NONE
    ) {
        if (!listo) return

        // 0. Draw live MilkDrop-style PCM waveform into current scene FBO (marcos[2])
        if (isPlaying && programaOnda != 0 && waveStyle != FeedbackWaveStyle.NONE && waveform.isNotEmpty()) {
            dibujarOndaPcm(waveform, bajo, colorR, colorG, colorB, waveStyle)
        }

        val anterior = actual
        actual = 1 - actual

        // 1. Blend current scene + warped previous frame into ping-pong FBO
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, marcos[actual])
        GLES20.glViewport(0, 0, fboWidth, fboHeight)
        GLES20.glUseProgram(programaMezcla)
        enlazar(programaMezcla, "u_escena", 0, texturas[2])
        enlazar(programaMezcla, "u_anterior", 1, texturas[anterior])
        val zoom = (0.986f - bajo * 0.028f).coerceIn(0.92f, 0.995f)
        val giro = 0.007f * sin(tiempo * 0.35f) + medio * 0.008f
        val aspect = fboWidth.toFloat() / fboHeight.coerceAtLeast(1).toFloat()
        val decay = (0.88f + transitionBoost.coerceIn(0f, 1f) * 0.05f).coerceIn(0.84f, 0.94f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(programaMezcla, "u_zoom"), zoom)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(programaMezcla, "u_giro"), giro)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(programaMezcla, "u_aspect"), aspect)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(programaMezcla, "u_decay"), decay)
        dibujar(programaMezcla, vertices)

        // 2. Blit final result to screen at full viewport resolution
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, screenWidth, screenHeight)
        GLES20.glUseProgram(programaCopia)
        enlazar(programaCopia, "u_escena", 0, texturas[actual])
        dibujar(programaCopia, vertices)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    }

    private fun dibujarOndaPcm(
        waveform: List<Float>,
        bajo: Float,
        r: Float,
        g: Float,
        b: Float,
        waveStyle: FeedbackWaveStyle
    ) {
        val count = minOf(WAVE_POINTS, waveform.size)
        if (count < 2) return
        val aspect = fboWidth.toFloat() / fboHeight.coerceAtLeast(1).toFloat()

        if (waveStyle == FeedbackWaveStyle.CIRCULAR) {
            val baseR = 0.34f + bajo * 0.06f
            val amp = 0.14f + bajo * 0.14f
            for (i in 0 until count) {
                val angle = (i.toFloat() / count.toFloat()) * (2.0 * PI).toFloat()
                val rad = (baseR + waveform[i] * amp).coerceIn(0.12f, 0.75f)
                waveCoords[i * 2] = (cos(angle) * rad) / aspect.coerceAtLeast(0.5f)
                waveCoords[i * 2 + 1] = sin(angle) * rad
            }
        } else {
            val amp = 0.24f + bajo * 0.22f
            for (i in 0 until count) {
                val x = -0.92f + (i.toFloat() / (count - 1)) * 1.84f
                val y = (waveform[i] * amp).coerceIn(-0.45f, 0.45f)
                waveCoords[i * 2] = x
                waveCoords[i * 2 + 1] = y
            }
        }
        waveBuffer.position(0)
        waveBuffer.put(waveCoords, 0, count * 2)
        waveBuffer.position(0)

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, marcos[2])
        GLES20.glViewport(0, 0, fboWidth, fboHeight)
        GLES20.glUseProgram(programaOnda)
        GLES20.glUniform4f(
            GLES20.glGetUniformLocation(programaOnda, "u_waveColor"),
            r,
            g,
            b,
            0.78f
        )
        GLES20.glLineWidth(3.0f)
        val pos = GLES20.glGetAttribLocation(programaOnda, "a_posicion")
        if (pos >= 0) {
            GLES20.glEnableVertexAttribArray(pos)
            GLES20.glVertexAttribPointer(pos, 2, GLES20.GL_FLOAT, false, 0, waveBuffer)
            val drawMode = if (waveStyle == FeedbackWaveStyle.CIRCULAR) {
                GLES20.GL_LINE_LOOP
            } else {
                GLES20.GL_LINE_STRIP
            }
            GLES20.glDrawArrays(drawMode, 0, count)
            GLES20.glDisableVertexAttribArray(pos)
        }
    }

    private fun enlazar(programa: Int, nombre: String, unidad: Int, textura: Int) {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unidad)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textura)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(programa, nombre), unidad)
    }

    private fun dibujar(programa: Int, vertices: FloatBuffer) {
        val posicion = GLES20.glGetAttribLocation(programa, "a_posicion")
        if (posicion < 0) return
        vertices.position(0)
        GLES20.glEnableVertexAttribArray(posicion)
        GLES20.glVertexAttribPointer(posicion, 2, GLES20.GL_FLOAT, false, 0, vertices)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(posicion)
    }

    private fun crearPrograma(vertice: String, fragmento: String): Int {
        val vs = crearShader(GLES20.GL_VERTEX_SHADER, vertice)
        val fs = crearShader(GLES20.GL_FRAGMENT_SHADER, fragmento)
        if (vs == 0 || fs == 0) {
            if (vs != 0) GLES20.glDeleteShader(vs)
            if (fs != 0) GLES20.glDeleteShader(fs)
            return 0
        }

        val programa = GLES20.glCreateProgram()
        GLES20.glAttachShader(programa, vs)
        GLES20.glAttachShader(programa, fs)
        GLES20.glLinkProgram(programa)

        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(programa, GLES20.GL_LINK_STATUS, linkStatus, 0)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)

        if (linkStatus[0] != GLES20.GL_TRUE) {
            GLES20.glDeleteProgram(programa)
            return 0
        }
        return programa
    }

    private fun crearShader(tipo: Int, codigo: String): Int {
        val shader = GLES20.glCreateShader(tipo)
        GLES20.glShaderSource(shader, codigo)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            GLES20.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    private companion object {
        const val WAVE_POINTS = 256

        const val VERTICE = """
            attribute vec2 a_posicion;
            varying vec2 v_uv;
            void main() {
                v_uv = a_posicion * 0.5 + 0.5;
                gl_Position = vec4(a_posicion, 0.0, 1.0);
            }
        """

        const val FRAGMENTO_MEZCLA = """
            precision mediump float;
            uniform sampler2D u_escena;
            uniform sampler2D u_anterior;
            uniform float u_zoom;
            uniform float u_giro;
            uniform float u_aspect;
            uniform float u_decay;
            varying vec2 v_uv;
            void main() {
                vec2 p = (v_uv - 0.5) * u_zoom;
                p.x *= u_aspect;
                float c = cos(u_giro);
                float s = sin(u_giro);
                p = vec2(p.x * c - p.y * s, p.x * s + p.y * c);
                p.x /= u_aspect;
                vec3 estela = max(texture2D(u_anterior, p + 0.5).rgb * u_decay - 0.005, 0.0);
                vec3 escena = texture2D(u_escena, v_uv).rgb;
                gl_FragColor = vec4(max(escena, estela), 1.0);
            }
        """

        const val FRAGMENTO_COPIA = """
            precision mediump float;
            uniform sampler2D u_escena;
            varying vec2 v_uv;
            void main() {
                gl_FragColor = texture2D(u_escena, v_uv);
            }
        """

        const val VERTICE_ONDA = """
            attribute vec2 a_posicion;
            void main() {
                gl_Position = vec4(a_posicion, 0.0, 1.0);
            }
        """

        const val FRAGMENTO_ONDA = """
            precision mediump float;
            uniform vec4 u_waveColor;
            void main() {
                gl_FragColor = u_waveColor;
            }
        """
    }
}
