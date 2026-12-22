package com.auramusic.player.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class AuraPalette(
    val primaryAccent: Color = SpotifyGreen,
    val secondaryGlow: Color = Color(0xFF282828),
    val deepBackdrop: Color = Color(0xFF262A30)
)

val LocalAuraPalette = staticCompositionLocalOf { AuraPalette() }

@Composable
fun AuraMusicTheme(
    auraPalette: AuraPalette = AuraPalette(),
    content: @Composable () -> Unit
) {
    val colorScheme = darkColorScheme(
        primary = SpotifyGreen,
        onPrimary = Color(0xFF0A0A0A),
        secondary = auraPalette.secondaryGlow,
        onSecondary = Color.White,
        background = ObsidianBase,
        onBackground = TextPrimary,
        surface = ObsidianSurface,
        onSurface = TextPrimary,
        surfaceVariant = ObsidianElevated,
        onSurfaceVariant = TextSecondary,
        outline = DividerSubtle
    )

    CompositionLocalProvider(LocalAuraPalette provides auraPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AuraTypography,
            content = content
        )
    }
}
