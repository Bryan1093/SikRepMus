package com.example.sikrepmus.ui.visualizer

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.sikrepmus.playback.AudioVisualizerBus
import kotlinx.coroutines.delay
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

enum class ShaderEngine {
    NEBULA,
    TUNNEL,
    SPECTRUM,
    KALEIDOSCOPE,
    AURORA,
    VORTEX,
    PULSE_RINGS,
    SYNTHWAVE,
    STARFIELD,
    FIRE_EQ,
    MANDALA,
    LIQUID_WAVES,
    LIGHT_RIBBONS,
    ICE_PLASMA,
    ATOMIC_ORBITS,
    GRAVITY_WATER
}

enum class VisualCategory(val label: String) {
    COSMIC("Cósmicos"),
    TUNNELS("Túneles"),
    GEOMETRY("Geometría"),
    PLASMA("Plasma"),
    RETRO("Retro"),
    SPECTRUM("Espectro")
}

enum class VisualAutoChangeMode(val id: String, val label: String, val intervalSec: Int?) {
    FIXED("fixed", "Fijo", null),
    ON_TRACK("on_track", "Cada canción", null),
    EVERY_10S("10s", "Cada 10s", 10),
    EVERY_20S("20s", "Cada 20s", 20),
    EVERY_30S("30s", "Cada 30s", 30),
    EVERY_60S("60s", "Cada 60s", 60)
}

object VisualPrefs {
    private const val PREFS_NAME = "sikrepmus_visual_prefs"
    private const val KEY_AUTO_MODE = "visual_auto_change_mode"
    private const val KEY_VISUAL_MODE = "visual_mode_key"
    private const val KEY_SHOW_PCM_WAVE = "visual_show_pcm_wave"
    private const val KEY_FAVORITE_PRESETS = "visual_favorite_presets"
    private const val KEY_RING_STYLE = "visual_ring_style"
    private const val KEY_FADE_CONTROLS = "visual_fade_controls"
    private const val KEY_COMBINE_GPU_RING = "visual_combine_gpu_ring"
    private const val KEY_LAST_GPU_PRESET_ID = "visual_last_gpu_preset_id"

    fun getAutoChangeMode(context: Context): VisualAutoChangeMode {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = sp.getString(KEY_AUTO_MODE, VisualAutoChangeMode.FIXED.id)
        return VisualAutoChangeMode.entries.find { it.id == saved } ?: VisualAutoChangeMode.FIXED
    }

    fun setAutoChangeMode(context: Context, mode: VisualAutoChangeMode) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_AUTO_MODE, mode.id)
            .apply()
    }

    fun getVisualModeKey(context: Context): String {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val defaultId = VisualPresetsCatalog.all.first().id
        return sp.getString(KEY_VISUAL_MODE, "gpu:$defaultId") ?: "gpu:$defaultId"
    }

    fun setVisualModeKey(context: Context, key: String) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_VISUAL_MODE, key)
            .apply()
    }

    fun getShowPcmWave(context: Context): Boolean {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return sp.getBoolean(KEY_SHOW_PCM_WAVE, true)
    }

    fun setShowPcmWave(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SHOW_PCM_WAVE, enabled)
            .apply()
    }

    fun getFavoritePresetIds(context: Context): Set<String> {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return sp.getStringSet(KEY_FAVORITE_PRESETS, emptySet())?.toSet() ?: emptySet()
    }

    fun toggleFavoritePreset(context: Context, presetId: String): Set<String> {
        val current = getFavoritePresetIds(context).toMutableSet()
        if (!current.add(presetId)) {
            current.remove(presetId)
        }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_FAVORITE_PRESETS, current)
            .apply()
        return current
    }

    fun getRingStyle(context: Context): EstiloAnillo {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = sp.getString(KEY_RING_STYLE, EstiloAnillo.BARRAS.id)
        return EstiloAnillo.entries.find { it.id == saved } ?: EstiloAnillo.BARRAS
    }

    fun setRingStyle(context: Context, style: EstiloAnillo) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RING_STYLE, style.id)
            .apply()
    }

    fun getFadeControls(context: Context): Boolean {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return sp.getBoolean(KEY_FADE_CONTROLS, false)
    }

    fun setFadeControls(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_FADE_CONTROLS, enabled)
            .apply()
    }

    fun getCombineGpuWithRing(context: Context): Boolean {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return sp.getBoolean(KEY_COMBINE_GPU_RING, false)
    }

    fun setCombineGpuWithRing(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_COMBINE_GPU_RING, enabled)
            .apply()
    }

    fun getLastGpuPresetId(context: Context): String {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val defaultId = VisualPresetsCatalog.all.first().id
        return sp.getString(KEY_LAST_GPU_PRESET_ID, defaultId) ?: defaultId
    }

    fun setLastGpuPresetId(context: Context, id: String) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_GPU_PRESET_ID, id)
            .apply()
    }
}

data class GpuVisualPreset(
    val id: String,
    val label: String,
    val category: VisualCategory,
    val isPro: Boolean,
    val engine: ShaderEngine,
    val useArtworkColor: Boolean = false,
    val colorA: Long,
    val colorB: Long,
    val speed: Float = 1.0f,
    val complexity: Float = 1.0f,
    val scale: Float = 1.0f,
    val reactivity: Float = 1.0f
)

