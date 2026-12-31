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
        name = "Sunset",
        colors = listOf(Color(0xFFFF7E5F), Color(0xFFDD2476)),
        lightColors = listOf(Color(0xFFFFE2DA), Color(0xFFFFD4E1), Color(0xFFFFEFE6)),
        darkColors = listOf(Color(0xFF331814), Color(0xFF361322), Color(0xFF241219))
    ),
    UiGradientPreset(
        id = "ocean_breeze",
        name = "Ocean",
        colors = listOf(Color(0xFF2563EB), Color(0xFF06B6D4)),
        lightColors = listOf(Color(0xFFD6E9FF), Color(0xFFCBF2FC), Color(0xFFE5F1FF)),
        darkColors = listOf(Color(0xFF0F1E3A), Color(0xFF0C2B3A), Color(0xFF0A1A2D))
    ),
    UiGradientPreset(
        id = "aurora_sky",
        name = "Aurora",
        colors = listOf(Color(0xFF00B4DB), Color(0xFF38EF7D)),
        lightColors = listOf(Color(0xFFD3F4FF), Color(0xFFD5F9E7), Color(0xFFE6FAFF)),
        darkColors = listOf(Color(0xFF0C2933), Color(0xFF0E2F23), Color(0xFF092029))
    ),
    UiGradientPreset(
        id = "cosmic_violet",
        name = "Violet",
        colors = listOf(Color(0xFF7C3AED), Color(0xFFEC4899)),
        lightColors = listOf(Color(0xFFEADFFF), Color(0xFFF6DDF0), Color(0xFFF1E7FF)),
        darkColors = listOf(Color(0xFF22153B), Color(0xFF32162F), Color(0xFF1A112D))
    ),
    UiGradientPreset(
        id = "emerald_mint",
        name = "Emerald",
        colors = listOf(Color(0xFF0D9488), Color(0xFF22C55E)),
        lightColors = listOf(Color(0xFFCFF3E6), Color(0xFFDFFAE7), Color(0xFFD8F5EE)),
        darkColors = listOf(Color(0xFF0B2B25), Color(0xFF132F1E), Color(0xFF09211D))
    ),
    UiGradientPreset(
        id = "midnight_neon",
        name = "Teal",
        colors = listOf(Color(0xFF0F4C5C), Color(0xFF2C7DA0)),
        lightColors = listOf(Color(0xFFCFE2EC), Color(0xFFD9ECF2), Color(0xFFE6F1F5)),
        darkColors = listOf(Color(0xFF0D1E26), Color(0xFF142E38), Color(0xFF0F2129))
    ),
    UiGradientPreset(
        id = "amber_sunrise",
        name = "Amber",
        colors = listOf(Color(0xFFF97316), Color(0xFFFACC15)),
        lightColors = listOf(Color(0xFFFFE6C7), Color(0xFFFEF1B8), Color(0xFFFFF5DF)),
        darkColors = listOf(Color(0xFF331F0C), Color(0xFF2F230D), Color(0xFF23180A))
    ),
    UiGradientPreset(
        id = "rose_quartz",
        name = "Rose",
        colors = listOf(Color(0xFFFC5C7D), Color(0xFF6A82FB)),
        lightColors = listOf(Color(0xFFFFDCE6), Color(0xFFE1E2FF), Color(0xFFF8E3F2)),
        darkColors = listOf(Color(0xFF341422), Color(0xFF1B1A3C), Color(0xFF271225))
    ),
    UiGradientPreset(
        id = "cyberpunk_blaze",
        name = "Berry",
        colors = listOf(Color(0xFF9333EA), Color(0xFFE94057), Color(0xFFF27121)),
        lightColors = listOf(Color(0xFFF2DAF7), Color(0xFFFFDCE4), Color(0xFFFFE9DB)),
        darkColors = listOf(Color(0xFF2E1233), Color(0xFF35131F), Color(0xFF301B11))
    ),
    UiGradientPreset(
        id = "slate_mystic",
        name = "Slate",
        colors = listOf(Color(0xFF334155), Color(0xFF64748B)),
        lightColors = listOf(Color(0xFFD6E0EC), Color(0xFFE2E9F3), Color(0xFFECF1F7)),
        darkColors = listOf(Color(0xFF172130), Color(0xFF1E293B), Color(0xFF111824))
    )
)

data class NormalColorPreset(val id: String, val name: String, val color: Color, val colorHex: Long)

val NormalColorPresets = listOf(
    NormalColorPreset("red", "Red", Color(0xFFDC2626), 0xFFDC2626),
    NormalColorPreset("blue", "Blue", Color(0xFF2563EB), 0xFF2563EB),
    NormalColorPreset("yellow", "Yellow", Color(0xFFFACC15), 0xFFFACC15),
    NormalColorPreset("green", "Green", Color(0xFF15803D), 0xFF15803D),
    NormalColorPreset("purple", "Purple", Color(0xFF7C3AED), 0xFF7C3AED),
    NormalColorPreset("orange", "Orange", Color(0xFFF97316), 0xFFF97316),
    NormalColorPreset("cyan", "Cyan", Color(0xFF06B6D4), 0xFF06B6D4),
    NormalColorPreset("pink", "Pink", Color(0xFFEC4899), 0xFFEC4899),
    NormalColorPreset("lime", "Lime", Color(0xFF84CC16), 0xFF84CC16),
    NormalColorPreset("brown", "Brown", Color(0xFF78350F), 0xFF78350F),
    NormalColorPreset("teal", "Teal", Color(0xFF0F766E), 0xFF0F766E),
    NormalColorPreset("maroon", "Maroon", Color(0xFF881337), 0xFF881337),
    NormalColorPreset("sky", "Sky", Color(0xFF7DD3FC), 0xFF7DD3FC),
    NormalColorPreset("sand", "Sand", Color(0xFFC29B61), 0xFFC29B61),
    NormalColorPreset("plum", "Plum", Color(0xFF701A75), 0xFF701A75),
    NormalColorPreset("mint", "Mint", Color(0xFF6EE7B7), 0xFF6EE7B7),
    NormalColorPreset("blush", "Blush", Color(0xFFFDA4AF), 0xFFFDA4AF),
    NormalColorPreset("olive", "Olive", Color(0xFF6B705C), 0xFF6B705C),
    NormalColorPreset("lavender", "Lavender", Color(0xFFC4B5FD), 0xFFC4B5FD),
    NormalColorPreset("gray", "Gray", Color(0xFF64748B), 0xFF64748B)
)
