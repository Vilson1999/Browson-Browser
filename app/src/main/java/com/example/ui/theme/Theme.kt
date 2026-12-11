package com.example.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import com.example.ui.ThemeMode

data class AppThemeColors(
    val mode: ThemeMode,
    val isDark: Boolean,
    val isAmoled: Boolean,
    val isMaterialDesignUi: Boolean = false,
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
    val customPrimaryColor: Color? = null,
    val customIconBgColor: Color? = null
) {
    val uiGradientBrush: Brush?
        get() = uiGradientColors?.let { Brush.verticalGradient(it) }
}

val LocalAppTheme = staticCompositionLocalOf {
    AppThemeColors(
        mode = ThemeMode.SYSTEM,
        isDark = false,
        isAmoled = false,
        isMaterialDesignUi = false,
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
        onSurfaceVariant = LightOnSurfaceVariant
    )
}

@Composable
fun BrowsonTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    amoledMode: Boolean = false,
    materialDesignUi: Boolean = false,
    reduceAnimations: Boolean = false,
    animationScale: Float = 0.75f,
    uiGradientId: String? = null,
    customPrimaryHex: Long? = null,
    customIconBgHex: Long? = null,
    useTopBarForStatusBar: Boolean = false,
    statusBarColorOverride: Color? = null,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemInDark = isSystemInDarkTheme()
    val resolvedMode = if (themeMode == ThemeMode.SYSTEM) {
        if (systemInDark) ThemeMode.DARK else ThemeMode.LIGHT
    } else {
        themeMode
    }

    val isDark = resolvedMode == ThemeMode.DARK
    val isAmoled = isDark && amoledMode
    val resolvedGradient = UiGradientPresets.find { it.id == uiGradientId }?.colors

    val dynamicScheme = if (materialDesignUi && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else null

    val baseBg = when {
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
    val baseOutline = when {
        isAmoled -> AmoledOutline
        dynamicScheme != null -> dynamicScheme.outlineVariant
        isDark -> DarkOutline
        else -> LightOutline
    }
    val baseIconBg = when {
        isAmoled -> SectionIconBgAmoled
        dynamicScheme != null -> dynamicScheme.secondaryContainer
        isDark -> SectionIconBgDark
        else -> SectionIconBgLight
    }
    val baseIconBorder = when {
        isAmoled -> SectionIconOutlineAmoled
        dynamicScheme != null -> dynamicScheme.outline.copy(alpha = 0.28f)
        isDark -> SectionIconOutlineDark
        else -> SectionIconOutlineLight
    }

    val customPrimary = customPrimaryHex?.let { Color(it) }
    val customIconBg = customIconBgHex?.let { Color(it) }
    val effectivePrimary = customPrimary
        ?: dynamicScheme?.primary
        ?: if (isAmoled) AmoledPrimary else BrowsonRed
    val effectiveSecondary = dynamicScheme?.secondary
        ?: if (isAmoled) AmoledSecondary else BrowsonGreen
    val effectiveIconBg = customIconBg ?: baseIconBg
    val effectiveIconBorder = customIconBg?.let { effectivePrimary.copy(alpha = 0.35f) } ?: baseIconBorder

    val cardBgResolved = when {
        isAmoled -> SectionCardBgAmoled
        dynamicScheme != null -> dynamicScheme.surfaceContainerLow
        isDark -> SectionCardBgDark
        else -> SectionCardBgLight
    }

    val appThemeColors = AppThemeColors(
        mode = resolvedMode,
        isDark = isDark,
        isAmoled = isAmoled,
        isMaterialDesignUi = materialDesignUi,
        background = resolvedGradient?.first() ?: baseBg,
        surface = baseSurface,
        surfaceVariant = baseSurfaceVariant,
        topBarBg = resolvedGradient?.first() ?: if (isAmoled) AmoledBackground else baseSurface,
        topBarBorder = baseOutline,
        cardBg = cardBgResolved,
        cardBorder = when {
            isAmoled -> SectionCardOutlineAmoled
            dynamicScheme != null -> dynamicScheme.outlineVariant.copy(alpha = 0.6f)
            isDark -> SectionCardOutlineDark
            else -> SectionCardOutlineLight
        },
        searchBarBg = when {
            isAmoled -> SearchBarBgAmoled
            dynamicScheme != null -> dynamicScheme.surfaceContainerHigh
            isDark -> SearchBarBgDark
            else -> SearchBarBgLight
        },
        searchBarBorder = when {
            isAmoled -> SearchBarOutlineAmoled
            dynamicScheme != null -> dynamicScheme.outlineVariant
            isDark -> SearchBarOutlineDark
            else -> SearchBarOutlineLight
        },
        iconBg = effectiveIconBg,
        iconBorder = effectiveIconBorder,
        speedDialAddBg = when {
            isAmoled -> SpeedDialAddBgAmoled
            isDark -> SpeedDialAddBgDark
            else -> SpeedDialAddBgLight
        },
        bookmarkAddBg = when {
            isAmoled -> BookmarkAddBgAmoled
            isDark -> BookmarkAddBgDark
            else -> BookmarkAddBgLight
        },
        toolbarBg = resolvedGradient?.last() ?: if (isAmoled) AmoledBackground else if (dynamicScheme != null) dynamicScheme.surfaceContainer else baseSurface,
        toolbarBorder = baseOutline,
        primary = effectivePrimary,
        secondary = effectiveSecondary,
        onSurface = when {
            isAmoled -> AmoledOnSurface
            dynamicScheme != null -> dynamicScheme.onSurface
            isDark -> DarkOnSurface
            else -> LightOnSurface
        },
        onSurfaceVariant = when {
            isAmoled -> AmoledOnSurfaceVariant
            dynamicScheme != null -> dynamicScheme.onSurfaceVariant
            isDark -> DarkOnSurfaceVariant
            else -> LightOnSurfaceVariant
        },
        reduceAnimations = reduceAnimations,
        animationScale = if (reduceAnimations) (animationScale * 0.5f).coerceAtLeast(0.1f) else animationScale,
        uiGradientId = uiGradientId,
        uiGradientColors = resolvedGradient,
        customPrimaryColor = customPrimary,
        customIconBgColor = customIconBg
    )

    val colorScheme = when {
        dynamicScheme != null && isAmoled -> dynamicScheme.copy(
            background = AmoledBackground,
            surface = AmoledSurface,
            primary = effectivePrimary,
            secondary = effectiveSecondary
        )
        dynamicScheme != null -> dynamicScheme.copy(
            primary = effectivePrimary,
            secondary = effectiveSecondary
        )
        isDark -> darkColorScheme(
            primary = effectivePrimary,
            onPrimary = Color.White,
            secondary = effectiveSecondary,
            background = if (isAmoled) AmoledBackground else DarkBackground,
            surface = baseSurface,
            onSurface = appThemeColors.onSurface,
            onSurfaceVariant = appThemeColors.onSurfaceVariant,
            surfaceVariant = baseSurfaceVariant,
            outline = baseOutline,
            outlineVariant = baseOutline
        )
        else -> lightColorScheme(
            primary = effectivePrimary,
            onPrimary = Color.White,
            secondary = effectiveSecondary,
            background = LightBackground,
            surface = LightSurface,
            onSurface = LightOnSurface,
            onSurfaceVariant = LightOnSurfaceVariant,
            surfaceVariant = LightSurfaceVariant,
            outline = LightOutline,
            outlineVariant = LightOutline
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val activeStatusColor = statusBarColorOverride
                    ?: if (useTopBarForStatusBar) appThemeColors.topBarBg else appThemeColors.searchBarBg
                @Suppress("DEPRECATION")
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                @Suppress("DEPRECATION")
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isStatusBarContrastEnforced = false
                    window.isNavigationBarContrastEnforced = false
                }
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = ColorUtils.calculateLuminance(activeStatusColor.toArgb()) > 0.45
                insetsController.isAppearanceLightNavigationBars = ColorUtils.calculateLuminance(appThemeColors.toolbarBg.toArgb()) > 0.45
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
