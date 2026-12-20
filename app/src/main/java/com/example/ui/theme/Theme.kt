package com.example.ui.theme

import android.app.Activity
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import com.example.model.AnimationType
import com.example.model.UiDesignTier
import com.example.ui.ThemeMode
import kotlin.math.roundToInt

fun paletteForUiDesignTier(tier: UiDesignTier, isDark: Boolean): UiTierPalette = when (tier) {
    UiDesignTier.LITE -> if (isDark) LiteDarkPalette else LiteLightPalette
    UiDesignTier.LITE_BALANCE -> if (isDark) LiteBalanceDarkPalette else LiteBalanceLightPalette
    UiDesignTier.NORMAL -> if (isDark) NormalDarkPalette else NormalLightPalette
    UiDesignTier.HIGH_BALANCE -> if (isDark) HighBalanceDarkPalette else HighBalanceLightPalette
    UiDesignTier.HIGH -> if (isDark) HighDarkPalette else HighLightPalette
}

data class AppThemeColors(
    val mode: ThemeMode,
    val isDark: Boolean,
    val isAmoled: Boolean,
    val isMaterialDesignUi: Boolean = false,
    val uiDesignTier: UiDesignTier = UiDesignTier.NORMAL,
    val floatingToolbarEnabled: Boolean = false,
    val floatingAddressBarEnabled: Boolean = false,
    val floatingToolbarEnabled: Boolean = false,
    val floatingAddressBarEnabled: Boolean = false,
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
    val animationScale: Float = 1f,
    val animationType: AnimationType = AnimationType.NORMAL,
    val uiGradientId: String? = null,
    val uiGradientColors: List<Color>? = null,
    val customPrimaryColor: Color? = null
) {
    val uiGradientBrush: Brush?
        get() = uiGradientColors?.let { Brush.verticalGradient(it) }

    val usesFloatingToolbar: Boolean
        get() = floatingToolbarEnabled

    val usesFloatingAddressBar: Boolean
        get() = floatingAddressBarEnabled

    val floatingBarShadowElevation: Dp
        get() = if (isAmoled || uiDesignTier == UiDesignTier.LITE) {
            0.dp
        } else when (uiDesignTier) {
            UiDesignTier.LITE_BALANCE -> 1.dp
            UiDesignTier.NORMAL -> 2.dp
            UiDesignTier.HIGH_BALANCE -> 3.dp
            UiDesignTier.HIGH -> 4.dp
            UiDesignTier.LITE -> 0.dp
        }

    val usesExpressiveTiles: Boolean
        get() = isMaterialDesignUi || uiDesignTier == UiDesignTier.HIGH_BALANCE || uiDesignTier == UiDesignTier.HIGH

    val cardElevationDp: Dp
        get() = if (isAmoled) {
            0.dp
        } else when (uiDesignTier) {
            UiDesignTier.LITE -> 0.dp
            UiDesignTier.LITE_BALANCE -> 0.dp
            UiDesignTier.NORMAL -> if (isMaterialDesignUi) 0.5.dp else 0.dp
            UiDesignTier.HIGH_BALANCE -> if (isMaterialDesignUi) 1.5.dp else 1.dp
            UiDesignTier.HIGH -> if (isMaterialDesignUi) 2.dp else 1.5.dp
        }

    val cardBorderWidthDp: Dp
        get() = when (uiDesignTier) {
            UiDesignTier.LITE -> 1.dp
            UiDesignTier.LITE_BALANCE -> 0.9.dp
            UiDesignTier.NORMAL -> 0.8.dp
            UiDesignTier.HIGH_BALANCE -> 1.dp
            UiDesignTier.HIGH -> 1.1.dp
        }

    // Distinct geometry tokens across all 5 UI design tiers
    val cardCornerRadius: Dp
        get() {
            val base = when (uiDesignTier) {
                UiDesignTier.LITE -> 10.dp
                UiDesignTier.LITE_BALANCE -> 15.dp
                UiDesignTier.NORMAL -> 20.dp
                UiDesignTier.HIGH_BALANCE -> 24.dp
                UiDesignTier.HIGH -> 30.dp
            }
            return if (isMaterialDesignUi && uiDesignTier != UiDesignTier.HIGH) base + 3.dp else base
        }

    val buttonCornerRadius: Dp
        get() {
            val base = when (uiDesignTier) {
                UiDesignTier.LITE -> 8.dp
                UiDesignTier.LITE_BALANCE -> 12.dp
                UiDesignTier.NORMAL -> 16.dp
                UiDesignTier.HIGH_BALANCE -> 22.dp
                UiDesignTier.HIGH -> 30.dp
            }
            return if (isMaterialDesignUi && uiDesignTier != UiDesignTier.HIGH) base + 3.dp else base
        }

    val searchBarCornerRadius: Dp
        get() = when (uiDesignTier) {
            UiDesignTier.LITE -> if (isMaterialDesignUi) 14.dp else 10.dp
            UiDesignTier.LITE_BALANCE -> if (isMaterialDesignUi) 22.dp else 18.dp
            UiDesignTier.NORMAL -> if (isMaterialDesignUi) 28.dp else 24.dp
            UiDesignTier.HIGH_BALANCE -> 28.dp
            UiDesignTier.HIGH -> 32.dp
        }

    val iconContainerCornerRadius: Dp
        get() = when (uiDesignTier) {
            UiDesignTier.LITE -> if (isMaterialDesignUi) 10.dp else 8.dp
            UiDesignTier.LITE_BALANCE -> if (isMaterialDesignUi) 13.dp else 11.dp
            UiDesignTier.NORMAL -> if (isMaterialDesignUi) 16.dp else 14.dp
            UiDesignTier.HIGH_BALANCE -> 17.dp
            UiDesignTier.HIGH -> 20.dp
        }

    val menuCornerRadius: Dp
        get() = when (uiDesignTier) {
            UiDesignTier.LITE -> 10.dp
            UiDesignTier.LITE_BALANCE -> 14.dp
            UiDesignTier.NORMAL -> 18.dp
            UiDesignTier.HIGH_BALANCE -> 22.dp
            UiDesignTier.HIGH -> 26.dp
        }

    val toolbarCornerRadius: Dp
        get() = if (floatingToolbarEnabled) {
            when (uiDesignTier) {
                UiDesignTier.LITE -> 18.dp
                UiDesignTier.LITE_BALANCE -> 22.dp
                UiDesignTier.NORMAL -> 26.dp
                UiDesignTier.HIGH_BALANCE -> 28.dp
                UiDesignTier.HIGH -> 32.dp
            }
        } else {
            0.dp
        }

    val addressBarCornerRadius: Dp
        get() = when (uiDesignTier) {
            UiDesignTier.LITE -> 16.dp
            UiDesignTier.LITE_BALANCE -> 20.dp
            UiDesignTier.NORMAL -> 24.dp
            UiDesignTier.HIGH_BALANCE -> 26.dp
            UiDesignTier.HIGH -> 28.dp
        }

    val isAnimationEnabled: Boolean
        get() = animationScale > 0f

    val effectiveAnimationType: AnimationType?
        get() = if (isAnimationEnabled) animationType else null

    fun scaledDuration(baseMs: Int, minMs: Int = 20): Int {
        if (!isAnimationEnabled) return 0
        val factor = if (animationType == AnimationType.LITE) 0.65f else 1f
        return (baseMs * factor * animationScale).roundToInt().coerceAtLeast(minMs)
    }

    fun <T> motionSpec(
        baseMs: Int = 240,
        dampingRatio: Float = 0.68f,
        baseStiffness: Float = 420f
    ): FiniteAnimationSpec<T> {
        if (!isAnimationEnabled) return snap()
        return if (animationType == AnimationType.LITE) {
            tween(durationMillis = scaledDuration(baseMs), easing = FastOutSlowInEasing)
        } else {
            val scale = animationScale.coerceAtLeast(0.25f)
            spring(
                dampingRatio = dampingRatio,
                stiffness = (baseStiffness / (scale * scale)).coerceIn(180f, 20000f)
            )
        }
    }

    fun <T> colorMotionSpec(baseMs: Int = 200): FiniteAnimationSpec<T> {
        if (!isAnimationEnabled) return snap()
        return tween(durationMillis = scaledDuration(baseMs), easing = FastOutSlowInEasing)
    }

    fun panelEnterTransition(baseMs: Int = 180): EnterTransition {
        if (!isAnimationEnabled) return EnterTransition.None
        val ms = scaledDuration(baseMs)
        return if (animationType == AnimationType.LITE) {
            fadeIn(tween(ms))
        } else {
            fadeIn(tween(ms)) + expandVertically(motionSpec(baseMs, dampingRatio = 0.72f))
        }
    }

    fun panelExitTransition(baseMs: Int = 140): ExitTransition {
        if (!isAnimationEnabled) return ExitTransition.None
        val ms = scaledDuration(baseMs)
        return if (animationType == AnimationType.LITE) {
            fadeOut(tween(ms))
        } else {
            fadeOut(tween(ms)) + shrinkVertically(tween(ms, easing = FastOutSlowInEasing))
        }
    }

    fun popupEnterTransition(baseMs: Int = 180): EnterTransition {
        if (!isAnimationEnabled) return EnterTransition.None
        val ms = scaledDuration(baseMs)
        return if (animationType == AnimationType.LITE) {
            fadeIn(tween(ms))
        } else {
            fadeIn(tween(ms)) + scaleIn(
                initialScale = 0.90f,
                animationSpec = motionSpec(baseMs, dampingRatio = 0.62f, baseStiffness = 500f)
            )
        }
    }

    fun popupExitTransition(baseMs: Int = 130): ExitTransition {
        if (!isAnimationEnabled) return ExitTransition.None
        val ms = scaledDuration(baseMs)
        return if (animationType == AnimationType.LITE) {
            fadeOut(tween(ms))
        } else {
            fadeOut(tween(ms)) + scaleOut(
                targetScale = 0.94f,
                animationSpec = tween(ms, easing = FastOutSlowInEasing)
            )
        }
    }
}

