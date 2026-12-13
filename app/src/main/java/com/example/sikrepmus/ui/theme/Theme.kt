package com.example.sikrepmus.ui.theme

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

@Composable
fun SikRepMusTheme(
    accentColor: Color = AmberHiFi,
    content: @Composable () -> Unit
) {
    val animatedAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(durationMillis = 500),
        label = "themeAccent"
    )

    val colorScheme = darkColorScheme(
        primary = animatedAccent,
        onPrimary = ObsidianBg,
        primaryContainer = animatedAccent.copy(alpha = 0.18f),
        onPrimaryContainer = animatedAccent,
        secondary = AmberGlow,
        onSecondary = ObsidianBg,
        secondaryContainer = SurfaceLevel2,
        onSecondaryContainer = TextPrimary,
        tertiary = Color(0xFF38BDF8),
        background = ObsidianBg,
        onBackground = TextPrimary,
        surface = SurfaceLevel1,
        onSurface = TextPrimary,
        surfaceVariant = SurfaceLevel2,
        onSurfaceVariant = TextSecondary,
        outline = HairlineBorder,
        error = ErrorColor
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        val window = (view.context as Activity).window
        window.statusBarColor = ObsidianBg.toArgb()
        window.navigationBarColor = ObsidianBg.toArgb()
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
