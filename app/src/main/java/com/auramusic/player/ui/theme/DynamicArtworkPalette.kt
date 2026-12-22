package com.auramusic.player.ui.theme

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

private val softFallbackBackdrops = listOf(
    Color(0xFF2B313B),
    Color(0xFF332A2E),
    Color(0xFF253431),
    Color(0xFF332F26),
    Color(0xFF2A2838)
)

fun deterministicFallbackPalette(seed: Long): AuraPalette {
    val idx = abs((seed xor (seed ushr 17)).toInt()) % softFallbackBackdrops.size
    val base = softFallbackBackdrops[idx]
    return AuraPalette(
        primaryAccent = SpotifyGreen,
        secondaryGlow = lerp(ObsidianSurface, base, 0.55f),
        deepBackdrop = base
    )
}

suspend fun extractAuraPalette(bitmap: Bitmap?, fallbackSeed: Long): AuraPalette {
    if (bitmap == null) return deterministicFallbackPalette(fallbackSeed)
    return withContext(Dispatchers.Default) {
        runCatching {
            val palette = Palette.from(bitmap).maximumColorCount(16).generate()
            // Prefer natural muted / dominant tones like Spotify rather than harsh neon
            val rawColorInt = palette.mutedSwatch?.rgb
                ?: palette.darkVibrantSwatch?.rgb
                ?: palette.dominantSwatch?.rgb
                ?: palette.vibrantSwatch?.rgb
                ?: return@withContext deterministicFallbackPalette(fallbackSeed)

            val softTop = softenForSpotifyBackdrop(Color(rawColorInt))
            val softMini = lerp(Color(0xFF1F1F1F), softTop, 0.62f)

            AuraPalette(
                primaryAccent = SpotifyGreen,
                secondaryGlow = softMini,
                deepBackdrop = softTop
            )
        }.getOrElse { deterministicFallbackPalette(fallbackSeed) }
    }
}

private fun softenForSpotifyBackdrop(color: Color): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    // Desaturate and keep a calm, tasteful dark-mid luminance (Spotify Now Playing aesthetic)
    hsl[1] = hsl[1].coerceIn(0.16f, 0.48f)
    hsl[2] = hsl[2].coerceIn(0.22f, 0.34f)
    return Color(ColorUtils.HSLToColor(hsl))
}