val LocalAppTheme = staticCompositionLocalOf {
    AppThemeColors(
        mode = ThemeMode.SYSTEM,
        isDark = false,
        isAmoled = false,
        isMaterialDesignUi = false,
        uiDesignTier = UiDesignTier.NORMAL,
        background = NormalLightPalette.background,
        surface = NormalLightPalette.surface,
        surfaceVariant = NormalLightPalette.surfaceVariant,
        topBarBg = NormalLightPalette.surface,
        topBarBorder = NormalLightPalette.cardBorder,
        cardBg = NormalLightPalette.cardBg,
        cardBorder = NormalLightPalette.cardBorder,
        searchBarBg = NormalLightPalette.searchBarBg,
        searchBarBorder = NormalLightPalette.searchBarBorder,
        iconBg = NormalLightPalette.iconBg,
        iconBorder = NormalLightPalette.iconBorder,
        speedDialAddBg = NormalLightPalette.speedDialAddBg,
        bookmarkAddBg = NormalLightPalette.bookmarkAddBg,
        toolbarBg = NormalLightPalette.toolbarBg,
        toolbarBorder = NormalLightPalette.toolbarBorder,
        primary = NormalLightPalette.primary,
        secondary = NormalLightPalette.secondary,
        onSurface = NormalLightPalette.onSurface,
        onSurfaceVariant = NormalLightPalette.onSurfaceVariant
    )
}

