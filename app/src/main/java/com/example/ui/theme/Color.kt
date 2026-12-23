package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Brand accent colors
val BrowsonRed = Color(0xFFE53935)
val BrowsonBlue = Color(0xFF2563EB)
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

val SpeedDialAddBgLight = Color(0xFFDBEAFE)
val SpeedDialAddBgDark = Color(0xFF172554)
val SpeedDialAddBgAmoled = Color(0xFF0F1D3A)
val SpeedDialAddIconDark = Color(0xFF60A5FA)

val ClearDataRedLight = Color(0xFFDC2626)
val ClearDataRedDark = Color(0xFFF87171)
val ClearDataBgLight = Color(0xFFFEE2E2)
val ClearDataBgDark = Color(0xFF3A1C20)
val ClearDataBgAmoled = Color(0xFF2A1014)

val BookmarkAddBgLight = Color(0xFFD1FAE5)
val BookmarkAddBgDark = Color(0xFF1B2D24)
val BookmarkAddBgAmoled = Color(0xFF082215)
val BookmarkAddIconDark = Color(0xFF34D399)

val ThemeAutoIconLight = Color(0xFF4F46E5)
val ThemeAutoIconDark = Color(0xFFA5B4FC)
val ThemeAutoBgLight = Color(0xFFE0E7FF)
val ThemeAutoBgDark = Color(0xFF1F2442)
val ThemeAutoBgAmoled = Color(0xFF14162B)

val ThemeMoonIconDark = Color(0xFFC7D2FE)
val ThemeMoonBgDark = Color(0xFF1E263D)
val ThemeMoonBgAmoled = Color(0xFF141828)

val ThemeSunIconLight = Color(0xFFF59E0B)
val ThemeSunBgLight = Color(0xFFFEF3C7)

val SettingsIconLight = Color(0xFF64748B)
val SettingsIconDark = Color(0xFF9CA3AF)
val SettingsIconBgLight = Color(0xFFF1F5F9)
val SettingsIconBgDark = Color(0xFF272B35)
val SettingsIconBgAmoled = Color(0xFF1C1C1F)

data class UiTierPalette(
    val background: Color,
    val backgroundEnd: Color? = null,
    val surface: Color,
    val surfaceVariant: Color,
    val cardBg: Color,
    val cardBorder: Color,
    val searchBarBg: Color,
    val searchBarBorder: Color,
    val iconBg: Color,
    val iconBorder: Color,
    val toolbarBg: Color,
    val toolbarBorder: Color,
    val primary: Color,
    val secondary: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val speedDialAddBg: Color,
    val bookmarkAddBg: Color
)

// 1. LITE — Cool Slate & Crisp Teal (2 GB RAM: clean, sharp, flat, super fast)
val LiteLightPalette = UiTierPalette(
    background = Color(0xFFF2F5F7),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE6EDF1),
    cardBg = Color(0xFFFFFFFF),
    cardBorder = Color(0xFFD6E0E7),
    searchBarBg = Color(0xFFFFFFFF),
    searchBarBorder = Color(0xFFCCD8E0),
    iconBg = Color(0xFFEAF1F4),
    iconBorder = Color(0xFFD4E0E7),
    toolbarBg = Color(0xFFF9FBFC),
    toolbarBorder = Color(0xFFD4DFE6),
    primary = Color(0xFF00796B),
    secondary = Color(0xFF0284C7),
    onSurface = Color(0xFF0F1D24),
    onSurfaceVariant = Color(0xFF475B66),
    speedDialAddBg = Color(0xFFDFF4F2),
    bookmarkAddBg = Color(0xFFE0F2FE)
)

val LiteDarkPalette = UiTierPalette(
    background = Color(0xFF10161B),
    surface = Color(0xFF161E26),
    surfaceVariant = Color(0xFF1F2A35),
    cardBg = Color(0xFF161E26),
    cardBorder = Color(0xFF25323E),
    searchBarBg = Color(0xFF1B242E),
    searchBarBorder = Color(0xFF2B3A47),
    iconBg = Color(0xFF1F2B36),
    iconBorder = Color(0xFF2E3E4C),
    toolbarBg = Color(0xFF141C23),
    toolbarBorder = Color(0xFF25323E),
    primary = Color(0xFF2DD4BF),
    secondary = Color(0xFF38BDF8),
    onSurface = Color(0xFFE8F1F5),
    onSurfaceVariant = Color(0xFF93A8B5),
    speedDialAddBg = Color(0xFF142E2B),
    bookmarkAddBg = Color(0xFF142938)
)

