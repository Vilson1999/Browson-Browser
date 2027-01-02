package com.example.ui.theme

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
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
import com.example.model.UiDesignTier
import com.example.model.presetForUiDesignTier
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
    val isIncognito: Boolean = false,
    val isMaterialDesignUi: Boolean = false,
    val uiDesignTier: UiDesignTier = UiDesignTier.NORMAL,
    val blurUiEnabled: Boolean = false,
    val floatingToolbarEnabled: Boolean = false,
    val pillAddressBarEnabled: Boolean = false,
    val floatingAddressBarEnabled: Boolean = false,
    val narrowBarsEnabled: Boolean = false,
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
    val explicitUiGradientColors: List<Color>? = null,
    val customPrimaryColor: Color? = null
) {
    val hasExplicitUiGradient: Boolean
        get() = explicitUiGradientColors != null && explicitUiGradientColors.size >= 2

    val uiGradientBrush: Brush?
        get() = uiGradientColors?.takeIf { it.size >= 2 }?.let { Brush.verticalGradient(it) }

    val uiGradientBarBrush: Brush?
        get() = explicitUiGradientColors?.takeIf { it.size >= 2 }?.let { Brush.horizontalGradient(it) }

    val uiGradientMenuBrush: Brush?
        get() = explicitUiGradientColors?.takeIf { it.size >= 2 }?.let {
            Brush.linearGradient(it)
        }

    fun uiGradientFrostedBarBrush(enabled: Boolean, alphaFactor: Float = BLUR_UI_OPACITY): Brush? =
        explicitUiGradientColors?.takeIf { it.size >= 2 }?.let { cols ->
            Brush.horizontalGradient(cols.map { it.frostedSurface(enabled, alphaFactor) })
        }

    fun uiGradientFrostedMenuBrush(enabled: Boolean, alphaFactor: Float = BLUR_UI_OPACITY): Brush? =
        explicitUiGradientColors?.takeIf { it.size >= 2 }?.let { cols ->
            Brush.linearGradient(cols.map { it.frostedSurface(enabled, alphaFactor) })
        }

    fun uiGradientFrostedVerticalBrush(enabled: Boolean, alphaFactor: Float = BLUR_UI_OPACITY): Brush? =
        explicitUiGradientColors?.takeIf { it.size >= 2 }?.let { cols ->
            Brush.verticalGradient(cols.map { it.frostedSurface(enabled, alphaFactor) })
        }

    val usesFloatingToolbar: Boolean
        get() = floatingToolbarEnabled

    val usesPillAddressBar: Boolean
        get() = pillAddressBarEnabled || floatingAddressBarEnabled

    val usesFloatingAddressBar: Boolean
        get() = floatingAddressBarEnabled

    val usesNarrowBars: Boolean
        get() = narrowBarsEnabled

    val allowBlur: Boolean
        get() = blurUiEnabled

    val allowTransparency: Boolean
        get() = presetForUiDesignTier(uiDesignTier).allowTransparency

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
        get() = isMaterialDesignUi

    val cardElevationDp: Dp
        get() = if (isAmoled) {
            0.dp
        } else if (isMaterialDesignUi) {
            when (uiDesignTier) {
                UiDesignTier.LITE -> 0.5.dp
                UiDesignTier.LITE_BALANCE -> 1.dp
                UiDesignTier.NORMAL -> 1.5.dp
                UiDesignTier.HIGH_BALANCE -> 2.dp
                UiDesignTier.HIGH -> 3.dp
            }
        } else {
            when (uiDesignTier) {
                UiDesignTier.LITE, UiDesignTier.LITE_BALANCE, UiDesignTier.NORMAL -> 0.dp
                UiDesignTier.HIGH_BALANCE -> 0.5.dp
                UiDesignTier.HIGH -> 1.dp
            }
        }

    val cardBorderWidthDp: Dp
        get() = if (isMaterialDesignUi) {
            0.5.dp
        } else {
            1.dp
        }

    // Distinct geometry tokens: M3 Expressive rounded pills vs crisp Jetpack Compose geometry
    val cardCornerRadius: Dp
        get() {
            val base = when (uiDesignTier) {
                UiDesignTier.LITE -> 10.dp
                UiDesignTier.LITE_BALANCE -> 14.dp
                UiDesignTier.NORMAL -> 16.dp
                UiDesignTier.HIGH_BALANCE -> 20.dp
                UiDesignTier.HIGH -> 24.dp
            }
            return if (isMaterialDesignUi) base + 8.dp else base
        }

    val buttonCornerRadius: Dp
        get() {
            val base = when (uiDesignTier) {
                UiDesignTier.LITE -> 8.dp
                UiDesignTier.LITE_BALANCE -> 10.dp
                UiDesignTier.NORMAL -> 12.dp
                UiDesignTier.HIGH_BALANCE -> 16.dp
                UiDesignTier.HIGH -> 20.dp
            }
            return if (isMaterialDesignUi) base + 12.dp else base
        }

    val searchBarCornerRadius: Dp
        get() = if (isMaterialDesignUi) {
            when (uiDesignTier) {
                UiDesignTier.LITE -> 22.dp
                UiDesignTier.LITE_BALANCE -> 26.dp
                UiDesignTier.NORMAL -> 28.dp
                UiDesignTier.HIGH_BALANCE -> 30.dp
                UiDesignTier.HIGH -> 34.dp
            }
        } else {
            when (uiDesignTier) {
                UiDesignTier.LITE -> 8.dp
                UiDesignTier.LITE_BALANCE -> 12.dp
                UiDesignTier.NORMAL -> 14.dp
                UiDesignTier.HIGH_BALANCE -> 18.dp
                UiDesignTier.HIGH -> 20.dp
            }
        }

    val iconContainerCornerRadius: Dp
        get() = if (isMaterialDesignUi) {
            when (uiDesignTier) {
                UiDesignTier.LITE -> 12.dp
                UiDesignTier.LITE_BALANCE -> 15.dp
                UiDesignTier.NORMAL -> 18.dp
                UiDesignTier.HIGH_BALANCE -> 20.dp
                UiDesignTier.HIGH -> 22.dp
            }
        } else {
            when (uiDesignTier) {
                UiDesignTier.LITE -> 6.dp
                UiDesignTier.LITE_BALANCE -> 8.dp
                UiDesignTier.NORMAL -> 10.dp
                UiDesignTier.HIGH_BALANCE -> 12.dp
                UiDesignTier.HIGH -> 14.dp
            }
        }

    val menuCornerRadius: Dp
        get() = if (isMaterialDesignUi) {
            when (uiDesignTier) {
                UiDesignTier.LITE -> 18.dp
                UiDesignTier.LITE_BALANCE -> 22.dp
                UiDesignTier.NORMAL -> 26.dp
                UiDesignTier.HIGH_BALANCE -> 28.dp
                UiDesignTier.HIGH -> 32.dp
            }
        } else {
            when (uiDesignTier) {
                UiDesignTier.LITE -> 8.dp
                UiDesignTier.LITE_BALANCE -> 10.dp
                UiDesignTier.NORMAL -> 12.dp
                UiDesignTier.HIGH_BALANCE -> 16.dp
                UiDesignTier.HIGH -> 18.dp
            }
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

    fun scaledDuration(baseMs: Int, minMs: Int = 16): Int {
        if (!isAnimationEnabled) return 0
        val factor = if (animationType == AnimationType.LITE) 0.55f else 1f
        return (baseMs * factor * animationScale).roundToInt().coerceAtLeast(minMs)
    }

    fun <T> motionSpec(
        baseMs: Int = 220,
        dampingRatio: Float = 0.78f,
        baseStiffness: Float = 480f
    ): FiniteAnimationSpec<T> {
        if (!isAnimationEnabled) return snap()
        return if (animationType == AnimationType.LITE) {
            tween(durationMillis = scaledDuration(baseMs), easing = FastOutSlowInEasing)
        } else {
            val scale = animationScale.coerceAtLeast(0.25f)
            spring(
                dampingRatio = dampingRatio,
                stiffness = (baseStiffness / (scale * scale)).coerceIn(220f, 20000f)
            )
        }
    }

    fun <T> colorMotionSpec(baseMs: Int = 180): FiniteAnimationSpec<T> {
        if (!isAnimationEnabled) return snap()
        return tween(durationMillis = scaledDuration(baseMs), easing = FastOutSlowInEasing)
    }

    fun barColorMotionSpec(): FiniteAnimationSpec<Color> =
        colorMotionSpec(baseMs = BAR_COLOR_TRANSITION_MS)

    fun panelEnterTransition(baseMs: Int = 170): EnterTransition {
        if (!isAnimationEnabled) return EnterTransition.None
        val ms = scaledDuration(baseMs)
        return if (animationType == AnimationType.LITE) {
            fadeIn(tween(ms, easing = FastOutSlowInEasing))
        } else {
            fadeIn(tween(ms, easing = FastOutSlowInEasing)) + expandVertically(motionSpec(baseMs, dampingRatio = 0.80f, baseStiffness = 500f))
        }
    }

    fun panelExitTransition(baseMs: Int = 130): ExitTransition {
        if (!isAnimationEnabled) return ExitTransition.None
        val ms = scaledDuration(baseMs)
        return if (animationType == AnimationType.LITE) {
            fadeOut(tween(ms, easing = FastOutSlowInEasing))
        } else {
            fadeOut(tween(ms, easing = FastOutSlowInEasing)) + shrinkVertically(tween(ms, easing = FastOutSlowInEasing))
        }
    }

    fun popupEnterTransition(baseMs: Int = 170): EnterTransition {
        if (!isAnimationEnabled) return EnterTransition.None
        val ms = scaledDuration(baseMs)
        return if (animationType == AnimationType.LITE) {
            fadeIn(tween(ms, easing = FastOutSlowInEasing))
        } else {
            fadeIn(tween(ms, easing = FastOutSlowInEasing)) + scaleIn(
                initialScale = 0.94f,
                animationSpec = motionSpec(baseMs, dampingRatio = 0.76f, baseStiffness = 520f)
            )
        }
    }

    fun popupExitTransition(baseMs: Int = 120): ExitTransition {
        if (!isAnimationEnabled) return ExitTransition.None
        val ms = scaledDuration(baseMs)
        return if (animationType == AnimationType.LITE) {
            fadeOut(tween(ms, easing = FastOutSlowInEasing))
        } else {
            fadeOut(tween(ms, easing = FastOutSlowInEasing)) + scaleOut(
                targetScale = 0.96f,
                animationSpec = tween(ms, easing = FastOutSlowInEasing)
            )
        }
    }
}

internal const val BAR_COLOR_TRANSITION_MS = 110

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

/**
 * Animates color changes within the same theme (e.g., press pulses, toggle highlights, site bar
 * colors), but snaps immediately when the app theme mode switches (Auto/Light/Dark/AMOLED/M3) so
 * child pills and toolbars never flash the previous theme's background for a frame or two.
 */
@Composable
fun rememberThemeAwareColor(
    targetValue: Color,
    animationSpec: FiniteAnimationSpec<Color>,
    label: String,
    snapImmediately: Boolean = false
): Color {
    val appTheme = LocalAppTheme.current
    val currentThemeKey = Triple(
        (if (appTheme.isDark) 1 else 0) or
            (if (appTheme.isAmoled) 2 else 0) or
            (if (appTheme.isMaterialDesignUi) 4 else 0),
        appTheme.uiDesignTier,
        appTheme.primary
    )
    val lastThemeKey = remember { mutableStateOf(currentThemeKey) }
    val themeJustChanged = lastThemeKey.value != currentThemeKey
    SideEffect {
        lastThemeKey.value = currentThemeKey
    }
    val shouldSnap = themeJustChanged || snapImmediately
    val animated by animateColorAsState(
        targetValue = targetValue,
        animationSpec = if (shouldSnap) snap() else animationSpec,
        label = label
    )
    return if (shouldSnap) targetValue else animated
}

@Composable
fun BrowsonTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    amoledMode: Boolean = false,
    materialDesignUi: Boolean = false,
    uiDesignTier: UiDesignTier = UiDesignTier.NORMAL,
    blurUiEnabled: Boolean = false,
    floatingToolbarEnabled: Boolean = false,
    pillAddressBarEnabled: Boolean = false,
    floatingAddressBarEnabled: Boolean = false,
    narrowBarsEnabled: Boolean = false,
    reduceAnimations: Boolean = false,
    animationScale: Float = 1f,
    animationType: AnimationType = AnimationType.NORMAL,
    uiGradientId: String? = null,
    customPrimaryHex: Long? = null,
    isIncognito: Boolean = false,
    useTopBarForStatusBar: Boolean = false,
    useToolbarForNavigationBar: Boolean = true,
    statusBarColorOverride: Color? = null,
    navigationBarColorOverride: Color? = null,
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
    val tierPalette = paletteForUiDesignTier(uiDesignTier, isDark)
    val explicitGradient = if (!isIncognito) {
        UiGradientPresets.find { it.id == uiGradientId }?.colorsFor(isDark)
    } else {
        null
    }
    val tierAtmosphereGradient = if (!isAmoled && !materialDesignUi && explicitGradient == null && tierPalette.backgroundEnd != null) {
        listOf(tierPalette.background, tierPalette.backgroundEnd)
    } else {
        null
    }
    val resolvedGradient = explicitGradient ?: tierAtmosphereGradient
    val customPrimary = customPrimaryHex?.let { Color(it) }
    val incognitoPrimary = if (isDark) IncognitoPurpleDark else IncognitoPurpleLight
    val incognitoSecondary = if (isDark) IncognitoPurpleSecondaryDark else IncognitoPurpleSecondaryLight
    val incognitoBarBg = if (isDark) IncognitoBarBgDark else IncognitoBarBgLight
    val accentOverride = if (isIncognito) incognitoPrimary else customPrimary

    val expressiveScheme: ColorScheme? = if (materialDesignUi) {
        val baseScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }.getOrElse {
                materialExpressiveFallbackScheme(isDark)
            }
        } else {
            materialExpressiveFallbackScheme(isDark)
        }
        val withAccent = if (accentOverride != null) {
            val onCustomPrimary = if (ColorUtils.calculateLuminance(accentOverride.toArgb()) > 0.55) {
                Color(0xFF0B1115)
            } else {
                Color.White
            }
            if (isIncognito) {
                baseScheme.copy(
                    primary = incognitoPrimary,
                    onPrimary = onCustomPrimary,
                    primaryContainer = incognitoPrimary.copy(alpha = if (isDark) 0.28f else 0.16f),
                    onPrimaryContainer = baseScheme.onSurface,
                    secondary = incognitoSecondary,
                    secondaryContainer = incognitoSecondary.copy(alpha = if (isDark) 0.24f else 0.15f),
                    onSecondaryContainer = baseScheme.onSurface,
                    tertiary = incognitoSecondary,
                    tertiaryContainer = incognitoSecondary.copy(alpha = if (isDark) 0.22f else 0.14f),
                    onTertiaryContainer = baseScheme.onSurface
                )
            } else {
                baseScheme.copy(
                    primary = accentOverride,
                    onPrimary = onCustomPrimary,
                    primaryContainer = accentOverride.copy(alpha = if (isDark) 0.28f else 0.16f),
                    onPrimaryContainer = baseScheme.onSurface
                )
            }
        } else {
            baseScheme
        }
        if (isAmoled) {
            withAccent.copy(
                background = AmoledBackground,
                surface = AmoledBackground,
                surfaceContainerLowest = AmoledBackground,
                surfaceContainerLow = SectionCardBgAmoled,
                surfaceContainer = AmoledSurface,
                surfaceContainerHigh = SearchBarBgAmoled,
                surfaceContainerHighest = AmoledSurfaceVariant,
                surfaceVariant = AmoledSurfaceVariant,
                onSurface = AmoledOnSurface,
                onSurfaceVariant = AmoledOnSurfaceVariant
            )
        } else {
            withAccent
        }
    } else {
        null
    }

    val colorScheme: ColorScheme
    val appThemeColors: AppThemeColors

    if (expressiveScheme != null) {
        colorScheme = expressiveScheme
        val expressiveOutline = expressiveScheme.outlineVariant.copy(alpha = if (isDark) 0.50f else 0.55f)
        appThemeColors = AppThemeColors(
            mode = resolvedMode,
            isDark = isDark,
            isAmoled = isAmoled,
            isIncognito = isIncognito,
            isMaterialDesignUi = true,
            uiDesignTier = uiDesignTier,
            blurUiEnabled = blurUiEnabled,
            floatingToolbarEnabled = floatingToolbarEnabled,
            pillAddressBarEnabled = pillAddressBarEnabled,
            floatingAddressBarEnabled = floatingAddressBarEnabled,
            narrowBarsEnabled = narrowBarsEnabled,
            background = explicitGradient?.first() ?: expressiveScheme.background,
            surface = expressiveScheme.surface,
            surfaceVariant = expressiveScheme.surfaceContainerHighest,
            topBarBg = when {
                isIncognito -> incognitoBarBg
                explicitGradient != null -> explicitGradient.first()
                isAmoled -> AmoledBackground
                else -> expressiveScheme.surfaceContainerLow
            },
            topBarBorder = if (isIncognito) incognitoPrimary.copy(alpha = if (isDark) 0.35f else 0.28f) else expressiveOutline,
            cardBg = if (isAmoled) SectionCardBgAmoled else expressiveScheme.surfaceContainerLow,
            cardBorder = expressiveOutline,
            searchBarBg = if (isAmoled) SearchBarBgAmoled else expressiveScheme.surfaceContainerHigh,
            searchBarBorder = expressiveScheme.outlineVariant.copy(alpha = if (isDark) 0.42f else 0.48f),
            iconBg = if (isAmoled) expressiveScheme.primary.copy(alpha = 0.16f) else expressiveScheme.secondaryContainer,
            iconBorder = if (isAmoled) expressiveScheme.primary.copy(alpha = 0.30f) else expressiveOutline,
            speedDialAddBg = if (isAmoled) expressiveScheme.primary.copy(alpha = 0.18f) else expressiveScheme.primaryContainer,
            bookmarkAddBg = if (isAmoled) expressiveScheme.tertiary.copy(alpha = 0.18f) else expressiveScheme.tertiaryContainer,
            toolbarBg = when {
                isIncognito -> incognitoBarBg
                explicitGradient != null -> explicitGradient.last()
                isAmoled -> AmoledSurface
                else -> expressiveScheme.surfaceContainer
            },
            toolbarBorder = if (isIncognito) incognitoPrimary.copy(alpha = if (isDark) 0.35f else 0.28f) else expressiveOutline,
            primary = expressiveScheme.primary,
            secondary = expressiveScheme.tertiary,
            onSurface = expressiveScheme.onSurface,
            onSurfaceVariant = expressiveScheme.onSurfaceVariant,
            reduceAnimations = reduceAnimations,
            animationScale = animationScale.coerceIn(0f, 1f),
            animationType = animationType,
            uiGradientId = if (explicitGradient != null) uiGradientId else null,
            uiGradientColors = resolvedGradient,
            explicitUiGradientColors = explicitGradient,
            customPrimaryColor = accentOverride
        )
    } else {
        // Pure Jetpack Compose UI, theme & colors only (no M3 dynamic/tonal expressive palette)
        val baseBg = if (isAmoled) AmoledBackground else tierPalette.background
        val baseSurface = if (isAmoled) AmoledSurface else tierPalette.surface
        val baseSurfaceVariant = if (isAmoled) AmoledSurfaceVariant else tierPalette.surfaceVariant
        val baseOutline = if (isAmoled) tierPalette.cardBorder.copy(alpha = 0.65f) else tierPalette.cardBorder
        val effectivePrimary = if (isIncognito) incognitoPrimary else (customPrimary ?: tierPalette.primary)
        val effectiveSecondary = if (isIncognito) incognitoSecondary else tierPalette.secondary
        val baseIconBg = when {
            isIncognito -> effectivePrimary.copy(alpha = if (isDark) 0.18f else 0.11f)
            isAmoled -> tierPalette.primary.copy(alpha = 0.14f)
            else -> tierPalette.iconBg
        }
        val baseIconBorder = when {
            isIncognito -> effectivePrimary.copy(alpha = if (isDark) 0.34f else 0.24f)
            isAmoled -> tierPalette.primary.copy(alpha = 0.28f)
            else -> tierPalette.iconBorder
        }
        val cardBgResolved = if (isAmoled) SectionCardBgAmoled else tierPalette.cardBg
        val onPrimaryResolved = if (ColorUtils.calculateLuminance(effectivePrimary.toArgb()) > 0.55) {
            Color(0xFF0B1115)
        } else {
            Color.White
        }

        appThemeColors = AppThemeColors(
            mode = resolvedMode,
            isDark = isDark,
            isAmoled = isAmoled,
            isIncognito = isIncognito,
            isMaterialDesignUi = false,
            uiDesignTier = uiDesignTier,
            blurUiEnabled = blurUiEnabled,
            floatingToolbarEnabled = floatingToolbarEnabled,
            pillAddressBarEnabled = pillAddressBarEnabled,
            floatingAddressBarEnabled = floatingAddressBarEnabled,
            narrowBarsEnabled = narrowBarsEnabled,
            background = explicitGradient?.first() ?: baseBg,
            surface = baseSurface,
            surfaceVariant = baseSurfaceVariant,
            topBarBg = when {
                isIncognito -> incognitoBarBg
                explicitGradient != null -> explicitGradient.first()
                isAmoled -> AmoledBackground
                else -> baseSurface
            },
            topBarBorder = if (isIncognito) effectivePrimary.copy(alpha = if (isDark) 0.30f else 0.22f) else baseOutline,
            cardBg = cardBgResolved,
            cardBorder = baseOutline,
            searchBarBg = if (isAmoled) SearchBarBgAmoled else tierPalette.searchBarBg,
            searchBarBorder = when {
                isIncognito -> effectivePrimary.copy(alpha = if (isDark) 0.40f else 0.30f)
                isAmoled -> tierPalette.primary.copy(alpha = 0.26f)
                else -> tierPalette.searchBarBorder
            },
            iconBg = baseIconBg,
            iconBorder = baseIconBorder,
            speedDialAddBg = when {
                isIncognito -> effectivePrimary.copy(alpha = if (isDark) 0.22f else 0.14f)
                isAmoled -> tierPalette.primary.copy(alpha = 0.16f)
                else -> tierPalette.speedDialAddBg
            },
            bookmarkAddBg = when {
                isIncognito -> effectivePrimary.copy(alpha = if (isDark) 0.18f else 0.12f)
                isAmoled -> tierPalette.secondary.copy(alpha = 0.16f)
                else -> tierPalette.bookmarkAddBg
            },
            toolbarBg = when {
                isIncognito -> incognitoBarBg
                explicitGradient != null -> explicitGradient.last()
                isAmoled -> AmoledSurface
                else -> tierPalette.toolbarBg
            },
            toolbarBorder = when {
                isIncognito -> effectivePrimary.copy(alpha = if (isDark) 0.32f else 0.24f)
                isAmoled -> tierPalette.primary.copy(alpha = 0.24f)
                else -> tierPalette.toolbarBorder
            },
            primary = effectivePrimary,
            secondary = effectiveSecondary,
            onSurface = if (isAmoled) AmoledOnSurface else tierPalette.onSurface,
            onSurfaceVariant = if (isAmoled) AmoledOnSurfaceVariant else tierPalette.onSurfaceVariant,
            reduceAnimations = reduceAnimations,
            animationScale = animationScale.coerceIn(0f, 1f),
            animationType = animationType,
            uiGradientId = if (explicitGradient != null) uiGradientId else null,
            uiGradientColors = resolvedGradient,
            explicitUiGradientColors = explicitGradient,
            customPrimaryColor = accentOverride
        )

        colorScheme = if (isDark) {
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
    }

    val finalAppThemeColors = appThemeColors
    val finalColorScheme = colorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val activeStatusColor = statusBarColorOverride
                    ?: finalAppThemeColors.explicitUiGradientColors?.first()
                    ?: if (useTopBarForStatusBar) finalAppThemeColors.topBarBg else finalAppThemeColors.searchBarBg
                val activeNavColor = navigationBarColorOverride
                    ?: finalAppThemeColors.explicitUiGradientColors?.last()
                    ?: if (useToolbarForNavigationBar) finalAppThemeColors.toolbarBg else finalAppThemeColors.background
                val windowBgArgb = finalAppThemeColors.background.toArgb()
                if ((window.decorView.background as? ColorDrawable)?.color != windowBgArgb) {
                    window.setBackgroundDrawable(ColorDrawable(windowBgArgb))
                }
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = ColorUtils.calculateLuminance(activeStatusColor.toArgb()) > 0.45
                insetsController.isAppearanceLightNavigationBars = ColorUtils.calculateLuminance(activeNavColor.toArgb()) > 0.45
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = false
                }
            }
        }
    }

    val popupMenuCorner = when (uiDesignTier) {
        UiDesignTier.LITE -> 4.dp
        UiDesignTier.LITE_BALANCE -> 5.dp
        UiDesignTier.NORMAL -> if (materialDesignUi) 18.dp else 16.dp
        UiDesignTier.HIGH_BALANCE -> 18.dp
        UiDesignTier.HIGH -> 20.dp
    }

    val effectiveShapes = if (materialDesignUi) {
        Shapes(
            extraSmall = RoundedCornerShape(popupMenuCorner),
            small = RoundedCornerShape(14.dp),
            medium = RoundedCornerShape(22.dp),
            large = RoundedCornerShape(28.dp),
            extraLarge = RoundedCornerShape(36.dp)
        )
    } else {
        when (uiDesignTier) {
            UiDesignTier.LITE -> Shapes(
                extraSmall = RoundedCornerShape(popupMenuCorner),
                small = RoundedCornerShape(6.dp),
                medium = RoundedCornerShape(8.dp),
                large = RoundedCornerShape(10.dp),
                extraLarge = RoundedCornerShape(14.dp)
            )
            UiDesignTier.LITE_BALANCE -> Shapes(
                extraSmall = RoundedCornerShape(popupMenuCorner),
                small = RoundedCornerShape(8.dp),
                medium = RoundedCornerShape(10.dp),
                large = RoundedCornerShape(14.dp),
                extraLarge = RoundedCornerShape(16.dp)
            )
            UiDesignTier.NORMAL -> Shapes(
                extraSmall = RoundedCornerShape(popupMenuCorner),
                small = RoundedCornerShape(8.dp),
                medium = RoundedCornerShape(12.dp),
                large = RoundedCornerShape(16.dp),
                extraLarge = RoundedCornerShape(20.dp)
            )
            UiDesignTier.HIGH_BALANCE -> Shapes(
                extraSmall = RoundedCornerShape(popupMenuCorner),
                small = RoundedCornerShape(10.dp),
                medium = RoundedCornerShape(14.dp),
                large = RoundedCornerShape(20.dp),
                extraLarge = RoundedCornerShape(24.dp)
            )
            UiDesignTier.HIGH -> Shapes(
                extraSmall = RoundedCornerShape(popupMenuCorner),
                small = RoundedCornerShape(12.dp),
                medium = RoundedCornerShape(16.dp),
                large = RoundedCornerShape(24.dp),
                extraLarge = RoundedCornerShape(28.dp)
            )
        }
    }

    val effectiveTypography = if (materialDesignUi) {
        Typography.copy(
            displayLarge = Typography.displayLarge.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.0).sp),
            headlineMedium = Typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
            headlineSmall = Typography.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
            titleLarge = Typography.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.25).sp),
            titleMedium = Typography.titleMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.05).sp),
            titleSmall = Typography.titleSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
            labelLarge = Typography.labelLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.15.sp),
            labelMedium = Typography.labelMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.25.sp)
        )
    } else {
        Typography
    }

    CompositionLocalProvider(LocalAppTheme provides finalAppThemeColors) {
        MaterialTheme(
            colorScheme = finalColorScheme,
            typography = effectiveTypography,
            shapes = effectiveShapes,
            content = content
        )
    }
}