@Composable
fun BrowsonTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    amoledMode: Boolean = false,
    materialDesignUi: Boolean = false,
    uiDesignTier: UiDesignTier = UiDesignTier.NORMAL,
    floatingToolbarEnabled: Boolean = false,
    floatingAddressBarEnabled: Boolean = false,
    floatingToolbarEnabled: Boolean = false,
    floatingAddressBarEnabled: Boolean = false,
    reduceAnimations: Boolean = false,
    animationScale: Float = 1f,
    animationType: AnimationType = AnimationType.NORMAL,
    uiGradientId: String? = null,
    customPrimaryHex: Long? = null,
    useTopBarForStatusBar: Boolean = false,
    statusBarColorOverride: Color? = null,
    content: @Composable () -> Unit
) {
    val systemInDark = isSystemInDarkTheme()
    val resolvedMode = if (themeMode == ThemeMode.SYSTEM) {
        if (systemInDark) ThemeMode.DARK else ThemeMode.LIGHT
    } else {
        themeMode
    }

    val isDark = resolvedMode == ThemeMode.DARK
    val isAmoled = isDark && amoledMode
    val tierPalette = paletteForUiDesignTier(uiDesignTier, isDark)
    val explicitGradient = UiGradientPresets.find { it.id == uiGradientId }?.colors
    val tierAtmosphereGradient = if (!isAmoled && explicitGradient == null && tierPalette.backgroundEnd != null) {
        listOf(tierPalette.background, tierPalette.backgroundEnd)
    } else {
        null
    }
    val resolvedGradient = explicitGradient ?: tierAtmosphereGradient

    val baseBg = if (isAmoled) AmoledBackground else tierPalette.background
    val baseSurface = if (isAmoled) AmoledSurface else tierPalette.surface
    val baseSurfaceVariant = if (isAmoled) AmoledSurfaceVariant else tierPalette.surfaceVariant
    val baseOutline = if (isAmoled) tierPalette.cardBorder.copy(alpha = 0.65f) else tierPalette.cardBorder
    val baseIconBg = if (isAmoled) tierPalette.primary.copy(alpha = 0.14f) else tierPalette.iconBg
    val baseIconBorder = if (isAmoled) tierPalette.primary.copy(alpha = 0.28f) else tierPalette.iconBorder

    val customPrimary = customPrimaryHex?.let { Color(it) }
    val effectivePrimary = customPrimary ?: tierPalette.primary
    val effectiveSecondary = tierPalette.secondary

    val cardBgResolved = if (isAmoled) SectionCardBgAmoled else tierPalette.cardBg
    val onPrimaryResolved = if (ColorUtils.calculateLuminance(effectivePrimary.toArgb()) > 0.55) {
        Color(0xFF0B1115)
    } else {
        Color.White
    }

    val appThemeColors = AppThemeColors(
        mode = resolvedMode,
        isDark = isDark,
        isAmoled = isAmoled,
        isMaterialDesignUi = materialDesignUi,
        uiDesignTier = uiDesignTier,
        floatingToolbarEnabled = floatingToolbarEnabled,
        floatingAddressBarEnabled = floatingAddressBarEnabled,
        floatingToolbarEnabled = floatingToolbarEnabled,
        floatingAddressBarEnabled = floatingAddressBarEnabled,
        background = explicitGradient?.first() ?: baseBg,
        surface = baseSurface,
        surfaceVariant = baseSurfaceVariant,
        topBarBg = explicitGradient?.first() ?: if (isAmoled) AmoledBackground else baseSurface,
        topBarBorder = baseOutline,
        cardBg = cardBgResolved,
        cardBorder = baseOutline,
        searchBarBg = if (isAmoled) SearchBarBgAmoled else tierPalette.searchBarBg,
        searchBarBorder = if (isAmoled) tierPalette.primary.copy(alpha = 0.26f) else tierPalette.searchBarBorder,
        iconBg = baseIconBg,
        iconBorder = baseIconBorder,
        speedDialAddBg = if (isAmoled) tierPalette.primary.copy(alpha = 0.16f) else tierPalette.speedDialAddBg,
        bookmarkAddBg = if (isAmoled) tierPalette.secondary.copy(alpha = 0.16f) else tierPalette.bookmarkAddBg,
        toolbarBg = explicitGradient?.last() ?: if (isAmoled) AmoledSurface else tierPalette.toolbarBg,
        toolbarBorder = if (isAmoled) tierPalette.primary.copy(alpha = 0.24f) else tierPalette.toolbarBorder,
        primary = effectivePrimary,
        secondary = effectiveSecondary,
        onSurface = if (isAmoled) AmoledOnSurface else tierPalette.onSurface,
        onSurfaceVariant = if (isAmoled) AmoledOnSurfaceVariant else tierPalette.onSurfaceVariant,
        reduceAnimations = reduceAnimations,
        animationScale = animationScale.coerceIn(0f, 1f),
        animationType = animationType,
        uiGradientId = uiGradientId,
        uiGradientColors = resolvedGradient,
        customPrimaryColor = customPrimary
    )

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = effectivePrimary,
            onPrimary = onPrimaryResolved,
            primaryContainer = effectivePrimary.copy(alpha = 0.22f),
            onPrimaryContainer = appThemeColors.onSurface,
            secondary = effectiveSecondary,
            secondaryContainer = effectiveSecondary.copy(alpha = 0.2f),
            onSecondaryContainer = appThemeColors.onSurface,
            background = baseBg,
            surface = baseSurface,
            onSurface = appThemeColors.onSurface,
            onSurfaceVariant = appThemeColors.onSurfaceVariant,
            surfaceVariant = baseSurfaceVariant,
            outline = baseOutline,
            outlineVariant = baseOutline
        )
    } else {
        lightColorScheme(
            primary = effectivePrimary,
            onPrimary = onPrimaryResolved,
            primaryContainer = effectivePrimary.copy(alpha = 0.14f),
            onPrimaryContainer = appThemeColors.onSurface,
            secondary = effectiveSecondary,
            secondaryContainer = effectiveSecondary.copy(alpha = 0.14f),
            onSecondaryContainer = appThemeColors.onSurface,
            background = baseBg,
            surface = baseSurface,
            onSurface = appThemeColors.onSurface,
            onSurfaceVariant = appThemeColors.onSurfaceVariant,
            surfaceVariant = baseSurfaceVariant,
            outline = baseOutline,
            outlineVariant = baseOutline
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val activeStatusColor = statusBarColorOverride
                    ?: if (useTopBarForStatusBar) appThemeColors.topBarBg else appThemeColors.searchBarBg
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = ColorUtils.calculateLuminance(activeStatusColor.toArgb()) > 0.45
                insetsController.isAppearanceLightNavigationBars = ColorUtils.calculateLuminance(appThemeColors.toolbarBg.toArgb()) > 0.45
            }
        }
    }

    val expressiveShapes = when (uiDesignTier) {
        UiDesignTier.LITE -> Shapes(
            extraSmall = RoundedCornerShape(4.dp),
            small = RoundedCornerShape(6.dp),
            medium = RoundedCornerShape(8.dp),
            large = RoundedCornerShape(10.dp),
            extraLarge = RoundedCornerShape(14.dp)
        )
        UiDesignTier.LITE_BALANCE -> Shapes(
            extraSmall = RoundedCornerShape(6.dp),
            small = RoundedCornerShape(9.dp),
            medium = RoundedCornerShape(12.dp),
            large = RoundedCornerShape(15.dp),
            extraLarge = RoundedCornerShape(20.dp)
        )
        UiDesignTier.NORMAL -> Shapes(
            extraSmall = RoundedCornerShape(6.dp),
            small = RoundedCornerShape(10.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(20.dp),
            extraLarge = RoundedCornerShape(26.dp)
        )
        UiDesignTier.HIGH_BALANCE -> Shapes(
            extraSmall = RoundedCornerShape(8.dp),
            small = RoundedCornerShape(14.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(24.dp),
            extraLarge = RoundedCornerShape(30.dp)
        )
        UiDesignTier.HIGH -> Shapes(
            extraSmall = RoundedCornerShape(10.dp),
            small = RoundedCornerShape(16.dp),
            medium = RoundedCornerShape(24.dp),
            large = RoundedCornerShape(30.dp),
            extraLarge = RoundedCornerShape(34.dp)
        )
    }

    val effectiveTypography = when (uiDesignTier) {
        UiDesignTier.LITE -> Typography.copy(
            titleLarge = Typography.titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
            titleMedium = Typography.titleMedium.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.sp),
            labelLarge = Typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp)
        )
        UiDesignTier.LITE_BALANCE -> Typography.copy(
            titleLarge = Typography.titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp),
            titleMedium = Typography.titleMedium.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.sp),
            labelLarge = Typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.05.sp)
        )
        UiDesignTier.NORMAL -> if (materialDesignUi) {
            Typography.copy(
                headlineMedium = Typography.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
                titleLarge = Typography.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
                titleMedium = Typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
                labelLarge = Typography.labelLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.1.sp)
            )
        } else {
            Typography
        }
        UiDesignTier.HIGH_BALANCE -> Typography.copy(
            headlineMedium = Typography.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.45).sp),
            headlineSmall = Typography.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.25).sp),
            titleLarge = Typography.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
            titleMedium = Typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
            labelLarge = Typography.labelLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.15.sp)
        )
        UiDesignTier.HIGH -> Typography.copy(
            headlineMedium = Typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp),
            headlineSmall = Typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.35).sp),
            titleLarge = Typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.3).sp),
            titleMedium = Typography.titleMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.1).sp),
            labelLarge = Typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 0.2.sp)
        )
    }

    CompositionLocalProvider(LocalAppTheme provides appThemeColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = effectiveTypography,
            shapes = expressiveShapes,
            content = content
        )
    }
}
