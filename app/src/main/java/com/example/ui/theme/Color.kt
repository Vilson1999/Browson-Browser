package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Brand accent colors
val BrowsonRed = Color(0xFFE53935)
val BrowsonGreen = Color(0xFF10B981)

// Clean neutral surface base used in sheets and wallpaper presets
val NinetyFivePercentWhite = Color(0xFFF4F6FA)
val EightyPercentWhite = NinetyFivePercentWhite

// Dark palette (Crisp flat charcoal-slate for fast contrast & low glare)
val DarkBackground = Color(0xFF0D1017)
val DarkSurface = Color(0xFF151A24)
val DarkSurfaceVariant = Color(0xFF1E2533)
val DarkOnSurface = Color(0xFFF1F5F9)
val DarkOnSurfaceVariant = Color(0xFF9CA3B5)
val DarkOutline = Color(0xFF252D3D)

// Light palette (Ultra-clean crisp white & slate canvas)
val LightBackground = Color(0xFFF7F9FC)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFEEF2F7)
val LightOnSurface = Color(0xFF0F172A)
val LightOnSurfaceVariant = Color(0xFF475569)
val LightOutline = Color(0xFFE2E8F0)

// AMOLED palette (True pitch black with crisp hairline contrast)
val AmoledBackground = Color(0xFF000000)
val AmoledSurface = Color(0xFF0A0A0D)
val AmoledSurfaceVariant = Color(0xFF15151A)
val AmoledOnSurface = Color(0xFFFFFFFF)
val AmoledOnSurfaceVariant = Color(0xFFA1A1AA)
val AmoledOutline = Color(0xFF232329)
val AmoledPrimary = Color(0xFFFF3B52)
val AmoledSecondary = Color(0xFF00E676)

// Component-specific theme colors
val SearchBarBgLight = Color(0xFFFFFFFF)
val SearchBarBgDark = Color(0xFF151A24)
val SearchBarBgAmoled = Color(0xFF08080A)

val SearchBarOutlineLight = Color(0xFFDDE3EC)
val SearchBarOutlineDark = Color(0xFF2A3242)
val SearchBarOutlineAmoled = Color(0xFF26262C)

val SectionCardBgLight = Color(0xFFFFFFFF)
val SectionCardBgDark = Color(0xFF151A24)
val SectionCardBgAmoled = Color(0xFF0A0A0D)

val SectionCardOutlineLight = Color(0xFFE4E9F1)
val SectionCardOutlineDark = Color(0xFF252D3D)
val SectionCardOutlineAmoled = Color(0xFF1F1F26)

val SectionIconBgLight = Color(0xFFF1F5F9)
val SectionIconBgDark = Color(0xFF1F2636)
val SectionIconBgAmoled = Color(0xFF16161B)

val SectionIconOutlineLight = Color(0xFFE2E8F0)
val SectionIconOutlineDark = Color(0xFF2E374B)
val SectionIconOutlineAmoled = Color(0xFF26262C)

val SpeedDialAddBgLight = Color(0xFFFEE2E2)
val SpeedDialAddBgDark = Color(0xFF2D1E22)
val SpeedDialAddBgAmoled = Color(0xFF260D10)

val BookmarkAddBgLight = Color(0xFFD1FAE5)
val BookmarkAddBgDark = Color(0xFF1B2D24)
val BookmarkAddBgAmoled = Color(0xFF082215)

data class UiGradientPreset(val id: String, val name: String, val colors: List<Color>)

val UiGradientPresets = listOf(
    UiGradientPreset("sunset_glow", "Sunset Glow", listOf(Color(0xFFFF512F), Color(0xFFDD2476))),
    UiGradientPreset("ocean_breeze", "Ocean Breeze", listOf(Color(0xFF2E3192), Color(0xFF1BFFFF))),
    UiGradientPreset("aurora_sky", "Aurora Sky", listOf(Color(0xFF00C9FF), Color(0xFF92FE9D))),
    UiGradientPreset("cosmic_violet", "Cosmic Violet", listOf(Color(0xFF654EA3), Color(0xFFEAAFC8))),
    UiGradientPreset("emerald_mint", "Emerald Mint", listOf(Color(0xFF11998E), Color(0xFF38EF7D))),
    UiGradientPreset("midnight_neon", "Midnight Neon", listOf(Color(0xFF0F2027), Color(0xFF203A43), Color(0xFF2C5364))),
    UiGradientPreset("amber_sunrise", "Amber Sunrise", listOf(Color(0xFFFF8008), Color(0xFFFFC837))),
    UiGradientPreset("rose_quartz", "Rose Quartz", listOf(Color(0xFFFC5C7D), Color(0xFF6A82FB))),
    UiGradientPreset("cyberpunk_blaze", "Cyberpunk", listOf(Color(0xFF8A2387), Color(0xFFE94057), Color(0xFFF27121))),
    UiGradientPreset("slate_mystic", "Slate Mystic", listOf(Color(0xFF243B55), Color(0xFF141E30)))
)

data class NormalColorPreset(val id: String, val name: String, val color: Color, val colorHex: Long)

val NormalColorPresets = listOf(
    NormalColorPreset("red", "Browson Red", Color(0xFFE53935), 0xFFE53935),
    NormalColorPreset("blue", "Royal Blue", Color(0xFF2563EB), 0xFF2563EB),
    NormalColorPreset("green", "Emerald Green", Color(0xFF10B981), 0xFF10B981),
    NormalColorPreset("purple", "Vivid Purple", Color(0xFF8B5CF6), 0xFF8B5CF6),
    NormalColorPreset("amber", "Amber Gold", Color(0xFFF59E0B), 0xFFF59E0B),
    NormalColorPreset("cyan", "Cyan Teal", Color(0xFF06B6D4), 0xFF06B6D4),
    NormalColorPreset("pink", "Magenta Rose", Color(0xFFEC4899), 0xFFEC4899),
    NormalColorPreset("orange", "Deep Orange", Color(0xFFEA580C), 0xFFEA580C),
    NormalColorPreset("indigo", "Electric Indigo", Color(0xFF4F46E5), 0xFF4F46E5),
    NormalColorPreset("lime", "Lime Mint", Color(0xFF84CC16), 0xFF84CC16)
)
