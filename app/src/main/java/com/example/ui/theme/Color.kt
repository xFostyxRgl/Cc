package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// ChatX Futuristic Neon Dark Palette (Default)
val ObsidianBlack = Color(0xFF07050E)
val CosmicVoid = Color(0xFF0E091A)
val DeepPurpleSurface = Color(0xFF17102B)
val ElevatedPurpleCard = Color(0xFF21173C)
val PurpleBorder = Color(0xFF372863)

val ElectricCyan = Color(0xFF00E5FF)
val NeonViolet = Color(0xFF9333EA)
val NeonMagenta = Color(0xFFEC4899)
val NeonBlue = Color(0xFF3B82F6)
val SoftLavender = Color(0xFFC4B5FD)
val MutedSlate = Color(0xFF94A3B8)
val PureWhite = Color(0xFFF8FAFC)
val OnlineEmerald = Color(0xFF22C55E)
val AlertRed = Color(0xFFEF4444)
val AmberGlow = Color(0xFFF59E0B)

// Light Theme Palette
val LightCanvas = Color(0xFFF6F5FC)
val LightSurface = Color(0xFFFFFFFF)
val LightCard = Color(0xFFEEEAF9)
val LightInk = Color(0xFF130B24)
val LightMuted = Color(0xFF5B5270)
val LightBorder = Color(0xFFD8D0F0)

val ChatXPrimaryGradient = Brush.linearGradient(
    colors = listOf(ElectricCyan, NeonViolet, NeonMagenta)
)

val ChatXButtonGradient = Brush.horizontalGradient(
    colors = listOf(NeonViolet, NeonMagenta)
)

val ChatXBumpOrbGradient = Brush.linearGradient(
    colors = listOf(ElectricCyan, NeonBlue, NeonViolet, NeonMagenta)
)

val ChatXStoryRingGradient = Brush.sweepGradient(
    colors = listOf(ElectricCyan, NeonViolet, NeonMagenta, ElectricCyan)
)
