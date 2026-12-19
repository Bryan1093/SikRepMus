package com.example.sikrepmus.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar

enum class AppVisualTheme(
    val id: String,
    val label: String,
    val description: String,
    val isPro: Boolean = false
) {
    DYNAMIC("dynamic", "Dinámico (Carátula)", "Colores adaptados al álbum actual", isPro = false),
    AMBER_HIFI("amber", "Ámbar Hi-Fi", "Acento ámbar clásico estilo amplificador", isPro = false),
    CYBER_NEON("cyber_neon", "Cian Cyber", "Acento neón eléctrico de alto contraste", isPro = true),
    ROYAL_VIOLET("royal_violet", "Violeta Estudio", "Acento púrpura profundo estilo sintetizador", isPro = true),
    EMERALD_PULSE("emerald", "Esmeralda Hi-Fi", "Acento verde esmeralda limpio y moderno", isPro = true),
    CHRISTMAS("christmas", "Navidad 🎄", "Nieve, guirnaldas, luces y gorro navideño", isPro = true)
}

object AppThemeManager {
    private const val PREFS_NAME = "sikrepmus_theme_prefs"
    private const val KEY_THEME_ID = "selected_theme_id"

    val ChristmasRed = Color(0xFFE63946)
    val CyberNeonCyan = Color(0xFF00E5FF)
    val RoyalViolet = Color(0xFFA855F7)
    val EmeraldPulse = Color(0xFF10B981)

    private val _theme = MutableStateFlow(AppVisualTheme.DYNAMIC)
    val theme: StateFlow<AppVisualTheme> = _theme.asStateFlow()

    private var prefs: SharedPreferences? = null

    fun isChristmasSeason(calendar: Calendar = Calendar.getInstance()): Boolean {
        val month = calendar.get(Calendar.MONTH)
        val day = calendar.get(Calendar.DAY_OF_MONTH)
        return month == Calendar.DECEMBER || (month == Calendar.JANUARY && day <= 6)
    }

    fun availableThemes(): List<AppVisualTheme> {
        return AppVisualTheme.entries.filter { it != AppVisualTheme.CHRISTMAS || isChristmasSeason() }
    }

    fun init(context: Context) {
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        val savedId = sp.getString(KEY_THEME_ID, AppVisualTheme.DYNAMIC.id)
        val resolved = AppVisualTheme.entries.find { it.id == savedId } ?: AppVisualTheme.DYNAMIC
        if (resolved == AppVisualTheme.CHRISTMAS && !isChristmasSeason()) {
            _theme.value = AppVisualTheme.DYNAMIC
            sp.edit().putString(KEY_THEME_ID, AppVisualTheme.DYNAMIC.id).apply()
        } else {
            _theme.value = resolved
        }
    }

    fun setTheme(newTheme: AppVisualTheme) {
        _theme.value = newTheme
        prefs?.edit()?.putString(KEY_THEME_ID, newTheme.id)?.apply()
    }

    fun resolveAccent(theme: AppVisualTheme, artworkAccent: Color): Color {
        return when (theme) {
            AppVisualTheme.DYNAMIC -> artworkAccent
            AppVisualTheme.AMBER_HIFI -> AmberHiFi
            AppVisualTheme.CYBER_NEON -> CyberNeonCyan
            AppVisualTheme.ROYAL_VIOLET -> RoyalViolet
            AppVisualTheme.EMERALD_PULSE -> EmeraldPulse
            AppVisualTheme.CHRISTMAS -> ChristmasRed
        }
    }
}
