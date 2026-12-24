package com.auramusic.player.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

data class AuraPalette(
    val primaryAccent: Color = AuraIvory,
    val ambientGlow: Color = Color(0xFF282A34),
    val secondaryAmbientGlow: Color = Color(0xFF1F222B),
    val secondaryGlow: Color = Color(0xFF1D1D22),
    val deepBackdrop: Color = Color(0xFF1E2026)
)

val LocalAuraPalette = staticCompositionLocalOf { AuraPalette() }

private val SilentHapticFeedback = object : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}

@Composable
fun AuraMusicTheme(
    auraPalette: AuraPalette = AuraPalette(),
    hapticsEnabled: Boolean = true,
    highContrastText: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemHaptics = LocalHapticFeedback.current
    val effectiveHaptics = remember(hapticsEnabled, systemHaptics) {
        if (hapticsEnabled) systemHaptics else SilentHapticFeedback
    }
    val secondaryText = if (highContrastText) Color(0xFFDADAE0) else TextSecondary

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
        onSurfaceVariant = secondaryText,
        outline = DividerSubtle
    )

    CompositionLocalProvider(
        LocalAuraPalette provides auraPalette,
        LocalHapticFeedback provides effectiveHaptics
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AuraTypography,
            content = content
        )
    }
}