object VisualPresetsCatalog {
    // 62 GPU Visual Effects: 12 Free + 50 Pro
    val all: List<GpuVisualPreset> = listOf(
        // --- 12 FREE ---
        GpuVisualPreset("nebula_dyn", "Nebulosa Dinámica", VisualCategory.COSMIC, false, ShaderEngine.NEBULA, true, 0xFFFF8A2B, 0xFF38BDF8, 1.0f, 1.0f, 1.0f, 1.0f),
        GpuVisualPreset("light_ribbons_45", "Ondas de Luz 45", VisualCategory.SPECTRUM, false, ShaderEngine.LIGHT_RIBBONS, false, 0xFF00E5FF, 0xFFD946EF, 1.1f, 1.2f, 1.0f, 1.3f),
        GpuVisualPreset("ice_plasma_frost", "Plasma de Hielo", VisualCategory.PLASMA, false, ShaderEngine.ICE_PLASMA, false, 0xFF38BDF8, 0xFFE0F2FE, 1.0f, 1.2f, 1.0f, 1.2f),
        GpuVisualPreset("tunnel_hyper", "Túnel Hiperspacio", VisualCategory.TUNNELS, false, ShaderEngine.TUNNEL, true, 0xFFFF8A2B, 0xFF00E5FF, 1.0f, 1.0f, 1.0f, 1.0f),
        GpuVisualPreset("spec_dyn", "Espectro Dinámico", VisualCategory.SPECTRUM, false, ShaderEngine.SPECTRUM, true, 0xFFFF8A2B, 0xFF2EC4B6, 1.0f, 1.0f, 1.0f, 1.0f),
        GpuVisualPreset("aurora_nordic", "Aurora Nórdica", VisualCategory.PLASMA, false, ShaderEngine.AURORA, false, 0xFF10B981, 0xFF38BDF8, 0.9f, 1.0f, 1.0f, 1.0f),
        GpuVisualPreset("vortex_gold", "Vórtice Ámbar", VisualCategory.COSMIC, false, ShaderEngine.VORTEX, false, 0xFFFF8A2B, 0xFFFFD166, 1.0f, 1.0f, 1.0f, 1.0f),
        GpuVisualPreset("pulse_sonar", "Ondas Sonar", VisualCategory.SPECTRUM, false, ShaderEngine.PULSE_RINGS, true, 0xFFFF8A2B, 0xFF38BDF8, 1.0f, 1.0f, 1.0f, 1.0f),
        GpuVisualPreset("synth_miami", "Synthwave Miami", VisualCategory.RETRO, false, ShaderEngine.SYNTHWAVE, false, 0xFFFF4D8D, 0xFF00E5FF, 1.0f, 1.0f, 1.0f, 1.0f),
        GpuVisualPreset("star_warp", "Viaje Estelar", VisualCategory.COSMIC, false, ShaderEngine.STARFIELD, true, 0xFFFF8A2B, 0xFFE2E8F0, 1.0f, 1.0f, 1.0f, 1.0f),
        GpuVisualPreset("fire_amber", "Fuego Espectral", VisualCategory.SPECTRUM, false, ShaderEngine.FIRE_EQ, false, 0xFFFF8A2B, 0xFFFF2A54, 1.0f, 1.0f, 1.0f, 1.0f),
        GpuVisualPreset("mandala_sun", "Mandala Solar", VisualCategory.GEOMETRY, false, ShaderEngine.MANDALA, false, 0xFFFFB703, 0xFFFB8500, 0.9f, 1.0f, 1.0f, 1.0f),

        // --- 50 PRO ---
        GpuVisualPreset("kaleido_milk", "Caleidoscopio MilkDrop", VisualCategory.GEOMETRY, true, ShaderEngine.KALEIDOSCOPE, true, 0xFFFF8A2B, 0xFFA855F7, 1.1f, 1.2f, 1.0f, 1.2f),
        GpuVisualPreset("kaleido_neon", "Caleidoscopio Neón", VisualCategory.GEOMETRY, true, ShaderEngine.KALEIDOSCOPE, false, 0xFF00F5D4, 0xFFFF006E, 1.35f, 1.5f, 1.15f, 1.3f),
        GpuVisualPreset("kaleido_crystal", "Cristal de Hielo", VisualCategory.GEOMETRY, true, ShaderEngine.KALEIDOSCOPE, false, 0xFF60A5FA, 0xFFE0F2FE, 0.75f, 1.6f, 0.9f, 1.0f),
        GpuVisualPreset("kaleido_xmas", "Caleidoscopio Navidad", VisualCategory.GEOMETRY, true, ShaderEngine.KALEIDOSCOPE, false, 0xFFE63946, 0xFF2EC4B6, 0.95f, 1.2f, 1.0f, 1.1f),
        GpuVisualPreset("nebula_cyber", "Nebulosa Cyber", VisualCategory.PLASMA, true, ShaderEngine.NEBULA, false, 0xFF00E5FF, 0xFFD946EF, 1.25f, 1.3f, 1.1f, 1.25f),
        GpuVisualPreset("nebula_blood", "Nebulosa Carmesí", VisualCategory.COSMIC, true, ShaderEngine.NEBULA, false, 0xFFEF4444, 0xFFF59E0B, 1.1f, 1.4f, 0.95f, 1.3f),
        GpuVisualPreset("nebula_emerald", "Nebulosa Esmeralda", VisualCategory.PLASMA, true, ShaderEngine.NEBULA, false, 0xFF10B981, 0xFFA3E635, 0.85f, 1.2f, 1.2f, 1.0f),
        GpuVisualPreset("nebula_violet", "Galaxia Púrpura", VisualCategory.COSMIC, true, ShaderEngine.NEBULA, false, 0xFF8B5CF6, 0xFFEC4899, 1.05f, 1.35f, 1.05f, 1.15f),
        GpuVisualPreset("tunnel_matrix", "Túnel Matrix", VisualCategory.TUNNELS, true, ShaderEngine.TUNNEL, false, 0xFF22C55E, 0xFF86EFAC, 1.4f, 1.4f, 1.0f, 1.3f),
        GpuVisualPreset("tunnel_crimson", "Túnel Reactor", VisualCategory.TUNNELS, true, ShaderEngine.TUNNEL, false, 0xFFFF2A54, 0xFFFF8A2B, 1.55f, 1.3f, 1.1f, 1.4f),
        GpuVisualPreset("tunnel_ice", "Túnel Ártico", VisualCategory.TUNNELS, true, ShaderEngine.TUNNEL, false, 0xFF38BDF8, 0xFFA5F3FC, 0.95f, 1.1f, 0.9f, 1.1f),
        GpuVisualPreset("tunnel_gold", "Túnel Dorado", VisualCategory.TUNNELS, true, ShaderEngine.TUNNEL, false, 0xFFFBBF24, 0xFFFDE68A, 1.2f, 1.25f, 1.0f, 1.2f),
        GpuVisualPreset("spec_cyber", "Espectro Cyber 2077", VisualCategory.SPECTRUM, true, ShaderEngine.SPECTRUM, false, 0xFFFACC15, 0xFF06B6D4, 1.2f, 1.3f, 1.0f, 1.3f),
        GpuVisualPreset("spec_violet", "Espectro Ultravioleta", VisualCategory.SPECTRUM, true, ShaderEngine.SPECTRUM, false, 0xFFA855F7, 0xFF38BDF8, 1.1f, 1.2f, 1.1f, 1.25f),
        GpuVisualPreset("spec_crimson", "Pulso Sangre", VisualCategory.SPECTRUM, true, ShaderEngine.SPECTRUM, false, 0xFFE11D48, 0xFFFB7185, 1.3f, 1.1f, 1.0f, 1.4f),
        GpuVisualPreset("spec_mint", "Espectro Menta", VisualCategory.SPECTRUM, true, ShaderEngine.SPECTRUM, false, 0xFF34D399, 0xFF2DD4BF, 0.9f, 1.15f, 0.95f, 1.1f),
        GpuVisualPreset("aurora_polar", "Aurora Polar", VisualCategory.PLASMA, true, ShaderEngine.AURORA, false, 0xFF38BDF8, 0xFF818CF8, 0.8f, 1.3f, 1.1f, 1.2f),
        GpuVisualPreset("aurora_solar", "Tormenta Solar", VisualCategory.PLASMA, true, ShaderEngine.AURORA, false, 0xFFFF8A2B, 0xFFEF4444, 1.25f, 1.4f, 1.0f, 1.35f),
        GpuVisualPreset("aurora_magic", "Aurora Mágica", VisualCategory.PLASMA, true, ShaderEngine.AURORA, false, 0xFFEC4899, 0xFF22D3EE, 1.05f, 1.2f, 1.05f, 1.2f),
        GpuVisualPreset("vortex_blackhole", "Agujero Negro", VisualCategory.COSMIC, true, ShaderEngine.VORTEX, false, 0xFFFF6B00, 0xFF7C3AED, 1.3f, 1.4f, 1.0f, 1.4f),
        GpuVisualPreset("vortex_aqua", "Remolino Abisal", VisualCategory.COSMIC, true, ShaderEngine.VORTEX, false, 0xFF06B6D4, 0xFF3B82F6, 1.1f, 1.2f, 1.1f, 1.2f),
        GpuVisualPreset("vortex_acid", "Vórtice Ácido", VisualCategory.PLASMA, true, ShaderEngine.VORTEX, false, 0xFFA3E635, 0xFF10B981, 1.5f, 1.5f, 0.95f, 1.35f),
        GpuVisualPreset("pulse_heart", "Pulso Cardíaco", VisualCategory.SPECTRUM, true, ShaderEngine.PULSE_RINGS, false, 0xFFF43F5E, 0xFFFFB26B, 1.2f, 1.1f, 1.0f, 1.45f),
        GpuVisualPreset("pulse_cyber", "Radar Cyber", VisualCategory.TUNNELS, true, ShaderEngine.PULSE_RINGS, false, 0xFF00E5FF, 0xFFA855F7, 1.4f, 1.3f, 1.1f, 1.3f),
        GpuVisualPreset("pulse_golden", "Anillos de Saturno", VisualCategory.COSMIC, true, ShaderEngine.PULSE_RINGS, false, 0xFFFBBF24, 0xFFF59E0B, 0.9f, 1.2f, 0.9f, 1.15f),
        GpuVisualPreset("synth_outrun", "Horizonte Outrun", VisualCategory.RETRO, true, ShaderEngine.SYNTHWAVE, false, 0xFFFF6B2B, 0xFF8B5CF6, 1.2f, 1.1f, 1.0f, 1.25f),
        GpuVisualPreset("synth_tokyo", "Noche Tokio 1984", VisualCategory.RETRO, true, ShaderEngine.SYNTHWAVE, false, 0xFF00F5D4, 0xFFFF006E, 1.45f, 1.3f, 1.1f, 1.35f),
        GpuVisualPreset("synth_amber", "Arcade Retro Ámbar", VisualCategory.RETRO, true, ShaderEngine.SYNTHWAVE, false, 0xFFFF8A2B, 0xFF38BDF8, 1.1f, 1.0f, 0.95f, 1.2f),
        GpuVisualPreset("synth_matrix", "Grid Cibernético", VisualCategory.RETRO, true, ShaderEngine.SYNTHWAVE, false, 0xFF22C55E, 0xFF06B6D4, 1.35f, 1.2f, 1.05f, 1.3f),
        GpuVisualPreset("star_supernova", "Supernova", VisualCategory.COSMIC, true, ShaderEngine.STARFIELD, false, 0xFFFDE047, 0xFFFF6B00, 1.45f, 1.3f, 1.1f, 1.4f),
        GpuVisualPreset("star_cyber", "Hiperespacio Neón", VisualCategory.COSMIC, true, ShaderEngine.STARFIELD, false, 0xFF38BDF8, 0xFFD946EF, 1.6f, 1.4f, 1.0f, 1.35f),
        GpuVisualPreset("star_snow", "Ventisca Estelar", VisualCategory.COSMIC, true, ShaderEngine.STARFIELD, false, 0xFFE0F2FE, 0xFF93C5FD, 0.85f, 1.1f, 1.2f, 1.0f),
        GpuVisualPreset("fire_808", "Infierno 808", VisualCategory.SPECTRUM, true, ShaderEngine.FIRE_EQ, false, 0xFFFF3B30, 0xFFFFCC00, 1.4f, 1.4f, 1.0f, 1.45f),
        GpuVisualPreset("fire_blue", "Fuego Azul", VisualCategory.SPECTRUM, true, ShaderEngine.FIRE_EQ, false, 0xFF00E5FF, 0xFF3B82F6, 1.25f, 1.3f, 1.0f, 1.3f),
        GpuVisualPreset("fire_toxic", "Llama Tóxica", VisualCategory.PLASMA, true, ShaderEngine.FIRE_EQ, false, 0xFF84CC16, 0xFF10B981, 1.3f, 1.35f, 1.05f, 1.3f),
        GpuVisualPreset("fire_plasma", "Plasma Violeta", VisualCategory.PLASMA, true, ShaderEngine.FIRE_EQ, false, 0xFFC084FC, 0xFFEC4899, 1.15f, 1.25f, 1.0f, 1.25f),
        GpuVisualPreset("mandala_sacred", "Geometría Sagrada", VisualCategory.GEOMETRY, true, ShaderEngine.MANDALA, false, 0xFF38BDF8, 0xFFA855F7, 1.0f, 1.4f, 1.0f, 1.25f),
        GpuVisualPreset("mandala_lotus", "Loto Cibernético", VisualCategory.GEOMETRY, true, ShaderEngine.MANDALA, false, 0xFFF472B6, 0xFF2DD4BF, 1.2f, 1.6f, 1.1f, 1.3f),
        GpuVisualPreset("mandala_cathedral", "Catedral Fractal", VisualCategory.GEOMETRY, true, ShaderEngine.MANDALA, false, 0xFFFF8A2B, 0xFFEF4444, 0.85f, 1.8f, 0.95f, 1.2f),
        GpuVisualPreset("mandala_dyn", "Mandala Dinámico", VisualCategory.GEOMETRY, true, ShaderEngine.MANDALA, true, 0xFFFF8A2B, 0xFF38BDF8, 1.1f, 1.3f, 1.05f, 1.25f),
        GpuVisualPreset("liquid_ocean", "Océano Bioluminiscente", VisualCategory.PLASMA, true, ShaderEngine.LIQUID_WAVES, false, 0xFF06B6D4, 0xFF3B82F6, 1.0f, 1.2f, 1.0f, 1.25f),
        GpuVisualPreset("liquid_lava", "Lava Fluida", VisualCategory.PLASMA, true, ShaderEngine.LIQUID_WAVES, false, 0xFFFF5722, 0xFFFFC107, 0.9f, 1.35f, 1.1f, 1.3f),
        GpuVisualPreset("liquid_mercury", "Mercurio Cromado", VisualCategory.PLASMA, true, ShaderEngine.LIQUID_WAVES, false, 0xFFE2E8F0, 0xFF64748B, 1.15f, 1.4f, 0.95f, 1.2f),
        GpuVisualPreset("liquid_neon", "Onda Neón Líquida", VisualCategory.PLASMA, true, ShaderEngine.LIQUID_WAVES, false, 0xFFD946EF, 0xFF00E5FF, 1.3f, 1.3f, 1.05f, 1.35f),
        GpuVisualPreset("liquid_xmas", "Navidad Mágica", VisualCategory.PLASMA, true, ShaderEngine.LIQUID_WAVES, false, 0xFFE63946, 0xFF2EC4B6, 0.95f, 1.15f, 1.0f, 1.2f),
        GpuVisualPreset("tunnel_disco", "Disco 1984", VisualCategory.RETRO, true, ShaderEngine.TUNNEL, false, 0xFFEC4899, 0xFFFACC15, 1.4f, 1.5f, 1.0f, 1.35f),
        GpuVisualPreset("nebula_neutron", "Estrella de Neutrones", VisualCategory.COSMIC, true, ShaderEngine.NEBULA, true, 0xFF38BDF8, 0xFFFFFFFF, 1.6f, 1.5f, 1.2f, 1.5f),
        GpuVisualPreset("vortex_storm", "Tormenta Eléctrica", VisualCategory.COSMIC, true, ShaderEngine.VORTEX, false, 0xFF60A5FA, 0xFFE0F2FE, 1.7f, 1.6f, 1.0f, 1.45f),
        GpuVisualPreset("pulse_xmas", "Luces Navideñas", VisualCategory.GEOMETRY, true, ShaderEngine.PULSE_RINGS, false, 0xFFE63946, 0xFFFFD166, 1.1f, 1.2f, 1.0f, 1.25f),
        GpuVisualPreset("spec_acid", "Espectro Acid", VisualCategory.SPECTRUM, true, ShaderEngine.SPECTRUM, false, 0xFFA3E635, 0xFF00E5FF, 1.4f, 1.4f, 1.1f, 1.35f),
        GpuVisualPreset("aurora_jade", "Jade Místico", VisualCategory.PLASMA, true, ShaderEngine.AURORA, false, 0xFF059669, 0xFF6EE7B7, 0.75f, 1.2f, 1.0f, 1.1f),
        GpuVisualPreset("kaleido_fire", "Fénix Fractal", VisualCategory.GEOMETRY, true, ShaderEngine.KALEIDOSCOPE, false, 0xFFFF5722, 0xFFFFD166, 1.3f, 1.45f, 1.05f, 1.35f),
        GpuVisualPreset("star_gold", "Polvo de Oro", VisualCategory.COSMIC, true, ShaderEngine.STARFIELD, false, 0xFFFBBF24, 0xFFFFFBEB, 0.9f, 1.2f, 1.05f, 1.15f),
        GpuVisualPreset("mandala_cyber", "Radar Cuántico", VisualCategory.GEOMETRY, true, ShaderEngine.MANDALA, false, 0xFF00E5FF, 0xFF22C55E, 1.35f, 1.5f, 1.0f, 1.3f),
        GpuVisualPreset("light_ribbons_neon", "Cintas Neón", VisualCategory.SPECTRUM, true, ShaderEngine.LIGHT_RIBBONS, true, 0xFFFF8A2B, 0xFF00F5D4, 1.25f, 1.4f, 1.05f, 1.4f),
        GpuVisualPreset("ice_plasma_quantum", "Glaciar Cuántico", VisualCategory.PLASMA, true, ShaderEngine.ICE_PLASMA, false, 0xFF60A5FA, 0xFFA855F7, 1.15f, 1.4f, 1.05f, 1.3f),
        GpuVisualPreset("atomic_orbits_cyan", "Órbitas Atómicas", VisualCategory.GEOMETRY, true, ShaderEngine.ATOMIC_ORBITS, false, 0xFF00E5FF, 0xFFEC4899, 1.15f, 1.3f, 1.0f, 1.35f),
        GpuVisualPreset("atomic_orbits_solar", "Núcleo Solar", VisualCategory.COSMIC, true, ShaderEngine.ATOMIC_ORBITS, false, 0xFFFF8A2B, 0xFFFDE047, 1.3f, 1.4f, 1.05f, 1.4f),
        GpuVisualPreset("gravity_water_abyss", "Agua Gravitacional", VisualCategory.COSMIC, true, ShaderEngine.GRAVITY_WATER, false, 0xFF38BDF8, 0xFF1E3A8A, 1.05f, 1.2f, 1.0f, 1.3f),
        GpuVisualPreset("gravity_water_horizon", "Horizonte de Eventos", VisualCategory.TUNNELS, true, ShaderEngine.GRAVITY_WATER, true, 0xFFFF8A2B, 0xFF7C3AED, 1.2f, 1.35f, 1.05f, 1.4f)
    )
}