// 2. BALANCE (Lite ↔ Normal) — Nordic Sage-Linen & Emerald-Amber (2 GB+ RAM)
val LiteBalanceLightPalette = UiTierPalette(
    background = Color(0xFFEFF5F1),
    surface = Color(0xFFFAFDFB),
    surfaceVariant = Color(0xFFE0ECE5),
    cardBg = Color(0xFFFAFDFB),
    cardBorder = Color(0xFFD0E1D7),
    searchBarBg = Color(0xFFFFFFFF),
    searchBarBorder = Color(0xFFC5DACD),
    iconBg = Color(0xFFE4F1EA),
    iconBorder = Color(0xFFC9DFD3),
    toolbarBg = Color(0xFFF6FBF8),
    toolbarBorder = Color(0xFFCEE0D6),
    primary = Color(0xFF047857),
    secondary = Color(0xFFD97706),
    onSurface = Color(0xFF10221A),
    onSurfaceVariant = Color(0xFF435D52),
    speedDialAddBg = Color(0xFFDCF5E9),
    bookmarkAddBg = Color(0xFFFEF3C7)
)

val LiteBalanceDarkPalette = UiTierPalette(
    background = Color(0xFF0F1714),
    surface = Color(0xFF15211C),
    surfaceVariant = Color(0xFF1E2F28),
    cardBg = Color(0xFF15211C),
    cardBorder = Color(0xFF253A31),
    searchBarBg = Color(0xFF192822),
    searchBarBorder = Color(0xFF2B4238),
    iconBg = Color(0xFF1D2F27),
    iconBorder = Color(0xFF2C453B),
    toolbarBg = Color(0xFF131E19),
    toolbarBorder = Color(0xFF253A31),
    primary = Color(0xFF34D399),
    secondary = Color(0xFFFBBF24),
    onSurface = Color(0xFFEAF5F0),
    onSurfaceVariant = Color(0xFF93AFA3),
    speedDialAddBg = Color(0xFF153226),
    bookmarkAddBg = Color(0xFF312814)
)

// 3. NORMAL — Modern Pearl-Indigo & Royal Blue (3 GB+ RAM)
val NormalLightPalette = UiTierPalette(
    background = Color(0xFFF4F6FB),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE8EDF7),
    cardBg = Color(0xFFFFFFFF),
    cardBorder = Color(0xFFDCE3F0),
    searchBarBg = Color(0xFFFFFFFF),
    searchBarBorder = Color(0xFFD0D9EC),
    iconBg = Color(0xFFEEF2FA),
    iconBorder = Color(0xFFD5DDF0),
    toolbarBg = Color(0xFFFAFBFD),
    toolbarBorder = Color(0xFFDCE3F0),
    primary = Color(0xFF2563EB),
    secondary = Color(0xFF0D9488),
    onSurface = Color(0xFF0F172A),
    onSurfaceVariant = Color(0xFF475569),
    speedDialAddBg = Color(0xFFDBEAFE),
    bookmarkAddBg = Color(0xFFCCFBF1)
)

val NormalDarkPalette = UiTierPalette(
    background = Color(0xFF0D111A),
    surface = Color(0xFF141B29),
    surfaceVariant = Color(0xFF1E273B),
    cardBg = Color(0xFF141B29),
    cardBorder = Color(0xFF243047),
    searchBarBg = Color(0xFF182032),
    searchBarBorder = Color(0xFF2A3854),
    iconBg = Color(0xFF1C263B),
    iconBorder = Color(0xFF2C3B58),
    toolbarBg = Color(0xFF121825),
    toolbarBorder = Color(0xFF243047),
    primary = Color(0xFF60A5FA),
    secondary = Color(0xFF2DD4BF),
    onSurface = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF9AA7BC),
    speedDialAddBg = Color(0xFF182842),
    bookmarkAddBg = Color(0xFF132E30)
)

// 4. BALANCE (Normal ↔ High) — Iris-Lavender Mist & Vivid Violet (3 GB+ RAM)
val HighBalanceLightPalette = UiTierPalette(
    background = Color(0xFFF3F0FA),
    backgroundEnd = Color(0xFFEBE6F7),
    surface = Color(0xFFFCFAFF),
    surfaceVariant = Color(0xFFE7E0F6),
    cardBg = Color(0xFFFCFAFF),
    cardBorder = Color(0xFFDAD0F0),
    searchBarBg = Color(0xFFFFFFFF),
    searchBarBorder = Color(0xFFCFC3EA),
    iconBg = Color(0xFFEDE6FA),
    iconBorder = Color(0xFFD4C8EE),
    toolbarBg = Color(0xFFFAF7FF),
    toolbarBorder = Color(0xFFD4C8EE),
    primary = Color(0xFF7C3AED),
    secondary = Color(0xFF0284C7),
    onSurface = Color(0xFF1B1433),
    onSurfaceVariant = Color(0xFF564A73),
    speedDialAddBg = Color(0xFFEDE9FE),
    bookmarkAddBg = Color(0xFFE0F2FE)
)

