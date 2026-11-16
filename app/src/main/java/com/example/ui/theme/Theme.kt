package com.example.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.ui.ThemeMode

data class AppThemeColors(
    val mode: ThemeMode,
    val isDark: Boolean,
    val isAmoled: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val topBarBg: Color,
    val topBarBorder: Color,
    val cardBg: Color,
    val cardBorder: Color,
    val searchBarBg: Color,
    val searchBarBorder: Color,
    val iconBg: Color,
    val iconBorder: Color,
    val speedDialAddBg: Color,
    val bookmarkAddBg: Color,
    val toolbarBg: Color,
    val toolbarBorder: Color,
    val primary: Color,
    val secondary: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val reduceAnimations: Boolean = false,
    val animationScale: Float = 0.75f,
    val uiGradientId: String? = null,
    val uiGradientColors: List<Color>? = null,
    val wallpaperMode: String = "SYSTEM",
    val wallpaperStyle: String = "mesh_prism",
    val customPrimaryColor: Color? = null,
    val customIconBgColor: Color? = null,
    val useDynamicColors: Boolean = true,
    val materialExpressiveEnabled: Boolean = true
) {
    val uiGradientBrush: Brush?
        get() = uiGradientColors?.let { Brush.verticalGradient(it) }
}

val LocalAppTheme = staticCompositionLocalOf {
    AppThemeColors(
        mode = ThemeMode.SYSTEM,
        isDark = false,
        isAmoled = false,
        background = LightBackground,
        surface = LightSurface,
        surfaceVariant = LightSurfaceVariant,
        topBarBg = LightSurface,
        topBarBorder = LightOutline,
        cardBg = SectionCardBgLight,
        cardBorder = SectionCardOutlineLight,
        searchBarBg = SearchBarBgLight,
        searchBarBorder = SearchBarOutlineLight,
        iconBg = SectionIconBgLight,
        iconBorder = SectionIconOutlineLight,
        speedDialAddBg = SpeedDialAddBgLight,
        bookmarkAddBg = BookmarkAddBgLight,
        toolbarBg = LightSurface,
        toolbarBorder = LightOutline,
        primary = BrowsonRed,
        secondary = BrowsonGreen,
        onSurface = LightOnSurface,
        onSurfaceVariant = LightOnSurfaceVariant,
        reduceAnimations = false,
        animationScale = 0.75f,
        uiGradientId = null,
        uiGradientColors = null,
        wallpaperMode = "SYSTEM",
        wallpaperStyle = "mesh_prism",
        customPrimaryColor = null,
        customIconBgColor = null
    )
}