private fun materialExpressiveFallbackScheme(isDark: Boolean): ColorScheme = if (isDark) {
    darkColorScheme(
        primary = Color(0xFFB7C4FF),
        onPrimary = Color(0xFF152A7A),
        primaryContainer = Color(0xFF2D4396),
        onPrimaryContainer = Color(0xFFDDE1FF),
        secondary = Color(0xFFC3C5DD),
        onSecondary = Color(0xFF2C2F42),
        secondaryContainer = Color(0xFF424659),
        onSecondaryContainer = Color(0xFFDFE1F9),
        tertiary = Color(0xFFFFB0C9),
        onTertiary = Color(0xFF561D35),
        tertiaryContainer = Color(0xFF71334C),
        onTertiaryContainer = Color(0xFFFFD9E3),
        background = Color(0xFF121318),
        onBackground = Color(0xFFE3E2E9),
        surface = Color(0xFF121318),
        onSurface = Color(0xFFE3E2E9),
        surfaceVariant = Color(0xFF45464F),
        onSurfaceVariant = Color(0xFFC6C5D0),
        surfaceContainerLowest = Color(0xFF0D0E13),
        surfaceContainerLow = Color(0xFF1A1B21),
        surfaceContainer = Color(0xFF1E1F25),
        surfaceContainerHigh = Color(0xFF292A2F),
        surfaceContainerHighest = Color(0xFF34343A),
        outline = Color(0xFF90909A),
        outlineVariant = Color(0xFF45464F)
    )
} else {
    lightColorScheme(
        primary = Color(0xFF4355B9),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFDEE0FF),
        onPrimaryContainer = Color(0xFF00105C),
        secondary = Color(0xFF5B5D72),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFE0E1F9),
        onSecondaryContainer = Color(0xFF181A2C),
        tertiary = Color(0xFF8C4A63),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFFFD9E3),
        onTertiaryContainer = Color(0xFF3A071F),
        background = Color(0xFFFAF8FF),
        onBackground = Color(0xFF1A1B21),
        surface = Color(0xFFFAF8FF),
        onSurface = Color(0xFF1A1B21),
        surfaceVariant = Color(0xFFE3E1EC),
        onSurfaceVariant = Color(0xFF45464F),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF4F2FA),
        surfaceContainer = Color(0xFFEEEDF4),
        surfaceContainerHigh = Color(0xFFE8E7EF),
        surfaceContainerHighest = Color(0xFFE2E2E9),
        outline = Color(0xFF767680),
        outlineVariant = Color(0xFFC6C5D0)
    )
}

/**
 * Applies a backdrop-only blur when the user's Blur UI setting is enabled on Android 12+ (API 31+).
 * Always attach this to a sibling background layer behind content — never to a container holding
 * foreground text, icons, or pill capsules.
 */
fun Modifier.browsonBackdropBlur(
    enabled: Boolean,
    radius: Dp = 14.dp
): Modifier = if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    this.blur(radius = radius, edgeTreatment = BlurredEdgeTreatment.Unbounded)
} else {
    this
}

const val BLUR_UI_OPACITY: Float = 0.90f

/**
 * Returns a frosted translucent tint when Blur UI is enabled so layers softly blend on all API
 * levels, while staying solid/crisp when Blur UI is disabled.
 */
fun Color.frostedSurface(
    enabled: Boolean,
    alphaFactor: Float = BLUR_UI_OPACITY
): Color = if (enabled) this.copy(alpha = (this.alpha * alphaFactor).coerceIn(0f, 1f)) else this