val HighBalanceDarkPalette = UiTierPalette(
    background = Color(0xFF110E1D),
    backgroundEnd = Color(0xFF181229),
    surface = Color(0xFF1A152C),
    surfaceVariant = Color(0xFF251E3E),
    cardBg = Color(0xFF1A152C),
    cardBorder = Color(0xFF332952),
    searchBarBg = Color(0xFF211A37),
    searchBarBorder = Color(0xFF3B305E),
    iconBg = Color(0xFF261E41),
    iconBorder = Color(0xFF3E3363),
    toolbarBg = Color(0xFF1D1731),
    toolbarBorder = Color(0xFF3B305E),
    primary = Color(0xFFA78BFA),
    secondary = Color(0xFF38BDF8),
    onSurface = Color(0xFFF3EEFF),
    onSurfaceVariant = Color(0xFFA89CC4),
    speedDialAddBg = Color(0xFF2D1F4D),
    bookmarkAddBg = Color(0xFF142A40)
)

// 5. HIGH — Warm Ivory-Champagne / Velvet Espresso & Crimson-Gold (Flagship)
val HighLightPalette = UiTierPalette(
    background = Color(0xFFFAF4EE),
    backgroundEnd = Color(0xFFF1E5DC),
    surface = Color(0xFFFFFDFB),
    surfaceVariant = Color(0xFFF4E6DF),
    cardBg = Color(0xFFFFFDFB),
    cardBorder = Color(0xFFE8D3CA),
    searchBarBg = Color(0xFFFFFFFF),
    searchBarBorder = Color(0xFFE3C8BD),
    iconBg = Color(0xFFFCEAE6),
    iconBorder = Color(0xFFEACFC5),
    toolbarBg = Color(0xFFFFFBF8),
    toolbarBorder = Color(0xFFE3C8BD),
    primary = Color(0xFFE11D48),
    secondary = Color(0xFFB45309),
    onSurface = Color(0xFF231214),
    onSurfaceVariant = Color(0xFF6B4D50),
    speedDialAddBg = Color(0xFFFFE4E6),
    bookmarkAddBg = Color(0xFFFEF3C7)
)

val HighDarkPalette = UiTierPalette(
    background = Color(0xFF140B10),
    backgroundEnd = Color(0xFF1F1119),
    surface = Color(0xFF21131B),
    surfaceVariant = Color(0xFF2F1B27),
    cardBg = Color(0xFF21131B),
    cardBorder = Color(0xFF432836),
    searchBarBg = Color(0xFF281721),
    searchBarBorder = Color(0xFF4F2F40),
    iconBg = Color(0xFF331C28),
    iconBorder = Color(0xFF533142),
    toolbarBg = Color(0xFF261620),
    toolbarBorder = Color(0xFF4E2F3F),
    primary = Color(0xFFFB7185),
    secondary = Color(0xFFFBBF24),
    onSurface = Color(0xFFFFF1F2),
    onSurfaceVariant = Color(0xFFC4A0AC),
    speedDialAddBg = Color(0xFF3F1725),
    bookmarkAddBg = Color(0xFF382714)
)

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
    NormalColorPreset("lime", "Lime Mint", Color(0xFF84CC16), 0xFF84CC16),
    NormalColorPreset("crimson", "Crimson Berry", Color(0xFFBE123C), 0xFFBE123C),
    NormalColorPreset("sky", "Sky Azure", Color(0xFF0EA5E9), 0xFF0EA5E9),
    NormalColorPreset("teal", "Ocean Teal", Color(0xFF0D9488), 0xFF0D9488),
    NormalColorPreset("fuchsia", "Fuchsia Pop", Color(0xFFD946EF), 0xFFD946EF),
    NormalColorPreset("coral", "Sunset Coral", Color(0xFFFF6B6B), 0xFFFF6B6B),
    NormalColorPreset("bronze", "Warm Bronze", Color(0xFFB45309), 0xFFB45309),
    NormalColorPreset("forest", "Forest Pine", Color(0xFF15803D), 0xFF15803D),
    NormalColorPreset("navy", "Cobalt Navy", Color(0xFF1D4ED8), 0xFF1D4ED8),
    NormalColorPreset("orchid", "Orchid Plum", Color(0xFF9333EA), 0xFF9333EA),
    NormalColorPreset("slate", "Slate Steel", Color(0xFF475569), 0xFF475569)
)