@Composable
fun OpenGLMusicVisualizer(
    preset: GpuVisualPreset,
    accentColor: Color,
    isPlaying: Boolean,
    showPcmWave: Boolean = true,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val renderer = remember { VisualizerGLRenderer() }
    val glViewRef = remember { arrayOfNulls<GLSurfaceView>(1) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glViewRef[0]?.onResume()
                Lifecycle.Event.ON_PAUSE -> glViewRef[0]?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glViewRef[0]?.onPause()
            glViewRef[0]?.visibility = android.view.View.GONE
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            val cA = if (preset.useArtworkColor) accentColor else Color(preset.colorA)
            val cB = Color(preset.colorB)
            renderer.setPreset(preset, cA, cB)
            renderer.setPlaying(isPlaying)
            renderer.setShowPcmWave(showPcmWave)
            GLSurfaceView(context).apply {
                holder.setFormat(android.graphics.PixelFormat.OPAQUE)
                setEGLContextClientVersion(2)
                preserveEGLContextOnPause = true
                setRenderer(renderer)
                renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                glViewRef[0] = this
            }
        },
        update = { view ->
            view.visibility = android.view.View.VISIBLE
            val cA = if (preset.useArtworkColor) accentColor else Color(preset.colorA)
            val cB = Color(preset.colorB)
            renderer.setPreset(preset, cA, cB)
            renderer.setPlaying(isPlaying)
            renderer.setShowPcmWave(showPcmWave)
        }
    )
}

