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
    Color(0xFF222734),
    Color(0xFF302328),
    Color(0xFF1F2D2B),
    Color(0xFF2E2920),
    Color(0xFF262334)
)

fun deterministicFallbackPalette(seed: Long): AuraPalette {
    val idx = abs((seed xor (seed ushr 17)).toInt()) % editorialFallbackBackdrops.size
    val base = editorialFallbackBackdrops[idx]
    return AuraPalette(
        primaryAccent = AuraIvory,
        ambientGlow = base,
        secondaryAmbientGlow = lerp(ObsidianBase, base, 0.7f),
        secondaryGlow = lerp(ObsidianSurface, base, 0.58f),
        deepBackdrop = base
    )
}

suspend fun extractAuraPalette(bitmap: Bitmap?, fallbackSeed: Long): AuraPalette {
    if (bitmap == null) return deterministicFallbackPalette(fallbackSeed)
    return withContext(Dispatchers.Default) {
        runCatching {
            val palette = Palette.from(bitmap).maximumColorCount(24).generate()

            val candidates = listOfNotNull(
                palette.vibrantSwatch,
                palette.lightVibrantSwatch,
                palette.darkVibrantSwatch,
                palette.dominantSwatch,
                palette.mutedSwatch,
                palette.lightMutedSwatch
            )
            if (candidates.isEmpty()) {
                return@withContext deterministicFallbackPalette(fallbackSeed)
            }

            // Pick the swatch that truly distinguishes this song's artwork
            val primarySwatch = candidates.maxByOrNull { sw ->
                val sat = sw.hsl[1]
                val lum = sw.hsl[2]
                val midLumBonus = 1f - abs(lum - 0.5f) * 0.5f
                sat * 1.8f * midLumBonus + (if (sw === palette.vibrantSwatch) 0.25f else 0f) +
                    (if (sw === palette.dominantSwatch) 0.18f else 0f)
            } ?: candidates.first()

            val secondarySwatch = candidates
                .filter { it !== primarySwatch }
                .maxByOrNull { sw ->
                    val hueDiff = abs(sw.hsl[0] - primarySwatch.hsl[0]).let { d -> if (d > 180f) 360f - d else d }
                    sw.hsl[1] * 1.2f + (hueDiff / 360f) * 0.4f
                } ?: primarySwatch

            val signatureAccent = craftChameleonAccentFromRgb(primarySwatch.rgb)
            val primaryAmbient = craftAmbientGlowFromRgb(primarySwatch.rgb)
            val secondaryAmbient = craftAmbientGlowFromRgb(secondarySwatch.rgb)

            val backdropRawInt = palette.darkVibrantSwatch?.rgb
                ?: primarySwatch.rgb

            val softTop = softenForEditorialBackdrop(Color(backdropRawInt))
            val softMini = lerp(Color(0xFF17171B), primaryAmbient, 0.34f)

            AuraPalette(
                primaryAccent = signatureAccent,
                ambientGlow = primaryAmbient,
                secondaryAmbientGlow = secondaryAmbient,
                secondaryGlow = softMini,
                deepBackdrop = softTop
            )
        }.getOrElse { deterministicFallbackPalette(fallbackSeed) }
    }
}

/**
 * Extracts the song's true distinguishing signature color:
 * - Preserves authentic vivid saturation (0.58..0.92) and clear mid-high lightness (0.58..0.74)
 *   so the song's real color stands out unmistakably on `#0E0E10` obsidian.
 * - Honors pure black & white covers (`sat < 0.08f`) with warm Platinum Ivory (`AuraIvory`).
 */
fun craftChameleonAccentFromRgb(rgbInt: Int): Color {
    val hsl = rgbIntToHsl(rgbInt)
    if (hsl[1] < 0.08f) {
        return AuraIvory
    }
    hsl[1] = hsl[1].coerceIn(0.58f, 0.92f)
    hsl[2] = hsl[2].coerceIn(0.58f, 0.74f)
    return hslToComposeColor(hsl[0], hsl[1], hsl[2])
}

/**
 * Rich, luminous ambient glow color for the YouTube-style ambient light bleed behind the cover art.
 */
fun craftAmbientGlowFromRgb(rgbInt: Int): Color {
    val hsl = rgbIntToHsl(rgbInt)
    if (hsl[1] < 0.08f) {
        val l = hsl[2].coerceIn(0.24f, 0.40f)
        return hslToComposeColor(0f, 0.02f, l)
    }
    hsl[1] = hsl[1].coerceIn(0.62f, 0.96f)
    hsl[2] = hsl[2].coerceIn(0.44f, 0.58f)
    return hslToComposeColor(hsl[0], hsl[1], hsl[2])
}

private fun softenForEditorialBackdrop(color: Color): Color {
    val hsl = rgbIntToHsl(color.toArgb())
    if (hsl[1] < 0.08f) {
        hsl[1] = 0.03f
        hsl[2] = hsl[2].coerceIn(0.16f, 0.23f)
    } else {
        hsl[1] = hsl[1].coerceIn(0.32f, 0.65f)
        hsl[2] = hsl[2].coerceIn(0.20f, 0.32f)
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
