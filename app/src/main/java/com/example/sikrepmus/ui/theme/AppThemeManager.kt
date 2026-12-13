package com.example.sikrepmus.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppVisualTheme(
    val id: String,
    val label: String,
    val description: String
) {
    DYNAMIC("dynamic", "Dinámico (Carátula)", "Colores adaptados al álbum actual"),
    AMBER_HIFI("amber", "Ámbar Hi-Fi", "Acento ámbar clásico estilo amplificador"),
    CHRISTMAS("christmas", "Navidad 🎄", "Nieve, guirnaldas, luces y gorro navideño")
}

object AppThemeManager {
    private const val PREFS_NAME = "sikrepmus_theme_prefs"
    private const val KEY_THEME_ID = "selected_theme_id"

    val ChristmasRed = Color(0xFFE63946)

    private val _theme = MutableStateFlow(AppVisualTheme.DYNAMIC)
    val theme: StateFlow<AppVisualTheme> = _theme.asStateFlow()

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        val savedId = sp.getString(KEY_THEME_ID, AppVisualTheme.DYNAMIC.id)
        _theme.value = AppVisualTheme.entries.find { it.id == savedId } ?: AppVisualTheme.DYNAMIC
    }

    fun setTheme(newTheme: AppVisualTheme) {
        _theme.value = newTheme
        prefs?.edit()?.putString(KEY_THEME_ID, newTheme.id)?.apply()
    }

    fun resolveAccent(theme: AppVisualTheme, artworkAccent: Color): Color {
        return when (theme) {
            AppVisualTheme.DYNAMIC -> artworkAccent
            AppVisualTheme.AMBER_HIFI -> AmberHiFi
            AppVisualTheme.CHRISTMAS -> ChristmasRed
        }
    }
}