private class VisualizerGLRenderer : GLSurfaceView.Renderer {

    @Volatile
    private var currentPreset: GpuVisualPreset = VisualPresetsCatalog.all.first()

    @Volatile
    private var colorAR: Float = 1f

    @Volatile
    private var colorAG: Float = 0.54f

    @Volatile
    private var colorAB: Float = 0.17f

    @Volatile
    private var colorBR: Float = 0.22f

    @Volatile
    private var colorBG: Float = 0.74f

    @Volatile
    private var colorBB: Float = 0.97f

    @Volatile
    private var playing: Boolean = false

    @Volatile
    private var showPcmWave: Boolean = true

    private val programs = mutableMapOf<ShaderEngine, Int>()
    private var quadBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(8 * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
            position(0)
        }

    private var width = 1
    private var height = 1
    private var lastFrameNs = System.nanoTime()
    private var animTime = 0f

    private var smoothBass = 0f
    private var avgBass = 0f
    private var smoothMid = 0f
    private var smoothTreble = 0f
    private val smoothBands = FloatArray(16)
    private val motor = MotorFeedback()
    private var lastDrawnPresetId: String? = null
    private var presetTransitionTimer = 0f

    fun setPreset(preset: GpuVisualPreset, cA: Color, cB: Color) {
        currentPreset = preset
        colorAR = cA.red
        colorAG = cA.green
        colorAB = cA.blue
        colorBR = cB.red
        colorBG = cB.green
        colorBB = cB.blue
    }

    fun setPlaying(isPlaying: Boolean) {
        playing = isPlaying
    }

    fun setShowPcmWave(enabled: Boolean) {
        showPcmWave = enabled
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.035f, 0.035f, 0.043f, 1f)
        lastFrameNs = System.nanoTime()

