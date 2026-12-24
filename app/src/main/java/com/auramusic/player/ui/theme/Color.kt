package com.auramusic.player.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Editorial Monochrome Chameleon surfaces (100% opaque, deep obsidian, graphite & warm ivory)
val ObsidianBase = Color(0xFF0E0E10)
val ObsidianSurface = Color(0xFF161619)
val ObsidianCard = Color(0xFF1B1B1F)
val ObsidianElevated = Color(0xFF222227)
val SurfacePill = Color(0xFF29292F)

val GlassSurface = Color(0xFF242429)
val GlassBorder = Color(0x18FFFFFF)
val DividerSubtle = Color(0x12FFFFFF)

val TextPrimary = Color(0xFFF6F5F1)
val TextSecondary = Color(0xFFA6A6AE)
val TextMuted = Color(0xFF6E6E77)

// Pure luxury monochrome accent when idle or playing black-and-white album art
val AuraIvory = Color(0xFFF2F0EA)
val AuraSilver = Color(0xFFD5D4CE)

// Live Chameleon Accent: morphs smoothly to the currently playing album cover's pastel tone
val AuraAccent: Color
    @Composable
    get() = LocalAuraPalette.current.primaryAccent

val SoftSlate = Color(0xFF22242A)
val SoftWarm = Color(0xFF2A2321)
val SoftIndigo = Color(0xFF21232C)
val SoftTeal = Color(0xFF1D2727)
