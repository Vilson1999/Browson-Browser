package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Brand accent colors
val BrowsonRed = Color(0xFFE53935)
val BrowsonBlue = Color(0xFF2563EB)
val BrowsonGreen = Color(0xFF10B981)

// Default Incognito mode purple accent colors
val IncognitoPurpleLight = Color(0xFF7C3AED)
val IncognitoPurpleDark = Color(0xFFA855F7)
val IncognitoPurpleSecondaryLight = Color(0xFF9333EA)
val IncognitoPurpleSecondaryDark = Color(0xFFD8B4FE)
val IncognitoBarBgLight = Color(0xFFEDE9FE)
val IncognitoBarBgDark = Color(0xFF2E1065)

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

// 2. BALANCE (Lite ↔ Normal) — Warm Sand & Amber Gold (2 GB+ RAM)
val LiteBalanceLightPalette = UiTierPalette(
    background = Color(0xFFFAF6EE),
    surface = Color(0xFFFFFDF9),
    surfaceVariant = Color(0xFFF1E8D6),
    cardBg = Color(0xFFFFFDF9),
    cardBorder = Color(0xFFE6D7BE),
    searchBarBg = Color(0xFFFFFFFF),
    searchBarBorder = Color(0xFFDCC9A9),
    iconBg = Color(0xFFF7EBD6),
    iconBorder = Color(0xFFE4D0AE),
    toolbarBg = Color(0xFFFDF9F2),
    toolbarBorder = Color(0xFFE2D1B4),
    primary = Color(0xFFB45309),
    secondary = Color(0xFFD97706),
    onSurface = Color(0xFF261A0A),
    onSurfaceVariant = Color(0xFF665134),
    speedDialAddBg = Color(0xFFFEF3C7),
    bookmarkAddBg = Color(0xFFFDE68A)
)

