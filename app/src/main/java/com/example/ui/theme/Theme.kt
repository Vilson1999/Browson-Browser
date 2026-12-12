package com.example.ui.theme

import android.app.Activity
import android.os.Build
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import com.example.model.AnimationType
import com.example.ui.ThemeMode
import kotlin.math.roundToInt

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
    val animationScale: Float = 1f,
    val animationType: AnimationType = AnimationType.NORMAL,
    val uiGradientId: String? = null,
    val uiGradientColors: List<Color>? = null,
    val customPrimaryColor: Color? = null,
    val customIconBgColor: Color? = null
) {
    val uiGradientBrush: Brush?
        get() = uiGradientColors?.let { Brush.verticalGradient(it) }

    // Material 3 Expressive geometry tokens (active only when Material Design UI toggle is ON)
    val cardCornerRadius: Dp
        get() = if (isMaterialDesignUi) 28.dp else 18.dp

    val buttonCornerRadius: Dp
        get() = if (isMaterialDesignUi) 28.dp else 12.dp

    val searchBarCornerRadius: Dp
        get() = if (isMaterialDesignUi) 30.dp else 24.dp

    val iconContainerCornerRadius: Dp
        get() = if (isMaterialDesignUi) 18.dp else 12.dp

    val menuCornerRadius: Dp
        get() = if (isMaterialDesignUi) 24.dp else 14.dp

    val toolbarCornerRadius: Dp
        get() = if (isMaterialDesignUi) 32.dp else 0.dp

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
                stiffness = (baseStiffness / (scale * scale)).coerceIn(180f, 12000f)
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
    animationScale: Float = 1f,
    animationType: AnimationType = AnimationType.NORMAL,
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
        animationScale = animationScale.coerceIn(0f, 1f),
        animationType = animationType,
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
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = ColorUtils.calculateLuminance(activeStatusColor.toArgb()) > 0.45
                insetsController.isAppearanceLightNavigationBars = ColorUtils.calculateLuminance(appThemeColors.toolbarBg.toArgb()) > 0.45
            }
        }
    }

    val expressiveShapes = if (materialDesignUi) {
        Shapes(
            extraSmall = RoundedCornerShape(8.dp),
            small = RoundedCornerShape(14.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(28.dp),
            extraLarge = RoundedCornerShape(32.dp)
        )
    } else {
        Shapes(
            extraSmall = RoundedCornerShape(4.dp),
            small = RoundedCornerShape(8.dp),
            medium = RoundedCornerShape(12.dp),
            large = RoundedCornerShape(16.dp),
            extraLarge = RoundedCornerShape(24.dp)
        )
    }

    val effectiveTypography = if (materialDesignUi) {
        Typography.copy(
            headlineMedium = Typography.headlineMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp
            ),
            headlineSmall = Typography.headlineSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp
            ),
            titleLarge = Typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.25).sp
            ),
            titleMedium = Typography.titleMedium.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.sp
            ),
            labelLarge = Typography.labelLarge.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.1.sp
            )
        )
    } else {
        Typography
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
