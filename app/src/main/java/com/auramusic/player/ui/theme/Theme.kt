package com.auramusic.player.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class AuraPalette(
    val primaryAccent: Color = AuraIvory,
    val ambientGlow: Color = Color(0xFF282A34),
    val secondaryAmbientGlow: Color = Color(0xFF1F222B),
    val secondaryGlow: Color = Color(0xFF1D1D22),
    val deepBackdrop: Color = Color(0xFF1E2026)
)

val LocalAuraPalette = staticCompositionLocalOf { AuraPalette() }

@Composable
fun AuraMusicTheme(
    auraPalette: AuraPalette = AuraPalette(),
    content: @Composable () -> Unit
) {
    val colorScheme = darkColorScheme(
        primary = auraPalette.primaryAccent,
        onPrimary = ObsidianBase,
        secondary = auraPalette.secondaryGlow,
        onSecondary = TextPrimary,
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