@Composable
fun BrowsonTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    darkTheme: Boolean = isSystemInDarkTheme(),
    reduceAnimations: Boolean = false,
    animationScale: Float = 0.75f,
    uiGradientId: String? = null,
    wallpaperMode: String = "SYSTEM",
    wallpaperStyle: String = "mesh_prism",
    customPrimaryHex: Long? = null,
    customIconBgHex: Long? = null,
    useDynamicColors: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemInDark = isSystemInDarkTheme()
    val resolvedMode = when (themeMode) {
        ThemeMode.SYSTEM -> if (systemInDark) ThemeMode.DARK else ThemeMode.LIGHT
        else -> themeMode
    }

    val isAmoled = resolvedMode == ThemeMode.AMOLED
    val isDark = resolvedMode == ThemeMode.DARK || isAmoled
    val dynamicActive = useDynamicColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val dynamicScheme = if (dynamicActive) {
        if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        null
    }

    // UI Gradient support
    val resolvedGradient = UiGradientPresets.find { it.id == uiGradientId }?.colors

    // Base colors by mode (harmonized with Material You dynamic colors on Android 12+ when enabled)
    val baseBackground = when {
        isAmoled -> AmoledBackground
        dynamicScheme != null -> dynamicScheme.background
        isDark -> DarkBackground
        else -> LightBackground
    }
    val baseSurface = when {
        isAmoled -> AmoledSurface
        dynamicScheme != null -> dynamicScheme.surface
        isDark -> DarkSurface
        else -> LightSurface
    }
    val baseSurfaceVariant = when {
        isAmoled -> AmoledSurfaceVariant
        dynamicScheme != null -> dynamicScheme.surfaceVariant
        isDark -> DarkSurfaceVariant
        else -> LightSurfaceVariant
    }
    val baseTopBarBg = when {
        isAmoled -> AmoledBackground
        dynamicScheme != null -> dynamicScheme.surfaceContainerLow
        isDark -> DarkSurface
        else -> LightSurface
    }
    val baseTopBarBorder = when {
        isAmoled -> AmoledOutline
        dynamicScheme != null -> dynamicScheme.outlineVariant
        isDark -> DarkOutline
        else -> LightOutline
    }
    val baseCardBg = when {
        isAmoled -> SectionCardBgAmoled
        dynamicScheme != null -> dynamicScheme.surfaceContainerLow
        isDark -> SectionCardBgDark
        else -> SectionCardBgLight
    }
    val baseCardBorder = when {
        isAmoled -> SectionCardOutlineAmoled
        dynamicScheme != null -> dynamicScheme.outlineVariant
        isDark -> SectionCardOutlineDark
        else -> SectionCardOutlineLight
    }
    val baseSearchBarBg = when {
        isAmoled -> SearchBarBgAmoled
        dynamicScheme != null -> dynamicScheme.surfaceContainerHigh.copy(alpha = 0.92f)
        isDark -> SearchBarBgDark
        else -> SearchBarBgLight
    }
    val baseSearchBarBorder = when {
        isAmoled -> SearchBarOutlineAmoled
        dynamicScheme != null -> dynamicScheme.outlineVariant
        isDark -> SearchBarOutlineDark
        else -> SearchBarOutlineLight
    }
    val baseIconBg = when {
        isAmoled -> SectionIconBgAmoled
        dynamicScheme != null -> dynamicScheme.primaryContainer.copy(alpha = 0.55f)
        isDark -> SectionIconBgDark
        else -> SectionIconBgLight
    }
    val baseIconBorder = when {
        isAmoled -> SectionIconOutlineAmoled
        dynamicScheme != null -> dynamicScheme.outlineVariant
        isDark -> SectionIconOutlineDark
        else -> SectionIconOutlineLight
    }
    val baseToolbarBg = when {
        isAmoled -> AmoledBackground
        dynamicScheme != null -> dynamicScheme.surfaceContainer
        isDark -> DarkSurface
        else -> LightSurface
    }
    val baseToolbarBorder = when {
        isAmoled -> AmoledOutline
        dynamicScheme != null -> dynamicScheme.outlineVariant
        isDark -> DarkOutline
        else -> LightOutline
    }
    val basePrimary = when {
        dynamicScheme != null -> dynamicScheme.primary
        isAmoled -> AmoledPrimary
        isDark -> BrowsonRed
        else -> BrowsonRed
    }
    val baseSecondary = when {
        dynamicScheme != null -> dynamicScheme.secondary
        isAmoled -> AmoledSecondary
        isDark -> BrowsonGreen
        else -> BrowsonGreen
    }
    val baseOnSurface = when {
        isAmoled -> AmoledOnSurface
        dynamicScheme != null -> dynamicScheme.onSurface
        isDark -> DarkOnSurface
        else -> LightOnSurface
    }
    val baseOnSurfaceVariant = when {
        isAmoled -> AmoledOnSurfaceVariant
        dynamicScheme != null -> dynamicScheme.onSurfaceVariant
        isDark -> DarkOnSurfaceVariant
        else -> LightOnSurfaceVariant
    }

    // Custom Primary & Icon Background colors (from Normal or Dual Colour options)
    val customPrimary = customPrimaryHex?.let { Color(it) }
    val customIconBg = customIconBgHex?.let { Color(it) }

    val effectivePrimary = customPrimary ?: basePrimary
    val effectiveIconBg = customIconBg ?: baseIconBg
    val effectiveIconBorder = if (customIconBg != null) {
        effectivePrimary.copy(alpha = 0.35f)
    } else {
        baseIconBorder
    }

    val effectiveBackground = if (resolvedGradient != null) resolvedGradient.first() else baseBackground
    val effectiveTopBarBg = if (resolvedGradient != null) resolvedGradient.first() else baseTopBarBg
    val effectiveToolbarBg = if (resolvedGradient != null) resolvedGradient.last() else baseToolbarBg

    val effectiveScale = if (reduceAnimations) (animationScale * 0.5f).coerceAtLeast(0.1f) else animationScale

    val appThemeColors = AppThemeColors(
        mode = resolvedMode,
        isDark = isDark,
        isAmoled = isAmoled,
        background = effectiveBackground,
        surface = baseSurface,
        surfaceVariant = baseSurfaceVariant,
        topBarBg = effectiveTopBarBg,
        topBarBorder = baseTopBarBorder,
        cardBg = baseCardBg,
        cardBorder = baseCardBorder,
        searchBarBg = baseSearchBarBg,
        searchBarBorder = baseSearchBarBorder,
        iconBg = effectiveIconBg,
        iconBorder = effectiveIconBorder,
        speedDialAddBg = if (resolvedMode == ThemeMode.AMOLED) SpeedDialAddBgAmoled else if (isDark) SpeedDialAddBgDark else SpeedDialAddBgLight,
        bookmarkAddBg = if (resolvedMode == ThemeMode.AMOLED) BookmarkAddBgAmoled else if (isDark) BookmarkAddBgDark else BookmarkAddBgLight,
        toolbarBg = effectiveToolbarBg,
        toolbarBorder = baseToolbarBorder,
        primary = effectivePrimary,
        secondary = baseSecondary,
        onSurface = baseOnSurface,
        onSurfaceVariant = baseOnSurfaceVariant,
        reduceAnimations = reduceAnimations,
        animationScale = effectiveScale,
        uiGradientId = uiGradientId,
        uiGradientColors = resolvedGradient,
        wallpaperMode = wallpaperMode,
        wallpaperStyle = wallpaperStyle,
        customPrimaryColor = customPrimary,
        customIconBgColor = customIconBg,
        useDynamicColors = dynamicActive
    )

    val colorScheme: ColorScheme = when {
        dynamicScheme != null && isAmoled -> dynamicScheme.copy(
            primary = effectivePrimary,
            background = AmoledBackground,
            surface = AmoledSurface,
            surfaceVariant = effectiveIconBg,
            onSurface = AmoledOnSurface
        )
        dynamicScheme != null -> dynamicScheme.copy(
            primary = effectivePrimary,
            surfaceVariant = if (customIconBg != null) effectiveIconBg else dynamicScheme.surfaceVariant
        )
        isAmoled -> darkColorScheme(
            primary = effectivePrimary,
            onPrimary = Color.White,
            background = AmoledBackground,
            surface = AmoledSurface,
            onSurface = AmoledOnSurface,
            surfaceVariant = effectiveIconBg
        )
        isDark -> darkColorScheme(
            primary = effectivePrimary,
            onPrimary = Color.White,
            background = DarkBackground,
            surface = DarkSurface,
            onSurface = DarkOnSurface,
            surfaceVariant = effectiveIconBg
        )
        else -> lightColorScheme(
            primary = effectivePrimary,
            onPrimary = Color.White,
            background = LightBackground,
            surface = LightSurface,
            onSurface = LightOnSurface,
            surfaceVariant = effectiveIconBg
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                // Status bar colour matches app searchbar colour
                window.statusBarColor = appThemeColors.searchBarBg.toArgb()
                // Navigation bar colour matches bottom toolbar colour
                window.navigationBarColor = appThemeColors.toolbarBg.toArgb()
                val insetsController = WindowCompat.getInsetsController(window, view)
                val lightThemeContent = !isDark && resolvedGradient == null
                insetsController.isAppearanceLightStatusBars = lightThemeContent
                insetsController.isAppearanceLightNavigationBars = lightThemeContent
            }
        }
    }

    CompositionLocalProvider(LocalAppTheme provides appThemeColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
