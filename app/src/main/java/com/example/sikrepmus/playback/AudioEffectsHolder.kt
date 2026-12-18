package com.example.sikrepmus.playback

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AudioOutputDevice(val id: String, val label: String) {
    SPEAKER("speaker", "Parlante"),
    WIRED("wired", "Cable / USB"),
    BLUETOOTH("bt", "Bluetooth")
}

enum class EqMode(val label: String, val isPro: Boolean) {
    GRAPHIC("Gráfico 15B", false),
    PARAMETRIC("Paramétrico", true),
    TONE_HIFI("Tono Hi-Fi", true)
}

enum class BiquadFilterType(val label: String) {
    PEAKING("Campana"),
    LOW_SHELF("Graves Shelf"),
    HIGH_SHELF("Agudos Shelf")
}

data class ParametricBand(
    val enabled: Boolean = true,
    val freqHz: Float,
    val gainDb: Float,
    val q: Float = 1.4f,
    val type: BiquadFilterType = BiquadFilterType.PEAKING
)

enum class PresetCategory(val label: String) {
    BASICS("Básicos"),
    GENRES("Géneros"),
    DEVICES("Auriculares"),
    STUDIO("Audiófilo"),
    MOOD("Ambiente")
}

data class EqualizerPreset(
    val name: String,
    val category: PresetCategory,
    val isPro: Boolean,
    val bandsDb: List<Float>
)

data class EqualizerState(
    val enabled: Boolean = false,
    val mode: EqMode = EqMode.GRAPHIC,
    val bandsDb: List<Float> = List(15) { 0f },
    val preampDb: Float = 0f,
    val bassBoostPercent: Float = 0f,
    val selectedPreset: String = "Plano",
    val parametricBands: List<ParametricBand> = defaultParametricBands(),
    val toneBassDb: Float = 0f,
    val toneTrebleDb: Float = 0f,
    val balance: Float = 0f,
    val monoEnabled: Boolean = false,
    val activeDevice: AudioOutputDevice = AudioOutputDevice.SPEAKER,
    val perDeviceProfilesEnabled: Boolean = true,
    val engineLabel: String = "SikRep Biquad DSP 64-bit"
)

fun defaultParametricBands(): List<ParametricBand> = listOf(
    ParametricBand(true, 60f, 0f, 0.7f, BiquadFilterType.LOW_SHELF),
    ParametricBand(true, 200f, 0f, 1.4f, BiquadFilterType.PEAKING),
    ParametricBand(true, 600f, 0f, 1.4f, BiquadFilterType.PEAKING),
    ParametricBand(true, 2000f, 0f, 1.4f, BiquadFilterType.PEAKING),
    ParametricBand(true, 6000f, 0f, 1.4f, BiquadFilterType.PEAKING),
    ParametricBand(true, 12000f, 0f, 0.7f, BiquadFilterType.HIGH_SHELF)
)

object AudioEffectsHolder {

    private const val PREFS_NAME = "sikrepmus_eq_prefs"
    private const val KEY_ENABLED = "eq_enabled"
    private const val KEY_MODE = "eq_mode"
    private const val KEY_PREAMP = "eq_preamp"
    private const val KEY_BASS = "eq_bass"
    private const val KEY_PRESET = "eq_preset"
    private const val KEY_BAND_PREFIX = "eq_band_"
    private const val KEY_TONE_BASS = "eq_tone_bass"
    private const val KEY_TONE_TREBLE = "eq_tone_treble"
    private const val KEY_BALANCE = "eq_balance"
    private const val KEY_MONO = "eq_mono"
    private const val KEY_PARAM_PREFIX = "eq_param_"
    private const val KEY_PER_DEVICE = "eq_per_device_profiles"

