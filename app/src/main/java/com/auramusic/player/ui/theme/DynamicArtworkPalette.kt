package com.auramusic.player.ui.theme

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

private val editorialFallbackBackdrops = listOf(
    Color(0xFF20232A),
    Color(0xFF272124),
    Color(0xFF1F2726),
    Color(0xFF27241F),
    Color(0xFF22212B)
)

fun deterministicFallbackPalette(seed: Long): AuraPalette {
    val idx = abs((seed xor (seed ushr 17)).toInt()) % editorialFallbackBackdrops.size
    val base = editorialFallbackBackdrops[idx]
    return AuraPalette(
        primaryAccent = AuraIvory,
        secondaryGlow = lerp(ObsidianSurface, base, 0.58f),
        deepBackdrop = base
    )
}

suspend fun extractAuraPalette(bitmap: Bitmap?, fallbackSeed: Long): AuraPalette {
    if (bitmap == null) return deterministicFallbackPalette(fallbackSeed)
    return withContext(Dispatchers.Default) {
        runCatching {
            val palette = Palette.from(bitmap).maximumColorCount(24).generate()

            val accentCandidates = listOfNotNull(
                palette.vibrantSwatch,
                palette.lightVibrantSwatch,
                palette.dominantSwatch,
                palette.mutedSwatch,
                palette.darkVibrantSwatch
            )
            if (accentCandidates.isEmpty()) {
                return@withContext deterministicFallbackPalette(fallbackSeed)
            }

            val bestChromaticSwatch = accentCandidates.maxByOrNull { sw ->
                val sat = sw.hsl[1]
                sat * 1.6f + (if (sw === palette.dominantSwatch) 0.15f else 0f)
            } ?: accentCandidates.first()

            val chameleonAccent = craftChameleonAccentFromRgb(bestChromaticSwatch.rgb)

            val backdropRawInt = palette.mutedSwatch?.rgb
                ?: palette.darkVibrantSwatch?.rgb
                ?: palette.dominantSwatch?.rgb
                ?: bestChromaticSwatch.rgb

            val softTop = softenForEditorialBackdrop(Color(backdropRawInt))
            val softMini = lerp(Color(0xFF18181C), softTop, 0.62f)

            AuraPalette(
                primaryAccent = chameleonAccent,
                secondaryGlow = softMini,
                deepBackdrop = softTop
            )
        }.getOrElse { deterministicFallbackPalette(fallbackSeed) }
    }
}

/**
 * Transforms an album cover RGB color into an editorial silk-pastel accent:
 * - Honors black & white / monochrome covers by keeping warm Platinum Ivory (`AuraIvory`).
 * - Clamps chromatic covers to soft pastel saturation (0.44..0.72) and high legibility lightness (0.71..0.80).
 */
fun craftChameleonAccentFromRgb(rgbInt: Int): Color {
    val hsl = rgbIntToHsl(rgbInt)
    if (hsl[1] < 0.11f) {
        return AuraIvory
    }
    hsl[1] = hsl[1].coerceIn(0.44f, 0.72f)
    hsl[2] = hsl[2].coerceIn(0.71f, 0.80f)
    return hslToComposeColor(hsl[0], hsl[1], hsl[2])
}

private fun softenForEditorialBackdrop(color: Color): Color {
    val hsl = rgbIntToHsl(color.toArgb())
    if (hsl[1] < 0.08f) {
        hsl[1] = 0.03f
        hsl[2] = hsl[2].coerceIn(0.16f, 0.23f)
    } else {
        hsl[1] = hsl[1].coerceIn(0.14f, 0.40f)
        hsl[2] = hsl[2].coerceIn(0.18f, 0.28f)
    }
    return hslToComposeColor(hsl[0], hsl[1], hsl[2])
}

internal fun rgbIntToHsl(rgbInt: Int): FloatArray {
    val r = ((rgbInt ushr 16) and 0xFF) / 255f
    val g = ((rgbInt ushr 8) and 0xFF) / 255f
    val b = (rgbInt and 0xFF) / 255f

    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val l = (max + min) / 2f

    if (delta < 0.0001f) {
        return floatArrayOf(0f, 0f, l)
    }

    val s = delta / (1f - abs(2f * l - 1f)).coerceAtLeast(0.0001f)
    var h = when (max) {
        r -> ((g - b) / delta) % 6f
        g -> ((b - r) / delta) + 2f
        else -> ((r - g) / delta) + 4f
    } * 60f
    if (h < 0f) h += 360f

    return floatArrayOf(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
}

internal fun hslToComposeColor(h: Float, s: Float, l: Float): Color {
    val c = (1f - abs(2f * l - 1f)) * s
    val x = c * (1f - abs(((h / 60f) % 2f) - 1f))
    val m = l - c / 2f

    val (r1, g1, b1) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }

    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = 1f
    )
}
