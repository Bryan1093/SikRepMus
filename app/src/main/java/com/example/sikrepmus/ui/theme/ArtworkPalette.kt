package com.example.sikrepmus.ui.theme

import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ArtworkColors(
    val accent: Color = AmberHiFi,
    val ambientDark: Color = Color(0xFF1A0F07),
    val ambientMid: Color = Color(0xFF2D190A)
)

@Composable
fun rememberArtworkColors(
    albumArtUri: Uri?,
    defaultAccent: Color = AmberHiFi
): ArtworkColors {
    val context = LocalContext.current
    var colors by remember(albumArtUri) { mutableStateOf(ArtworkColors(accent = defaultAccent)) }

    LaunchedEffect(albumArtUri) {
        if (albumArtUri == null) {
            colors = ArtworkColors(accent = defaultAccent)
            return@LaunchedEffect
        }

        val extracted = withContext(Dispatchers.IO) {
            try {
                val loader = ImageLoader(context)
                val request = ImageRequest.Builder(context)
                    .data(albumArtUri)
                    .allowHardware(false)
                    .size(128)
                    .build()
                val result = loader.execute(request)
                val bitmap = ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
                    ?: return@withContext null

                val palette = Palette.from(bitmap).generate()
                val rawAccent = palette.lightVibrantSwatch?.rgb
                    ?: palette.vibrantSwatch?.rgb
                    ?: palette.dominantSwatch?.rgb

                val accent = rawAccent?.let { ensureReadableOnDark(Color(it)) } ?: defaultAccent
                val darkRgb = palette.darkVibrantSwatch?.rgb ?: palette.darkMutedSwatch?.rgb
                val ambientDark = darkRgb?.let {
                    Color(ColorUtils.blendARGB(it, ObsidianBg.toArgb(), 0.55f))
                } ?: Color(0xFF1A0F07)
                val ambientMid = darkRgb?.let {
                    Color(ColorUtils.blendARGB(it, accent.toArgb(), 0.25f))
                } ?: Color(0xFF2D190A)

                ArtworkColors(
                    accent = accent,
                    ambientDark = ambientDark,
                    ambientMid = ambientMid
                )
            } catch (_: Throwable) {
                null
            }
        }

        if (extracted != null) {
            colors = extracted
        }
    }

    return colors
}

private fun ensureReadableOnDark(color: Color): Color {
    if (color.luminance() >= 0.30f) return color
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    hsl[2] = hsl[2].coerceAtLeast(0.60f)
    hsl[1] = hsl[1].coerceAtLeast(0.55f)
    return Color(ColorUtils.HSLToColor(hsl))
}