    val bandFrequenciesHz = listOf(
        25f, 40f, 63f, 100f, 160f, 250f, 400f, 630f, 1000f, 1600f, 2500f, 4000f, 6300f, 10000f, 16000f
    )
    val bandLabels = listOf(
        "25", "40", "63", "100", "160", "250", "400", "630", "1K", "1.6K", "2.5K", "4K", "6.3K", "10K", "16K"
    )

    // 52 curated presets: 10 Free + 42 Pro
    val presets: List<EqualizerPreset> = listOf(
        // --- 10 FREE BASICS ---
        EqualizerPreset("Plano", PresetCategory.BASICS, false, listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
        EqualizerPreset("Bass Boost", PresetCategory.BASICS, false, listOf(6.5f, 5.5f, 4.0f, 2.0f, 0f, 0f, 0f, 0.5f, 1.0f, 1.5f)),
        EqualizerPreset("Rock", PresetCategory.GENRES, false, listOf(4.5f, 3.5f, 2.0f, 0.5f, -1.0f, -0.5f, 1.5f, 3.5f, 4.5f, 5.0f)),
        EqualizerPreset("Pop", PresetCategory.GENRES, false, listOf(-1.0f, 0.5f, 2.5f, 4.0f, 3.5f, 1.5f, -0.5f, -1.0f, 1.0f, 2.0f)),
        EqualizerPreset("Jazz", PresetCategory.GENRES, false, listOf(3.0f, 2.0f, 1.0f, 2.0f, -1.5f, -1.5f, 0f, 1.5f, 3.0f, 3.5f)),
        EqualizerPreset("Clásica", PresetCategory.GENRES, false, listOf(4.0f, 3.0f, 2.0f, 1.0f, -1.0f, -1.0f, 0f, 2.0f, 3.5f, 4.0f)),
        EqualizerPreset("Electrónica", PresetCategory.GENRES, false, listOf(5.5f, 4.5f, 2.0f, 0f, -2.0f, 1.0f, 1.5f, 3.0f, 4.5f, 5.5f)),
        EqualizerPreset("Vocal", PresetCategory.BASICS, false, listOf(-3.0f, -2.0f, -0.5f, 1.5f, 4.0f, 4.5f, 3.5f, 1.5f, 0f, -1.5f)),
        EqualizerPreset("Acústico", PresetCategory.BASICS, false, listOf(2.5f, 2.0f, 1.0f, 0.5f, 1.5f, 1.5f, 2.5f, 3.0f, 2.5f, 1.5f)),
        EqualizerPreset("Hip-Hop", PresetCategory.GENRES, false, listOf(5.5f, 5.0f, 3.0f, 1.0f, -1.0f, -0.5f, 1.0f, 2.0f, 3.0f, 3.5f)),

        // --- 42 PRO PRESETS ---
        EqualizerPreset("Sub-Bass Brutal", PresetCategory.BASICS, true, listOf(9.0f, 7.5f, 4.5f, 1.0f, -1.0f, 0f, 0.5f, 1.0f, 1.5f, 1.5f)),
        EqualizerPreset("Techno Club", PresetCategory.GENRES, true, listOf(6.5f, 6.0f, 3.5f, -0.5f, -2.0f, 0.5f, 2.0f, 3.5f, 4.5f, 4.0f)),
        EqualizerPreset("Deep House", PresetCategory.GENRES, true, listOf(5.5f, 5.0f, 3.0f, 1.0f, -1.0f, 0.5f, 1.5f, 2.5f, 3.5f, 3.0f)),
        EqualizerPreset("Trance", PresetCategory.GENRES, true, listOf(5.0f, 4.0f, 2.0f, -1.0f, -1.5f, 1.0f, 3.0f, 4.5f, 5.5f, 5.0f)),
        EqualizerPreset("Drum & Bass", PresetCategory.GENRES, true, listOf(7.0f, 6.0f, 2.5f, -1.0f, -1.5f, 1.0f, 3.0f, 4.5f, 5.0f, 4.5f)),
        EqualizerPreset("Reggaetón", PresetCategory.GENRES, true, listOf(6.0f, 5.5f, 3.5f, 1.0f, -0.5f, 0.5f, 2.0f, 3.0f, 3.5f, 2.5f)),
        EqualizerPreset("Salsa / Latino", PresetCategory.GENRES, true, listOf(3.0f, 2.5f, 1.5f, 1.0f, 2.0f, 2.5f, 3.5f, 3.0f, 2.5f, 2.0f)),
        EqualizerPreset("Cumbia", PresetCategory.GENRES, true, listOf(4.5f, 4.0f, 2.0f, 1.0f, 1.5f, 2.0f, 3.0f, 2.5f, 2.0f, 1.5f)),
        EqualizerPreset("Metal Pesado", PresetCategory.GENRES, true, listOf(4.0f, 4.5f, 3.0f, -1.5f, -2.5f, 0.5f, 3.0f, 4.5f, 5.0f, 4.0f)),
        EqualizerPreset("Punk", PresetCategory.GENRES, true, listOf(3.5f, 3.0f, 2.0f, 0f, -1.0f, 1.5f, 3.5f, 4.0f, 3.5f, 2.5f)),
        EqualizerPreset("Indie", PresetCategory.GENRES, true, listOf(2.0f, 1.5f, 0.5f, -0.5f, 1.0f, 2.0f, 2.5f, 3.0f, 2.5f, 2.0f)),
        EqualizerPreset("R&B / Soul", PresetCategory.GENRES, true, listOf(4.5f, 4.0f, 2.5f, 1.0f, 0f, 1.0f, 2.0f, 2.5f, 3.0f, 2.5f)),
        EqualizerPreset("Lo-Fi Chill", PresetCategory.MOOD, true, listOf(3.5f, 3.0f, 2.0f, 1.5f, 0.5f, -1.0f, -2.5f, -4.0f, -5.0f, -6.0f)),
        EqualizerPreset("Synthwave", PresetCategory.GENRES, true, listOf(5.0f, 4.5f, 2.5f, 0f, -1.0f, 1.0f, 2.5f, 4.0f, 5.0f, 4.5f)),
        EqualizerPreset("Cine / Banda Sonora", PresetCategory.MOOD, true, listOf(5.5f, 4.0f, 2.0f, 0.5f, 0f, 1.0f, 2.5f, 3.5f, 4.0f, 3.5f)),
        EqualizerPreset("Podcast / Voz", PresetCategory.MOOD, true, listOf(-6.0f, -4.5f, -2.0f, 1.5f, 4.0f, 5.0f, 4.5f, 2.5f, 0f, -2.0f)),
        EqualizerPreset("Audiolibro", PresetCategory.MOOD, true, listOf(-7.0f, -5.0f, -2.5f, 2.0f, 4.5f, 5.0f, 3.5f, 1.5f, -1.0f, -3.0f)),
        EqualizerPreset("In-Ear Monitor", PresetCategory.DEVICES, true, listOf(2.5f, 2.0f, 0.5f, -1.0f, 0f, 1.5f, 2.0f, 1.0f, 2.5f, 3.0f)),
        EqualizerPreset("Over-Ear Estudio", PresetCategory.DEVICES, true, listOf(1.5f, 1.0f, 0.5f, 0f, 0.5f, 1.0f, 1.5f, 2.0f, 2.5f, 2.0f)),
        EqualizerPreset("Bluetooth Auto", PresetCategory.DEVICES, true, listOf(4.0f, 3.0f, 1.0f, -1.5f, 0f, 2.0f, 3.5f, 4.0f, 3.0f, 2.0f)),
        EqualizerPreset("Parlante Portátil", PresetCategory.DEVICES, true, listOf(-2.0f, 3.5f, 4.5f, 2.0f, 0.5f, 1.5f, 2.5f, 3.0f, 2.0f, 1.0f)),
        EqualizerPreset("Sonido Nocturno", PresetCategory.MOOD, true, listOf(-2.0f, -1.0f, 0f, 1.5f, 2.5f, 2.5f, 1.5f, 0f, -1.5f, -2.5f)),
        EqualizerPreset("Estadio en Vivo", PresetCategory.MOOD, true, listOf(4.0f, 3.0f, 1.5f, -0.5f, -1.5f, 1.0f, 3.0f, 4.5f, 4.0f, 3.0f)),
        EqualizerPreset("Sala Pequeña", PresetCategory.MOOD, true, listOf(2.0f, 1.5f, 1.0f, 0.5f, 1.0f, 1.5f, 2.0f, 1.5f, 1.0f, 0.5f)),
        EqualizerPreset("Vinilo Cálido", PresetCategory.STUDIO, true, listOf(3.0f, 3.5f, 2.5f, 1.5f, 0.5f, 0f, -1.0f, -2.0f, -3.0f, -4.0f)),
        EqualizerPreset("Válvulas Hi-Fi", PresetCategory.STUDIO, true, listOf(2.5f, 3.0f, 2.0f, 1.0f, 0.5f, 1.0f, 1.5f, 1.0f, 0.5f, -0.5f)),
        EqualizerPreset("V-Shape Audiófilo", PresetCategory.STUDIO, true, listOf(5.0f, 4.0f, 1.5f, -1.5f, -2.5f, -1.5f, 1.5f, 4.0f, 5.0f, 4.5f)),
        EqualizerPreset("Harman Target", PresetCategory.STUDIO, true, listOf(4.0f, 3.0f, 1.5f, 0f, -0.5f, 0.5f, 2.5f, 3.0f, 2.0f, 1.0f)),
        EqualizerPreset("Cristalino", PresetCategory.STUDIO, true, listOf(-1.0f, -0.5f, 0f, 0.5f, 1.0f, 2.0f, 3.5f, 5.0f, 6.0f, 5.5f)),
        EqualizerPreset("Cero Fatiga", PresetCategory.STUDIO, true, listOf(2.0f, 1.5f, 1.0f, 0.5f, 0f, -0.5f, -1.5f, -2.5f, -3.0f, -3.5f)),
        EqualizerPreset("Trap 808", PresetCategory.GENRES, true, listOf(8.0f, 6.5f, 3.0f, 0f, -1.5f, 0f, 1.5f, 3.0f, 4.0f, 3.5f)),
        EqualizerPreset("Dubstep", PresetCategory.GENRES, true, listOf(7.5f, 6.0f, 2.5f, -1.0f, -2.0f, 1.5f, 3.5f, 4.5f, 4.0f, 3.0f)),
        EqualizerPreset("Reggae / Dub", PresetCategory.GENRES, true, listOf(6.0f, 5.5f, 3.5f, 1.0f, -1.0f, 0.5f, 2.0f, 2.5f, 2.0f, 1.5f)),
        EqualizerPreset("Blues", PresetCategory.GENRES, true, listOf(2.5f, 2.5f, 1.5f, 1.0f, 1.5f, 2.0f, 2.5f, 2.0f, 1.5f, 1.0f)),
        EqualizerPreset("Country", PresetCategory.GENRES, true, listOf(2.0f, 1.5f, 1.0f, 0.5f, 1.5f, 2.5f, 3.0f, 2.5f, 2.0f, 1.5f)),
        EqualizerPreset("Funk / Disco", PresetCategory.GENRES, true, listOf(4.5f, 4.0f, 2.0f, 0.5f, -0.5f, 1.5f, 3.0f, 3.5f, 3.0f, 2.5f)),
        EqualizerPreset("K-Pop", PresetCategory.GENRES, true, listOf(4.0f, 3.5f, 2.0f, 0.5f, 0f, 2.0f, 3.0f, 3.5f, 4.0f, 3.5f)),
        EqualizerPreset("J-Rock / Anime", PresetCategory.GENRES, true, listOf(3.5f, 3.0f, 1.5f, -0.5f, -1.0f, 1.5f, 3.5f, 4.5f, 4.0f, 3.5f)),
        EqualizerPreset("Bossa Nova", PresetCategory.GENRES, true, listOf(2.0f, 2.0f, 1.5f, 1.0f, 1.5f, 1.5f, 2.0f, 2.5f, 2.0f, 1.5f)),
        EqualizerPreset("Flamenco", PresetCategory.GENRES, true, listOf(2.5f, 2.0f, 1.5f, 1.5f, 2.5f, 3.0f, 3.5f, 2.5f, 2.0f, 1.5f)),
        EqualizerPreset("Gym / Energía", PresetCategory.MOOD, true, listOf(6.5f, 5.5f, 3.0f, 0f, -1.0f, 1.0f, 3.0f, 4.5f, 5.0f, 4.5f)),
        EqualizerPreset("Concentración", PresetCategory.MOOD, true, listOf(-1.5f, -0.5f, 0.5f, 1.5f, 2.0f, 1.5f, 0.5f, -1.0f, -2.0f, -3.0f))
    )

    private val _state = MutableStateFlow(EqualizerState())
    val state: StateFlow<EqualizerState> = _state.asStateFlow()

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) {
            refreshActiveDevice(context)
            return
        }
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        val perDevice = sp.getBoolean(KEY_PER_DEVICE, true)
        val device = detectCurrentOutputDevice(context)
        _state.value = loadStateFromPrefs(sp, device, perDevice)
    }

    fun detectCurrentOutputDevice(context: Context): AudioOutputDevice {
        val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return AudioOutputDevice.SPEAKER
        val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val isBt = outputs.any {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
        }
        if (isBt) return AudioOutputDevice.BLUETOOTH
        val isWired = outputs.any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && it.type == AudioDeviceInfo.TYPE_USB_HEADSET)
        }
        if (isWired) return AudioOutputDevice.WIRED
        return AudioOutputDevice.SPEAKER
    }

    fun refreshActiveDevice(context: Context) {
        val sp = prefs ?: return
        val detected = detectCurrentOutputDevice(context)
        val cur = _state.value
        if (cur.activeDevice != detected) {
            if (cur.perDeviceProfilesEnabled) {
                _state.value = loadStateFromPrefs(sp, detected, true)
            } else {
                _state.value = cur.copy(activeDevice = detected)
            }
        }
    }

    fun setActiveDevice(device: AudioOutputDevice) {
        val sp = prefs ?: return
        val cur = _state.value
        if (cur.perDeviceProfilesEnabled) {
            _state.value = loadStateFromPrefs(sp, device, true)
        } else {
            _state.value = cur.copy(activeDevice = device)
        }
    }

    fun setPerDeviceProfilesEnabled(enabled: Boolean) {
        val sp = prefs ?: return
        sp.edit().putBoolean(KEY_PER_DEVICE, enabled).apply()
        _state.value = _state.value.copy(perDeviceProfilesEnabled = enabled)
        saveState(_state.value)
    }

    private fun devicePrefix(device: AudioOutputDevice, perDevice: Boolean): String =
        if (perDevice) "${device.id}_" else ""

    private fun loadStateFromPrefs(
        sp: SharedPreferences,
        device: AudioOutputDevice,
        perDevice: Boolean
    ): EqualizerState {
        val p = if (perDevice && sp.contains("${device.id}_$KEY_ENABLED")) "${device.id}_" else ""
        val loadedBands = (0 until bandFrequenciesHz.size).map { idx ->
            sp.getFloat("$p$KEY_BAND_PREFIX$idx", 0f).coerceIn(-12f, 12f)
        }
        val modeName = sp.getString("$p$KEY_MODE", EqMode.GRAPHIC.name)
        val loadedMode = EqMode.entries.find { it.name == modeName } ?: EqMode.GRAPHIC

        val defaults = defaultParametricBands()
        val loadedParam = defaults.mapIndexed { idx, def ->
            val enabled = sp.getBoolean("$p${KEY_PARAM_PREFIX}${idx}_en", def.enabled)
            val freq = sp.getFloat("$p${KEY_PARAM_PREFIX}${idx}_fr", def.freqHz).coerceIn(20f, 20000f)
            val gain = sp.getFloat("$p${KEY_PARAM_PREFIX}${idx}_gn", def.gainDb).coerceIn(-12f, 12f)
            val q = sp.getFloat("$p${KEY_PARAM_PREFIX}${idx}_q", def.q).coerceIn(0.3f, 10f)
            val typeName = sp.getString("$p${KEY_PARAM_PREFIX}${idx}_tp", def.type.name)
            val type = BiquadFilterType.entries.find { it.name == typeName } ?: def.type
            ParametricBand(enabled, freq, gain, q, type)
        }

        return EqualizerState(
            enabled = sp.getBoolean("$p$KEY_ENABLED", false),
            mode = loadedMode,
            bandsDb = loadedBands,
            preampDb = sp.getFloat("$p$KEY_PREAMP", 0f).coerceIn(-12f, 12f),
            bassBoostPercent = sp.getFloat("$p$KEY_BASS", 0f).coerceIn(0f, 1f),
            selectedPreset = sp.getString("$p$KEY_PRESET", "Plano") ?: "Plano",
            parametricBands = loadedParam,
            toneBassDb = sp.getFloat("$p$KEY_TONE_BASS", 0f).coerceIn(-12f, 12f),
            toneTrebleDb = sp.getFloat("$p$KEY_TONE_TREBLE", 0f).coerceIn(-12f, 12f),
            balance = sp.getFloat("$p$KEY_BALANCE", 0f).coerceIn(-1f, 1f),
            monoEnabled = sp.getBoolean("$p$KEY_MONO", false),
            activeDevice = device,
            perDeviceProfilesEnabled = perDevice
        )
    }

    fun attachToSession(context: Context, @Suppress("UNUSED_PARAMETER") audioSessionId: Int) {
        init(context)
    }

    fun setEnabled(enabled: Boolean) {
        updateState(_state.value.copy(enabled = enabled))
    }

    fun setMode(mode: EqMode) {
        updateState(_state.value.copy(mode = mode))
    }

    fun setBandGain(index: Int, gainDb: Float) {
        if (index !in 0 until bandFrequenciesHz.size) return
        val updated = _state.value.bandsDb.toMutableList()
        while (updated.size < bandFrequenciesHz.size) updated.add(0f)
        updated[index] = gainDb.coerceIn(-12f, 12f)
        updateState(_state.value.copy(bandsDb = updated, selectedPreset = "Personalizado"))
    }

    fun updateParametricBand(index: Int, band: ParametricBand) {
        val list = _state.value.parametricBands.toMutableList()
        if (index !in list.indices) return
        list[index] = band.copy(
            freqHz = band.freqHz.coerceIn(20f, 20000f),
            gainDb = band.gainDb.coerceIn(-12f, 12f),
            q = band.q.coerceIn(0.3f, 10f)
        )
        updateState(_state.value.copy(parametricBands = list))
    }

    fun setPreamp(db: Float) {
        updateState(_state.value.copy(preampDb = db.coerceIn(-12f, 12f)))
    }

    fun setBassBoost(percent: Float) {
        updateState(_state.value.copy(bassBoostPercent = percent.coerceIn(0f, 1f)))
    }

    fun setToneBass(db: Float) {
        updateState(_state.value.copy(toneBassDb = db.coerceIn(-12f, 12f)))
    }

    fun setToneTreble(db: Float) {
        updateState(_state.value.copy(toneTrebleDb = db.coerceIn(-12f, 12f)))
    }

    fun setBalance(value: Float) {
        updateState(_state.value.copy(balance = value.coerceIn(-1f, 1f)))
    }

    fun setMono(enabled: Boolean) {
        updateState(_state.value.copy(monoEnabled = enabled))
    }

    private fun resample10To15(b10: List<Float>): List<Float> {
        if (b10.isEmpty()) return List(15) { 0f }
        return List(15) { idx ->
            val pos = idx * (b10.lastIndex.toFloat() / 14f)
            val lo = pos.toInt().coerceIn(0, b10.lastIndex)
            val hi = (lo + 1).coerceIn(0, b10.lastIndex)
            val frac = pos - lo
            (b10[lo] + (b10[hi] - b10[lo]) * frac).coerceIn(-12f, 12f)
        }
    }

    fun applyPreset(preset: EqualizerPreset) {
        updateState(
            _state.value.copy(
                mode = EqMode.GRAPHIC,
                bandsDb = resample10To15(preset.bandsDb),
                selectedPreset = preset.name
            )
        )
    }

    fun resetGraphic() {
        updateState(
            _state.value.copy(
                bandsDb = List(bandFrequenciesHz.size) { 0f },
                preampDb = 0f,
                bassBoostPercent = 0f,
                selectedPreset = "Plano"
            )
        )
    }

    fun resetParametric() {
        updateState(
            _state.value.copy(
                parametricBands = defaultParametricBands()
            )
        )
    }

    fun resetToneHiFi() {
        updateState(
            _state.value.copy(
                toneBassDb = 0f,
                toneTrebleDb = 0f,
                balance = 0f,
                monoEnabled = false
            )
        )
    }

    fun resetCurrentMode() {
        when (_state.value.mode) {
            EqMode.GRAPHIC -> resetGraphic()
            EqMode.PARAMETRIC -> resetParametric()
            EqMode.TONE_HIFI -> resetToneHiFi()
        }
    }

    fun reset() {
        updateState(
            _state.value.copy(
                bandsDb = List(bandFrequenciesHz.size) { 0f },
                preampDb = 0f,
                bassBoostPercent = 0f,
                selectedPreset = "Plano",
                parametricBands = defaultParametricBands(),
                toneBassDb = 0f,
                toneTrebleDb = 0f,
                balance = 0f,
                monoEnabled = false
            )
        )
    }

    fun release() = Unit

    private fun updateState(newState: EqualizerState) {
        _state.value = newState
        saveState(newState)
    }

    private fun saveState(state: EqualizerState) {
        val p = devicePrefix(state.activeDevice, state.perDeviceProfilesEnabled)
        prefs?.edit()?.apply {
            putBoolean(KEY_PER_DEVICE, state.perDeviceProfilesEnabled)
            putBoolean("$p$KEY_ENABLED", state.enabled)
            putString("$p$KEY_MODE", state.mode.name)
            putFloat("$p$KEY_PREAMP", state.preampDb)
            putFloat("$p$KEY_BASS", state.bassBoostPercent)
            putString("$p$KEY_PRESET", state.selectedPreset)
            putFloat("$p$KEY_TONE_BASS", state.toneBassDb)
            putFloat("$p$KEY_TONE_TREBLE", state.toneTrebleDb)
            putFloat("$p$KEY_BALANCE", state.balance)
            putBoolean("$p$KEY_MONO", state.monoEnabled)
            state.bandsDb.forEachIndexed { idx, value ->
                putFloat("$p$KEY_BAND_PREFIX$idx", value)
            }
            state.parametricBands.forEachIndexed { idx, band ->
                putBoolean("$p${KEY_PARAM_PREFIX}${idx}_en", band.enabled)
                putFloat("$p${KEY_PARAM_PREFIX}${idx}_fr", band.freqHz)
                putFloat("$p${KEY_PARAM_PREFIX}${idx}_gn", band.gainDb)
                putFloat("$p${KEY_PARAM_PREFIX}${idx}_q", band.q)
                putString("$p${KEY_PARAM_PREFIX}${idx}_tp", band.type.name)
            }
            apply()
        }
    }
}