val LiteBalanceDarkPalette = UiTierPalette(
    background = Color(0xFF17120B),
    surface = Color(0xFF211A10),
    surfaceVariant = Color(0xFF2F2517),
    cardBg = Color(0xFF211A10),
    cardBorder = Color(0xFF3E301D),
    searchBarBg = Color(0xFF271F13),
    searchBarBorder = Color(0xFF473722),
    iconBg = Color(0xFF2E2416),
    iconBorder = Color(0xFF4B3A24),
    toolbarBg = Color(0xFF1C160E),
    toolbarBorder = Color(0xFF3E301D),
    primary = Color(0xFFFBBF24),
    secondary = Color(0xFFF59E0B),
    onSurface = Color(0xFFFCF6EB),
    onSurfaceVariant = Color(0xFFC2B193),
    speedDialAddBg = Color(0xFF352811),
    bookmarkAddBg = Color(0xFF2C200D)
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

// 4. BALANCE (Normal ↔ High) — Fresh Sage Mist & Emerald Green (3 GB+ RAM)
val HighBalanceLightPalette = UiTierPalette(
    background = Color(0xFFEFF7F2),
    backgroundEnd = Color(0xFFE2F1E8),
    surface = Color(0xFFFBFEFC),
    surfaceVariant = Color(0xFFDCEEE3),
    cardBg = Color(0xFFFBFEFC),
    cardBorder = Color(0xFFC8E2D2),
    searchBarBg = Color(0xFFFFFFFF),
    searchBarBorder = Color(0xFFBADBC7),
    iconBg = Color(0xFFE2F4E9),
    iconBorder = Color(0xFFC1DFCD),
    toolbarBg = Color(0xFFF6FCF8),
    toolbarBorder = Color(0xFFC5E0D0),
    primary = Color(0xFF059669),
    secondary = Color(0xFF16A34A),
    onSurface = Color(0xFF0E241A),
    onSurfaceVariant = Color(0xFF3F5E4F),
    speedDialAddBg = Color(0xFFD1FAE5),
    bookmarkAddBg = Color(0xFFDCFCE7)
)

val HighBalanceDarkPalette = UiTierPalette(
    background = Color(0xFF0B1611),
    backgroundEnd = Color(0xFF102119),
    surface = Color(0xFF13241C),
    surfaceVariant = Color(0xFF1C3328),
    cardBg = Color(0xFF13241C),
    cardBorder = Color(0xFF264536),
    searchBarBg = Color(0xFF182C23),
    searchBarBorder = Color(0xFF2D5040),
    iconBg = Color(0xFF1C3529),
    iconBorder = Color(0xFF315644),
    toolbarBg = Color(0xFF14271E),
    toolbarBorder = Color(0xFF2A4A3B),
    primary = Color(0xFF34D399),
    secondary = Color(0xFF4ADE80),
    onSurface = Color(0xFFECFDF5),
    onSurfaceVariant = Color(0xFF91B8A5),
    speedDialAddBg = Color(0xFF143A2A),
    bookmarkAddBg = Color(0xFF153624)
)

// 5. HIGH — Warm Rose-Ivory / Velvet Espresso & Crimson Red (Flagship)
val HighLightPalette = UiTierPalette(
    background = Color(0xFFFAF2F2),
    backgroundEnd = Color(0xFFF2E2E2),
    surface = Color(0xFFFFFCFC),
    surfaceVariant = Color(0xFFF5E3E3),
    cardBg = Color(0xFFFFFCFC),
    cardBorder = Color(0xFFE9CCCC),
    searchBarBg = Color(0xFFFFFFFF),
    searchBarBorder = Color(0xFFE2BEBE),
    iconBg = Color(0xFFFBE6E6),
    iconBorder = Color(0xFFEAC7C7),
    toolbarBg = Color(0xFFFFF8F8),
    toolbarBorder = Color(0xFFE3C2C2),
    primary = Color(0xFFDC2626),
    secondary = Color(0xFF991B1B),
    onSurface = Color(0xFF261010),
    onSurfaceVariant = Color(0xFF6B4747),
    speedDialAddBg = Color(0xFFFEE2E2),
    bookmarkAddBg = Color(0xFFFECACA)
)

val HighDarkPalette = UiTierPalette(
    background = Color(0xFF160B0B),
    backgroundEnd = Color(0xFF221111),
    surface = Color(0xFF241313),
    surfaceVariant = Color(0xFF331B1B),
    cardBg = Color(0xFF241313),
    cardBorder = Color(0xFF472828),
    searchBarBg = Color(0xFF2C1717),
    searchBarBorder = Color(0xFF542F2F),
    iconBg = Color(0xFF371C1C),
    iconBorder = Color(0xFF593131),
    toolbarBg = Color(0xFF281515),
    toolbarBorder = Color(0xFF522E2E),
    primary = Color(0xFFF87171),
    secondary = Color(0xFFEF4444),
    onSurface = Color(0xFFFEF2F2),
    onSurfaceVariant = Color(0xFFC9A0A0),
    speedDialAddBg = Color(0xFF421818),
    bookmarkAddBg = Color(0xFF361414)
)

data class UiGradientPreset(
    val id: String,
    val name: String,
    val colors: List<Color>,
    val lightColors: List<Color>,
    val darkColors: List<Color>
) {
    fun colorsFor(isDark: Boolean): List<Color> = if (isDark) darkColors else lightColors
}

val UiGradientPresets = listOf(
    UiGradientPreset(
        id = "sunset_glow",
        name = "Coral",
        colors = listOf(Color(0xFFFF6E8A), Color(0xFFFFC09F)),
        lightColors = listOf(Color(0xFFFFE0E6), Color(0xFFFFECE0), Color(0xFFFFF3EB)),
        darkColors = listOf(Color(0xFF36111B), Color(0xFF331E12), Color(0xFF261015))
    ),
    UiGradientPreset(
        id = "ocean_breeze",
        name = "Cobalt",
        colors = listOf(Color(0xFF0039CB), Color(0xFF2979FF)),
        lightColors = listOf(Color(0xFFD9E6FF), Color(0xFFDDEEFF), Color(0xFFE8F0FF)),
        darkColors = listOf(Color(0xFF091538), Color(0xFF0E2240), Color(0xFF08122E))
    ),
    UiGradientPreset(
        id = "aurora_sky",
        name = "Cyan",
        colors = listOf(Color(0xFF00E5FF), Color(0xFF84FFFF)),
        lightColors = listOf(Color(0xFFCCF9FF), Color(0xFFDEFCFF), Color(0xFFE8FDFF)),
        darkColors = listOf(Color(0xFF062B30), Color(0xFF08343A), Color(0xFF052226))
    ),
    UiGradientPreset(
        id = "cosmic_violet",
        name = "Violet",
        colors = listOf(Color(0xFF5E00FF), Color(0xFF8C52FF)),
        lightColors = listOf(Color(0xFFECE0FF), Color(0xFFF2EAFF), Color(0xFFE7D9FF)),
        darkColors = listOf(Color(0xFF220A3D), Color(0xFF2A1242), Color(0xFF1A0730))
    ),
    UiGradientPreset(
        id = "emerald_mint",
        name = "Emerald",
        colors = listOf(Color(0xFF007A3D), Color(0xFF00C853)),
        lightColors = listOf(Color(0xFFCEF5DF), Color(0xFFDAF7E6), Color(0xFFE3FAED)),
        darkColors = listOf(Color(0xFF072B1A), Color(0xFF0B331F), Color(0xFF052113))
    ),
    UiGradientPreset(
        id = "midnight_neon",
        name = "Teal",
        colors = listOf(Color(0xFF003D44), Color(0xFF006970)),
        lightColors = listOf(Color(0xFFCEE4E6), Color(0xFFD9ECEE), Color(0xFFE6F3F5)),
        darkColors = listOf(Color(0xFF061E21), Color(0xFF09292E), Color(0xFF05171A))
    ),
    UiGradientPreset(
        id = "amber_sunrise",
        name = "Gold",
        colors = listOf(Color(0xFFFFE600), Color(0xFFFFF59D)),
        lightColors = listOf(Color(0xFFFFF7C2), Color(0xFFFFFADB), Color(0xFFFFF5B8)),
        darkColors = listOf(Color(0xFF332B06), Color(0xFF38300A), Color(0xFF262004))
    ),
    UiGradientPreset(
        id = "rose_quartz",
        name = "Rose",
        colors = listOf(Color(0xFFFF80AB), Color(0xFFF8BBD0)),
        lightColors = listOf(Color(0xFFFFD8EB), Color(0xFFFFE3F0), Color(0xFFFFEDF5)),
        darkColors = listOf(Color(0xFF360A21), Color(0xFF3B1028), Color(0xFF290719))
    ),
    UiGradientPreset(
        id = "cyberpunk_blaze",
        name = "Crimson",
        colors = listOf(Color(0xFFD50000), Color(0xFFFF1744)),
        lightColors = listOf(Color(0xFFFFD6D6), Color(0xFFFFE0E4), Color(0xFFFFEBEE)),
        darkColors = listOf(Color(0xFF330808), Color(0xFF380B10), Color(0xFF260505))
    ),
    UiGradientPreset(
        id = "slate_mystic",
        name = "Slate",
        colors = listOf(Color(0xFF607D8B), Color(0xFFB0BEC5)),
        lightColors = listOf(Color(0xFFDCE2E6), Color(0xFFE4E9EC), Color(0xFFEEF1F3)),
        darkColors = listOf(Color(0xFF141A1D), Color(0xFF1B2327), Color(0xFF0F1417))
    ),
    UiGradientPreset(
        id = "tangerine_pop",
        name = "Orange",
        colors = listOf(Color(0xFFFF5500), Color(0xFFFF9100)),
        lightColors = listOf(Color(0xFFFFE5CC), Color(0xFFFFEFDC), Color(0xFFFFF4E5)),
        darkColors = listOf(Color(0xFF361C06), Color(0xFF3B220A), Color(0xFF291404))
    ),
    UiGradientPreset(
        id = "lime_spark",
        name = "Lime",
        colors = listOf(Color(0xFF64DD17), Color(0xFFB2FF59)),
        lightColors = listOf(Color(0xFFE6FCC8), Color(0xFFEEFFD6), Color(0xFFF3FFE0)),
        darkColors = listOf(Color(0xFF1B3008), Color(0xFF22380B), Color(0xFF142405))
    ),
    UiGradientPreset(
        id = "magenta_pulse",
        name = "Magenta",
        colors = listOf(Color(0xFFFF0099), Color(0xFFFF40C6)),
        lightColors = listOf(Color(0xFFF5D9FF), Color(0xFFFDE0F3), Color(0xFFFFF0FA)),
        darkColors = listOf(Color(0xFF330521), Color(0xFF3B0D2E), Color(0xFF260419))
    ),
    UiGradientPreset(
        id = "bronze_desert",
        name = "Sand",
        colors = listOf(Color(0xFFB89365), Color(0xFFE2C9A2)),
        lightColors = listOf(Color(0xFFF0E5D5), Color(0xFFF5ECDF), Color(0xFFFAF4EB)),
        darkColors = listOf(Color(0xFF291F12), Color(0xFF332717), Color(0xFF1F170D))
    ),
    UiGradientPreset(
        id = "olive_canopy",
        name = "Olive",
        colors = listOf(Color(0xFF6B7A14), Color(0xFFA4B837)),
        lightColors = listOf(Color(0xFFEBF0CC), Color(0xFFF1F5DA), Color(0xFFF5F8E3)),
        darkColors = listOf(Color(0xFF1D2207), Color(0xFF262C0A), Color(0xFF151904))
    ),
    UiGradientPreset(
        id = "copper_espresso",
        name = "Cocoa",
        colors = listOf(Color(0xFF4A210B), Color(0xFF7A3B18)),
        lightColors = listOf(Color(0xFFE8DCD4), Color(0xFFEFE4DC), Color(0xFFF5ECE6)),
        darkColors = listOf(Color(0xFF1F1008), Color(0xFF29160B), Color(0xFF170B05))
    ),
    UiGradientPreset(
        id = "berry_wine",
        name = "Wine",
        colors = listOf(Color(0xFF5C0029), Color(0xFF9B0047)),
        lightColors = listOf(Color(0xFFF2D3DF), Color(0xFFF7DFE8), Color(0xFFFAEAF0)),
        darkColors = listOf(Color(0xFF290612), Color(0xFF330A1A), Color(0xFF1F040E))
    ),
    UiGradientPreset(
        id = "steel_nordic",
        name = "Sky",
        colors = listOf(Color(0xFF64B5F6), Color(0xFFBBDEFB)),
        lightColors = listOf(Color(0xFFDAEFFF), Color(0xFFE6F4FF), Color(0xFFF0F8FF)),
        darkColors = listOf(Color(0xFF0E2336), Color(0xFF142E47), Color(0xFF0A1B29))
    ),
    UiGradientPreset(
        id = "mint_glacier",
        name = "Mint",
        colors = listOf(Color(0xFF1DE9B6), Color(0xFFA7FFEB)),
        lightColors = listOf(Color(0xFFCFFCF0), Color(0xFFDDFDF4), Color(0xFFEAFFF9)),
        darkColors = listOf(Color(0xFF073026), Color(0xFF0A382C), Color(0xFF05241C))
    ),
    UiGradientPreset(
        id = "charcoal_pearl",
        name = "Indigo",
        colors = listOf(Color(0xFF1A1038), Color(0xFF3D2B7A)),
        lightColors = listOf(Color(0xFFE2DDF0), Color(0xFFEBE7F5), Color(0xFFF2F0F8)),
        darkColors = listOf(Color(0xFF110B26), Color(0xFF181033), Color(0xFF0C081C))
    )
)

data class NormalColorPreset(val id: String, val name: String, val color: Color, val colorHex: Long)

val NormalColorPresets = listOf(
    NormalColorPreset("red", "Red", Color(0xFFE51C23), 0xFFE51C23),
    NormalColorPreset("maroon", "Maroon", Color(0xFF5A001E), 0xFF5A001E),
    NormalColorPreset("blush", "Blush", Color(0xFFFF91A4), 0xFFFF91A4),
    NormalColorPreset("orange", "Orange", Color(0xFFFF5D00), 0xFFFF5D00),
    NormalColorPreset("sand", "Sand", Color(0xFFDEC497), 0xFFDEC497),
    NormalColorPreset("yellow", "Yellow", Color(0xFFFFF200), 0xFFFFF200),
    NormalColorPreset("lime", "Lime", Color(0xFF76FF03), 0xFF76FF03),
    NormalColorPreset("green", "Green", Color(0xFF006B2E), 0xFF006B2E),
    NormalColorPreset("mint", "Mint", Color(0xFF69F0AE), 0xFF69F0AE),
    NormalColorPreset("olive", "Olive", Color(0xFF7D7A1E), 0xFF7D7A1E),
    NormalColorPreset("teal", "Teal", Color(0xFF004D56), 0xFF004D56),
    NormalColorPreset("cyan", "Cyan", Color(0xFF00E5FF), 0xFF00E5FF),
    NormalColorPreset("sky", "Sky", Color(0xFF90CAF9), 0xFF90CAF9),
    NormalColorPreset("blue", "Blue", Color(0xFF0039CB), 0xFF0039CB),
    NormalColorPreset("purple", "Purple", Color(0xFF6A00F4), 0xFF6A00F4),
    NormalColorPreset("plum", "Plum", Color(0xFF280540), 0xFF280540),
    NormalColorPreset("lavender", "Lavender", Color(0xFFD1B3FF), 0xFFD1B3FF),
    NormalColorPreset("pink", "Pink", Color(0xFFFF0099), 0xFFFF0099),
    NormalColorPreset("brown", "Brown", Color(0xFF5D2E0C), 0xFF5D2E0C),
    NormalColorPreset("gray", "Gray", Color(0xFF788791), 0xFF788791)
)

private fun rgbToCieLab(r8: Double, g8: Double, b8: Double): Triple<Double, Double, Double> {
    fun linearize(channel: Double): Double {
        val c = (channel / 255.0).coerceIn(0.0, 1.0)
        return if (c <= 0.04045) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
    }
    val r = linearize(r8)
    val g = linearize(g8)
    val b = linearize(b8)
    val x = (r * 0.4124564 + g * 0.3575761 + b * 0.1804375) / 0.95047
    val y = (r * 0.2126729 + g * 0.7151522 + b * 0.0721750) / 1.00000
    val z = (r * 0.0193339 + g * 0.1191920 + b * 0.9503041) / 1.08883
    fun f(t: Double): Double = if (t > 0.008856) Math.cbrt(t) else (7.787 * t) + (16.0 / 116.0)
    val fy = f(y)
    return Triple(116.0 * fy - 16.0, 500.0 * (f(x) - fy), 200.0 * (fy - f(z)))
}

private fun chromaticLabDistance(
    lab1: Triple<Double, Double, Double>,
    lab2: Triple<Double, Double, Double>
): Double {
    val dL = (lab1.first - lab2.first) * 0.5
    val da = (lab1.second - lab2.second) * 1.3
    val db = (lab1.third - lab2.third) * 1.3
    return dL * dL + da * da + db * db
}

private fun argbHexToLab(colorHex: Long): Triple<Double, Double, Double> {
    val r = ((colorHex shr 16) and 0xFF).toDouble()
    val g = ((colorHex shr 8) and 0xFF).toDouble()
    val b = (colorHex and 0xFF).toDouble()
    return rgbToCieLab(r, g, b)
}

private fun composeColorToLab(color: Color): Triple<Double, Double, Double> =
    rgbToCieLab(color.red * 255.0, color.green * 255.0, color.blue * 255.0)

fun findClosestNormalColorPreset(targetColorHex: Long): NormalColorPreset {
    val targetLab = argbHexToLab(targetColorHex)
    return NormalColorPresets.minByOrNull { preset ->
        chromaticLabDistance(targetLab, argbHexToLab(preset.colorHex))
    } ?: NormalColorPresets.first()
}

fun findClosestGradientPreset(targetColorHex: Long): UiGradientPreset {
    val targetLab = argbHexToLab(targetColorHex)
    return UiGradientPresets.minByOrNull { preset ->
        val avgR = preset.colors.map { it.red * 255.0 }.average()
        val avgG = preset.colors.map { it.green * 255.0 }.average()
        val avgB = preset.colors.map { it.blue * 255.0 }.average()
        val avgDist = chromaticLabDistance(targetLab, rgbToCieLab(avgR, avgG, avgB))
        val minStopDist = preset.colors.minOf { chromaticLabDistance(targetLab, composeColorToLab(it)) }
        minOf(avgDist, minStopDist)
    } ?: UiGradientPresets.first()
}