        programs.clear()
        motor.crear()
        getOrCompileProgram(currentPreset.engine)
    }

    private fun fragmentSourceFor(engine: ShaderEngine): String = when (engine) {
        ShaderEngine.NEBULA -> FRAGMENT_NEBULA
        ShaderEngine.TUNNEL -> FRAGMENT_TUNNEL
        ShaderEngine.SPECTRUM -> FRAGMENT_SPECTRUM
        ShaderEngine.KALEIDOSCOPE -> FRAGMENT_KALEIDOSCOPE
        ShaderEngine.AURORA -> FRAGMENT_AURORA
        ShaderEngine.VORTEX -> FRAGMENT_VORTEX
        ShaderEngine.PULSE_RINGS -> FRAGMENT_PULSE_RINGS
        ShaderEngine.SYNTHWAVE -> FRAGMENT_SYNTHWAVE
        ShaderEngine.STARFIELD -> FRAGMENT_STARFIELD
        ShaderEngine.FIRE_EQ -> FRAGMENT_FIRE_EQ
        ShaderEngine.MANDALA -> FRAGMENT_MANDALA
        ShaderEngine.LIQUID_WAVES -> FRAGMENT_LIQUID_WAVES
        ShaderEngine.LIGHT_RIBBONS -> FRAGMENT_LIGHT_RIBBONS
        ShaderEngine.ICE_PLASMA -> FRAGMENT_ICE_PLASMA
        ShaderEngine.ATOMIC_ORBITS -> FRAGMENT_ATOMIC_ORBITS
        ShaderEngine.GRAVITY_WATER -> FRAGMENT_GRAVITY_WATER
    }

    private fun getOrCompileProgram(engine: ShaderEngine): Int {
        programs[engine]?.let { return it }
        compileProgram(engine, fragmentSourceFor(engine))
        programs[engine]?.let { return it }
        if (engine != ShaderEngine.NEBULA) {
            programs[ShaderEngine.NEBULA]?.let { return it }
            compileProgram(ShaderEngine.NEBULA, FRAGMENT_NEBULA)
            programs[ShaderEngine.NEBULA]?.let { return it }
        }
        return 0
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        this.width = width.coerceAtLeast(1)
        this.height = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, this.width, this.height)
        motor.redimensionar(this.width, this.height)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        val nowNs = System.nanoTime()
        val dt = ((nowNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNs = nowNs

        val preset = currentPreset
        val react = preset.reactivity
        val data = AudioVisualizerBus.data.value
        val targetBass = if (playing) (data.bass * react).coerceIn(0f, 1.4f) else 0f
        val targetMid = if (playing) (data.mid * react).coerceIn(0f, 1.4f) else 0f
        val targetTreble = if (playing) (data.treble * react).coerceIn(0f, 1.4f) else 0f

        val attack = (dt * 20f).coerceAtMost(1f)
        val decay = (dt * 5f).coerceAtMost(1f)

        smoothBass += (targetBass - smoothBass) * if (targetBass > smoothBass) attack else decay
        avgBass += (smoothBass - avgBass) * (dt * 2.2f).coerceAtMost(1f)
        val beatPunch = ((smoothBass - avgBass) * 2.4f).coerceIn(0f, 1.2f)
        if (!smoothBass.isFinite()) smoothBass = 0f
        if (!smoothMid.isFinite()) smoothMid = 0f
        if (!smoothTreble.isFinite()) smoothTreble = 0f
        smoothMid += (targetMid - smoothMid) * if (targetMid > smoothMid) attack else decay
        smoothTreble += (targetTreble - smoothTreble) * if (targetTreble > smoothTreble) attack else decay

        for (i in 0 until 16) {
            val b0 = data.bands.getOrElse(i * 2) { 0f }
            val b1 = data.bands.getOrElse(i * 2 + 1) { 0f }
            val target = if (playing) ((b0 + b1) * 0.5f * react).coerceIn(0f, 1.4f) else 0f
            val cur = smoothBands[i]
            smoothBands[i] = cur + (target - cur) * if (target > cur) attack else decay
        }

        animTime += dt * preset.speed * (if (playing) 0.85f + smoothBass * 1.25f else 0.25f)

        val program = getOrCompileProgram(preset.engine).takeIf { it != 0 } ?: return
        if (preset.id != lastDrawnPresetId) {
            if (lastDrawnPresetId != null) {
                presetTransitionTimer = 0.8f
            }
            lastDrawnPresetId = preset.id
        }
        if (presetTransitionTimer > 0f) {
            presetTransitionTimer = (presetTransitionTimer - dt).coerceAtLeast(0f)
        }
        motor.iniciarEscena()
        GLES20.glUseProgram(program)

        val posHandle = GLES20.glGetAttribLocation(program, "a_position")
        if (posHandle >= 0) {
            quadBuffer.position(0)
            GLES20.glEnableVertexAttribArray(posHandle)
            GLES20.glVertexAttribPointer(posHandle, 2, GLES20.GL_FLOAT, false, 0, quadBuffer)
        }

        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "u_time"), animTime)
        GLES20.glUniform2f(
            GLES20.glGetUniformLocation(program, "u_resolution"),
            motor.renderWidth.toFloat(),
            motor.renderHeight.toFloat()
        )
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "u_bass"), smoothBass)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "u_mid"), smoothMid)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "u_treble"), smoothTreble)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(program, "u_colorA"), colorAR, colorAG, colorAB)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(program, "u_colorB"), colorBR, colorBG, colorBB)
        GLES20.glUniform4f(
            GLES20.glGetUniformLocation(program, "u_params"),
            preset.speed,
            preset.complexity,
            preset.scale,
            preset.reactivity
        )
        val bandsLoc = GLES20.glGetUniformLocation(program, "u_bands")
        if (bandsLoc >= 0) {
            GLES20.glUniform1fv(bandsLoc, 16, smoothBands, 0)
        }

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        if (posHandle >= 0) {
            GLES20.glDisableVertexAttribArray(posHandle)
        }
        val waveStyle = if (!showPcmWave) {
            FeedbackWaveStyle.NONE
        } else {
            when (preset.category) {
                VisualCategory.SPECTRUM, VisualCategory.RETRO -> FeedbackWaveStyle.HORIZONTAL
                else -> FeedbackWaveStyle.CIRCULAR
            }
        }
        motor.componer(
            tiempo = animTime,
            bajo = (smoothBass * 0.45f + beatPunch * 0.85f).coerceIn(0f, 1.4f),
            medio = smoothMid,
            vertices = quadBuffer,
            waveform = data.waveform,
            colorR = colorAR,
            colorG = colorAG,
            colorB = colorAB,
            isPlaying = playing,
            transitionBoost = (presetTransitionTimer / 0.8f).coerceIn(0f, 1f),
            waveStyle = waveStyle
        )
    }

    private fun compileProgram(engine: ShaderEngine, fragmentSrc: String) {
        try {
            val vs = loadShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
            val fs = loadShader(GLES20.GL_FRAGMENT_SHADER, fragmentSrc)
            if (vs == 0 || fs == 0) return

            val program = GLES20.glCreateProgram()
            GLES20.glAttachShader(program, vs)
            GLES20.glAttachShader(program, fs)
            GLES20.glLinkProgram(program)

            val linkStatus = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
            if (linkStatus[0] == GLES20.GL_TRUE) {
                programs[engine] = program
            } else {
                GLES20.glDeleteProgram(program)
            }
            GLES20.glDeleteShader(vs)
            GLES20.glDeleteShader(fs)
        } catch (_: Throwable) {
        }
    }

    private fun loadShader(type: Int, code: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, code)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            GLES20.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec2 a_position;
            void main() {
                gl_Position = vec4(a_position, 0.0, 1.0);
            }
        """

        private const val FRAGMENT_NEBULA = """
            precision mediump float;
            uniform float u_time;
            uniform vec2 u_resolution;
            uniform float u_bass;
            uniform float u_mid;
            uniform float u_treble;
            uniform vec3 u_colorA;
            uniform vec3 u_colorB;
            uniform vec4 u_params;
            uniform float u_bands[16];

            void main() {
                vec2 uv = (gl_FragCoord.xy - 0.5 * u_resolution.xy) / min(u_resolution.x, u_resolution.y);
                float r = length(uv);
                float a = atan(uv.y, uv.x);

                vec2 p = uv * (2.2 * u_params.z - u_bass * 0.45);
                for (int i = 1; i < 5; i++) {
                    float fi = float(i);
                    p.x += 0.35 / fi * sin(fi * p.y * u_params.y + u_time * 0.7 + u_mid * 2.0) + 0.1 * cos(a * 3.0 + u_time);
                    p.y += 0.35 / fi * cos(fi * p.x * u_params.y - u_time * 0.6 + u_treble * 2.0);
                }

                float plasma = 0.5 + 0.5 * sin(p.x + p.y + u_time * 0.5);
                float ring = 1.0 - smoothstep(0.0, 0.06, abs(r - (0.38 + u_bass * 0.22 + 0.05 * sin(a * 6.0 + u_time * 2.0))));

                vec3 col = mix(vec3(0.035, 0.035, 0.045), u_colorA, pow(max(plasma, 0.0001), 2.1) * (0.60 + u_bass * 0.55));
                col += u_colorB * pow(max(1.0 - plasma, 0.0001), 2.8) * (0.35 + u_mid * 0.5);
                col += mix(u_colorA, u_colorB, 0.5) * ring * (0.45 + u_bass * 0.85);

                gl_FragColor = vec4(clamp(col * (1.0 - smoothstep(0.15, 1.35, r)), 0.0, 1.0), 1.0);
            }
        """

        private const val FRAGMENT_TUNNEL = """
            precision mediump float;
            uniform float u_time;
            uniform vec2 u_resolution;
            uniform float u_bass;
            uniform float u_mid;
            uniform float u_treble;
            uniform vec3 u_colorA;
            uniform vec3 u_colorB;
            uniform vec4 u_params;
            uniform float u_bands[16];

            void main() {
                vec2 uv = (gl_FragCoord.xy - 0.5 * u_resolution.xy) / min(u_resolution.x, u_resolution.y);
                float r = max(length(uv), 0.02);
                float a = atan(uv.y, uv.x);

                float invR = (0.55 * u_params.z) / r + u_time * 1.1;
                float sector = mod(floor((a + 3.14159) / 6.28318 * 16.0), 16.0);
                float bandEnergy = 0.0;
                for (int i = 0; i < 16; i++) {
                    if (abs(sector - float(i)) < 0.5) {
                        bandEnergy = u_bands[i];
                    }
                }

                float rings = sin(invR * 7.0 * u_params.y - u_bass * 4.0) * 0.5 + 0.5;
                float spokes = cos(a * 8.0 * u_params.y + u_time * 0.9) * 0.5 + 0.5;
                float glow = pow(max(rings * (0.4 + 0.6 * spokes), 0.0001), 2.4) + bandEnergy * (1.0 - smoothstep(0.12, 0.65, r)) * 0.9;

                vec3 col = mix(u_colorA, u_colorB, 0.3 + 0.5 * u_treble);
                vec3 finalCol = vec3(0.035, 0.035, 0.045) + col * glow * (0.55 + u_bass * 0.85);
                gl_FragColor = vec4(finalCol * smoothstep(0.02, 0.25, r), 1.0);
            }
        """

        private const val FRAGMENT_SPECTRUM = """
            precision mediump float;
            uniform float u_time;
            uniform vec2 u_resolution;
            uniform float u_bass;
            uniform float u_mid;
            uniform float u_treble;
            uniform vec3 u_colorA;
            uniform vec3 u_colorB;
            uniform vec4 u_params;
            uniform float u_bands[16];

            void main() {
                vec2 uv = gl_FragCoord.xy / u_resolution.xy;
                vec2 centered = uv * 2.0 - 1.0;
                centered.x *= u_resolution.x / u_resolution.y;

                float idxF = clamp(uv.x * 15.0, 0.0, 15.0);
                float bandVal = 0.0;
                for (int i = 0; i < 16; i++) {
                    float w = max(0.0, 1.0 - abs(idxF - float(i)));
                    bandVal += u_bands[i] * w;
                }

                float wave1 = sin(centered.x * 3.5 * u_params.y + u_time * 2.2) * (0.12 + u_bass * 0.35);
                float wave2 = cos(centered.x * 6.0 * u_params.y - u_time * 3.1) * (0.06 + u_mid * 0.22);
                float lineGlow = 0.025 / (abs(centered.y - (wave1 + wave2)) + 0.018);

                float spectrumField = 1.0 - smoothstep(0.0, max(bandVal * 0.78 * u_params.z + 0.04, 0.001), abs(centered.y));
                vec3 col = vec3(0.035, 0.035, 0.045);
                col += mix(u_colorA, u_colorB, uv.x) * spectrumField * (0.45 + u_bass * 0.55);
                col += mix(u_colorA, u_colorB, 0.6) * lineGlow * 0.38;

                gl_FragColor = vec4(col, 1.0);
            }
        """

        private const val FRAGMENT_KALEIDOSCOPE = """
            precision mediump float;
            uniform float u_time;
            uniform vec2 u_resolution;
            uniform float u_bass;
            uniform float u_mid;
            uniform float u_treble;
            uniform vec3 u_colorA;
            uniform vec3 u_colorB;
            uniform vec4 u_params;
            uniform float u_bands[16];

            void main() {
                vec2 uv = (gl_FragCoord.xy - 0.5 * u_resolution.xy) / min(u_resolution.x, u_resolution.y);
                float r = length(uv);
                float a = atan(uv.y, uv.x) + u_time * 0.25;

                float seg = 3.14159 / (4.0 * u_params.y);
                a = abs(mod(a, seg * 2.0) - seg);
                vec2 p = vec2(cos(a), sin(a)) * r * (2.6 * u_params.z - u_bass * 0.6);

                float pat = sin(p.x * 5.0 + u_time) * cos(p.y * 5.0 - u_time * 0.8);
                float pat2 = sin((p.x + p.y) * 7.0 - u_mid * 4.0);
                float energy = smoothstep(0.0, 0.9, abs(pat + pat2 * 0.6));

                vec3 grad = mix(u_colorA, u_colorB, 0.5 + 0.5 * sin(r * 4.0 - u_time));
                vec3 col = mix(vec3(0.035, 0.035, 0.045), grad, energy * (0.45 + u_bass * 0.7));
                gl_FragColor = vec4(clamp(col * (1.0 - smoothstep(0.1, 1.3, r)), 0.0, 1.0), 1.0);
            }
        """

        private const val FRAGMENT_AURORA = """
            precision mediump float;
            uniform float u_time;
            uniform vec2 u_resolution;
            uniform float u_bass;
            uniform float u_mid;
            uniform float u_treble;
            uniform vec3 u_colorA;
            uniform vec3 u_colorB;
            uniform vec4 u_params;
            uniform float u_bands[16];

            void main() {
                vec2 uv = gl_FragCoord.xy / u_resolution.xy;
                float idxF = clamp(uv.x * 15.0, 0.0, 15.0);
                float bandVal = 0.0;
                for (int i = 0; i < 16; i++) {
                    float w = max(0.0, 1.0 - abs(idxF - float(i)));
                    bandVal += u_bands[i] * w;
                }

                float curtain = sin(uv.x * 8.0 * u_params.y + u_time * 0.8 + sin(uv.y * 3.0 - u_time * 0.5));
                float ribbon = exp(-abs(uv.y - (0.5 + 0.22 * curtain + (bandVal - 0.3) * 0.35)) * (5.5 - u_bass * 2.5));
                float shimmer = 0.5 + 0.5 * sin(uv.x * 24.0 - u_time * 2.2);

                vec3 col = vec3(0.035, 0.035, 0.045);
                col += mix(u_colorA, u_colorB, shimmer) * ribbon * (0.65 + u_mid * 0.8 + u_treble * 0.5);
                gl_FragColor = vec4(col, 1.0);
            }
        """

        private const val FRAGMENT_VORTEX = """
            precision mediump float;
            uniform float u_time;
            uniform vec2 u_resolution;
            uniform float u_bass;
            uniform float u_mid;
            uniform float u_treble;
            uniform vec3 u_colorA;
            uniform vec3 u_colorB;
            uniform vec4 u_params;
            uniform float u_bands[16];

            void main() {
                vec2 uv = (gl_FragCoord.xy - 0.5 * u_resolution.xy) / min(u_resolution.x, u_resolution.y);
                float r = max(length(uv), 0.015);
                float a = atan(uv.y, uv.x);

                float swirl = a + (2.5 * u_params.z) / (r + 0.25) - u_time * (1.4 + u_bass * 1.2);
                float arm = pow(max(0.5 + 0.5 * sin(swirl * 4.0 * u_params.y), 0.0001), 2.8);
                float core = (1.0 - smoothstep(0.0, 0.35, r)) * (0.4 + u_bass * 0.9);

                vec3 col = vec3(0.035, 0.035, 0.045);
                col += u_colorA * arm * (1.0 - smoothstep(0.08, 1.2, r)) * (0.55 + u_mid * 0.75);
                col += mix(u_colorA, u_colorB, 0.65) * core;
                gl_FragColor = vec4(col, 1.0);
            }
        """

        private const val FRAGMENT_PULSE_RINGS = """
            precision mediump float;
            uniform float u_time;
            uniform vec2 u_resolution;
            uniform float u_bass;
            uniform float u_mid;
            uniform float u_treble;
            uniform vec3 u_colorA;
            uniform vec3 u_colorB;
            uniform vec4 u_params;
            uniform float u_bands[16];

            void main() {
                vec2 uv = (gl_FragCoord.xy - 0.5 * u_resolution.xy) / min(u_resolution.x, u_resolution.y);
                float r = length(uv);
                float a = atan(uv.y, uv.x);

                float ringAccum = 0.0;
                for (int i = 0; i < 6; i++) {
                    float fi = float(i);
                    float radius = mod(fi * 0.22 + u_time * (0.38 + u_bass * 0.25), 1.32);
                    float thickness = 0.014 + u_bands[i * 2] * 0.032;
                    float wave = 1.0 - smoothstep(0.0, max(thickness, 0.001), abs(r - radius + 0.02 * sin(a * 6.0 * u_params.y + u_time * 2.0)));
                    ringAccum += wave * (1.0 - radius / 1.32);
                }

                vec3 col = vec3(0.035, 0.035, 0.045) + u_colorA * ringAccum * (0.7 + u_bass * 0.9);
                col += u_colorB * ringAccum * (0.2 + u_treble * 0.5);
                gl_FragColor = vec4(col, 1.0);
            }
        """

        private const val FRAGMENT_SYNTHWAVE = """
            precision mediump float;
            uniform float u_time;
            uniform vec2 u_resolution;
            uniform float u_bass;
            uniform float u_mid;
            uniform float u_treble;
            uniform vec3 u_colorA;
            uniform vec3 u_colorB;
            uniform vec4 u_params;
            uniform float u_bands[16];

            void main() {
                vec2 p = (gl_FragCoord.xy - 0.5 * u_resolution.xy) / min(u_resolution.x, u_resolution.y);
                vec3 col = vec3(0.035, 0.035, 0.055);

                float sunR = 0.28 * u_params.z + u_bass * 0.06;
                float sun = 1.0 - smoothstep(sunR - 0.01, sunR + 0.01, length(p - vec2(0.0, 0.14)));
                float stripes = step(0.15, fract(p.y * 18.0 - u_time * 0.6));
                if (p.y > 0.0) {
                    col += u_colorA * sun * (p.y > 0.14 ? 1.0 : stripes);
                } else {
                    float z = -0.35 / min(p.y, -0.01);
                    float x = p.x * z;
                    float gx = 1.0 - smoothstep(0.0, 0.06, abs(fract(x * 0.8 * u_params.y) - 0.5));
                    float gz = 1.0 - smoothstep(0.0, 0.08, abs(fract(z * 0.8 * u_params.y - u_time * 2.2) - 0.5));
                    float grid = max(gx, gz) * exp(-z * 0.14);
                    col += mix(u_colorA, u_colorB, 0.5) * grid * (0.65 + u_bass * 0.85);
                }

                float horizonGlow = exp(-abs(p.y) * 14.0) * (0.4 + u_mid * 0.8);
                col += u_colorA * horizonGlow;
                gl_FragColor = vec4(col, 1.0);
            }
        """

        private const val FRAGMENT_STARFIELD = """
            precision mediump float;
            uniform float u_time;
            uniform vec2 u_resolution;
            uniform float u_bass;
            uniform float u_mid;
            uniform float u_treble;
            uniform vec3 u_colorA;
            uniform vec3 u_colorB;
            uniform vec4 u_params;
            uniform float u_bands[16];

            float hash(vec2 p) {
                return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
            }

            void main() {
                vec2 uv = (gl_FragCoord.xy - 0.5 * u_resolution.xy) / min(u_resolution.x, u_resolution.y);
                vec3 col = vec3(0.03, 0.03, 0.045);

                for (int i = 0; i < 4; i++) {
                    float fi = float(i);
                    float depth = fract(fi * 0.25 + u_time * (0.28 + u_bass * 0.35));
                    float scale = mix(14.0 * u_params.z, 1.2, depth);
                    vec2 gv = fract(uv * scale) - 0.5;
                    vec2 id = floor(uv * scale);
                    float rnd = hash(id + fi * 19.3);
                    vec2 offset = vec2(rnd - 0.5, fract(rnd * 37.0) - 0.5) * 0.65;
                    float d = length(gv - offset);
                    float star = (1.0 - smoothstep(0.0, 0.09 + u_treble * 0.05, d)) * smoothstep(0.0, 0.25, depth) * (1.0 - smoothstep(0.7, 1.0, depth));
                    vec3 starCol = mix(u_colorB, u_colorA, fract(rnd * 13.0));
                    col += starCol * star * (0.8 + u_bass * 0.9);
                }

                gl_FragColor = vec4(col, 1.0);
            }
        """

        private const val FRAGMENT_FIRE_EQ = """
            precision mediump float;
            uniform float u_time;
            uniform vec2 u_resolution;
            uniform float u_bass;
            uniform float u_mid;
            uniform float u_treble;
            uniform vec3 u_colorA;
            uniform vec3 u_colorB;
            uniform vec4 u_params;
            uniform float u_bands[16];

            void main() {
                vec2 uv = gl_FragCoord.xy / u_resolution.xy;
                float idxF = clamp(uv.x * 15.0, 0.0, 15.0);
                float bandVal = 0.0;
                for (int i = 0; i < 16; i++) {
                    float w = max(0.0, 1.0 - abs(idxF - float(i)));
                    bandVal += u_bands[i] * w;
                }

                float turb = sin(uv.x * 16.0 * u_params.y + u_time * 3.5) * 0.05 + cos(uv.y * 12.0 - u_time * 5.0) * 0.05;
                float flameH = 0.16 + bandVal * 0.72 * u_params.z + u_bass * 0.14 + turb;
                float intensity = 1.0 - smoothstep(0.0, max(flameH, 0.001), uv.y);

                vec3 col = vec3(0.035, 0.035, 0.045);
                col += mix(u_colorB, u_colorA, intensity) * intensity * 1.1;
                gl_FragColor = vec4(col, 1.0);
            }
        """

        private const val FRAGMENT_MANDALA = """
            precision mediump float;
            uniform float u_time;
            uniform vec2 u_resolution;
            uniform float u_bass;
            uniform float u_mid;
            uniform float u_treble;
            uniform vec3 u_colorA;
            uniform vec3 u_colorB;
            uniform vec4 u_params;
            uniform float u_bands[16];

            void main() {
                vec2 uv = (gl_FragCoord.xy - 0.5 * u_resolution.xy) / min(u_resolution.x, u_resolution.y);
                float r = length(uv) * u_params.z;
                float a = atan(uv.y, uv.x);

                float petals = 6.0 * u_params.y;
                float ring1 = sin(r * 16.0 - u_time * 2.0 + sin(a * petals + u_time)) * 0.5 + 0.5;
                float ring2 = cos(r * 10.0 + u_time * 1.5 - cos(a * petals * 2.0 - u_time)) * 0.5 + 0.5;
                float geo = pow(max(ring1 * ring2, 0.0001), 1.8) * (1.0 - smoothstep(0.05, 1.2, r));

                vec3 col = vec3(0.035, 0.035, 0.045);
                col += mix(u_colorA, u_colorB, ring1) * geo * (0.65 + u_bass * 0.9 + u_mid * 0.4);
                gl_FragColor = vec4(col, 1.0);
            }
        """

        private const val FRAGMENT_LIQUID_WAVES = """
            precision mediump float;
            uniform float u_time;
            uniform vec2 u_resolution;
            uniform float u_bass;
            uniform float u_mid;
            uniform float u_treble;
            uniform vec3 u_colorA;
            uniform vec3 u_colorB;
            uniform vec4 u_params;
            uniform float u_bands[16];

            void main() {
                vec2 uv = (gl_FragCoord.xy - 0.5 * u_resolution.xy) / min(u_resolution.x, u_resolution.y);
                vec2 p = uv * 2.8 * u_params.z;
                float v = 0.0;
                for (int i = 1; i < 5; i++) {
                    float fi = float(i);
                    v += sin(p.x * fi * u_params.y + u_time + u_bass * 2.0 * sin(p.y * fi + u_time * 0.7));
                    p = vec2(p.y - p.x * 0.4, p.x + p.y * 0.4);
                }
                float f = 0.5 + 0.5 * sin(v * 0.7 + u_mid * 2.5);
                vec3 col = vec3(0.035, 0.035, 0.045);
                col += mix(u_colorA, u_colorB, f) * pow(max(f, 0.0001), 1.6) * (0.55 + u_bass * 0.75);
                gl_FragColor = vec4(col, 1.0);
            }
        """

        private const val FRAGMENT_LIGHT_RIBBONS = """
            precision mediump float;
            uniform float u_time;
            uniform vec2 u_resolution;
            uniform float u_bass;
            uniform float u_mid;
            uniform float u_treble;
            uniform vec3 u_colorA;
            uniform vec3 u_colorB;
            uniform vec4 u_params;
            uniform float u_bands[16];

            void main() {
                vec2 uv = (gl_FragCoord.xy - 0.5 * u_resolution.xy) / min(u_resolution.x, u_resolution.y);
                vec3 col = vec3(0.03, 0.03, 0.045);

                for (int i = 0; i < 6; i++) {
                    float fi = float(i);
                    float phase = u_time * (0.9 + fi * 0.14) + fi * 1.1;
                    float band = mix(u_bass, u_treble, fi / 5.0) * 0.7 + u_mid * 0.3;
                    float amp = 0.14 + band * 0.34 + u_bass * 0.12;
                    float y = sin(uv.x * (2.6 + fi * 0.45 * u_params.y) + phase) * amp
                            + cos(uv.x * 5.0 - phase * 1.3) * (0.04 + u_treble * 0.06);
                    float d = abs(uv.y - y * 0.85);
                    float glow = (0.014 + u_mid * 0.015) / (d + 0.008);
                    vec3 c = mix(u_colorA, u_colorB, fi / 5.0);
                    col += c * glow * 0.22;
                }

                gl_FragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
            }
        """

        private const val FRAGMENT_ICE_PLASMA = """
            precision mediump float;
            uniform float u_time;
            uniform vec2 u_resolution;
            uniform float u_bass;
            uniform float u_mid;
            uniform float u_treble;
            uniform vec3 u_colorA;
            uniform vec3 u_colorB;
            uniform vec4 u_params;
            uniform float u_bands[16];

            void main() {
                vec2 uv = (gl_FragCoord.xy - 0.5 * u_resolution.xy) / min(u_resolution.x, u_resolution.y);
                vec2 p = uv * 3.4 * u_params.z;
                float t = u_time * 0.85;
                float w1 = sin(p.x * 1.5 + t + sin(p.y * 1.7 - t * 0.6));
                float w2 = cos(p.y * 2.1 - t * 1.1 + cos(p.x * 1.3 + u_mid * 2.5));
                float w3 = sin(length(p) * 3.0 - t * 1.4 - u_bass * 3.0);
                float ice = abs(w1 + w2 + w3) * 0.333;
                float ridge = pow(max(0.0001, 1.0 - ice), 2.4);

                vec3 col = vec3(0.03, 0.04, 0.06);
                col += mix(u_colorA, u_colorB, ridge) * ridge * (0.75 + u_bass * 0.85 + u_treble * 0.4);
                gl_FragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
            }
        """

        private const val FRAGMENT_ATOMIC_ORBITS = """
            precision mediump float;
            uniform float u_time;
            uniform vec2 u_resolution;
            uniform float u_bass;
            uniform float u_mid;
            uniform float u_treble;
            uniform vec3 u_colorA;
            uniform vec3 u_colorB;
            uniform vec4 u_params;
            uniform float u_bands[16];

            void main() {
                vec2 uv = (gl_FragCoord.xy - 0.5 * u_resolution.xy) / min(u_resolution.x, u_resolution.y);
                vec3 col = vec3(0.03, 0.03, 0.045);

                float coreD = length(uv);
                col += u_colorA * (0.045 + u_bass * 0.06) / (coreD + 0.06) * 0.35;

                for (int i = 0; i < 10; i++) {
                    float fi = float(i);
                    float ang = u_time * (1.1 + mod(fi, 3.0) * 0.45) + fi * 1.85;
                    float orbitR = (0.18 + mod(fi, 4.0) * 0.11) * (1.0 + u_bass * 0.35);
                    float tilt = fi * 0.628 + u_time * 0.2;
                    vec2 local = vec2(cos(ang) * orbitR, sin(ang) * orbitR * 0.42);
                    float ct = cos(tilt);
                    float st = sin(tilt);
                    vec2 pos = vec2(local.x * ct - local.y * st, local.x * st + local.y * ct);
                    float d = length(uv - pos);
                    float energy = mix(u_bass, u_treble, fi / 9.0);
                    float glow = (0.012 + energy * 0.018) / (d + 0.008);
                    vec3 c = mix(u_colorA, u_colorB, fi / 9.0);
                    col += c * glow * 0.25;
                }

                gl_FragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
            }
        """

        private const val FRAGMENT_GRAVITY_WATER = """
            precision mediump float;
            uniform float u_time;
            uniform vec2 u_resolution;
            uniform float u_bass;
            uniform float u_mid;
            uniform float u_treble;
            uniform vec3 u_colorA;
            uniform vec3 u_colorB;
            uniform vec4 u_params;
            uniform float u_bands[16];

            void main() {
                vec2 uv = (gl_FragCoord.xy - 0.5 * u_resolution.xy) / min(u_resolution.x, u_resolution.y);
                float r = length(uv);
                float a = atan(uv.y, uv.x);

                float pull = 0.14 / (r + 0.14);
                float swirl = a + pull * (2.2 + u_mid * 2.0) - u_time * 0.9;
                float ripple = sin(r * 22.0 - u_time * 3.0 - u_bass * 4.0 + sin(swirl * 3.0) * 1.6);
                float ring = smoothstep(0.14, 0.22, r) * (0.5 + 0.5 * ripple);
                float horizon = 1.0 - smoothstep(0.15, 0.24, r);
                float photonRing = exp(-abs(r - (0.19 + u_bass * 0.04)) * 28.0);

                vec3 col = vec3(0.025, 0.03, 0.05);
                col += mix(u_colorB, u_colorA, ring) * ring * (0.55 + u_bass * 0.75);
                col += u_colorA * photonRing * (0.9 + u_treble * 0.6);
                col *= (1.0 - horizon * 0.92);
                gl_FragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
            }
        """
    }
}
