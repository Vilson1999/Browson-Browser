package com.example.ui.components

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import com.example.ui.theme.browsonBackdropBlur
import com.example.ui.theme.frostedSurface
import com.example.ui.theme.rememberThemeAwareColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Brightness4
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BrowserToolCatalog
import com.example.model.UiDesignTier
import com.example.ui.theme.LocalAppTheme
import com.example.webview.SiteThemeColorExtractor
import kotlinx.coroutines.delay

@Composable
fun BottomToolbar(
    canGoBack: Boolean,
    canGoForward: Boolean,
    tabsCount: Int,
    onBackClick: () -> Unit,
    onForwardClick: () -> Unit,
    onHomeClick: () -> Unit,
    onTabsClick: () -> Unit,
    onMenuClick: () -> Unit,
    toolbarToolIds: List<String> = BrowserToolCatalog.DEFAULT_ACTIVE_TOOLBAR_IDS,
    onToolAction: (String) -> Unit = {},
    showClosedTabPopup: Boolean = false,
    closedTabTitle: String? = null,
    closedTabId: String? = null,
    onUndoCloseTab: () -> Unit = {},
    onDismissClosedTabPopup: () -> Unit = {},
    modifier: Modifier = Modifier,
    includeNavigationBarsPadding: Boolean = true,
    swipeToSwitchTabsEnabled: Boolean = true,
    onSwipeTab: (Int) -> Unit = {},
    isFloatingOverride: Boolean? = null,
    useUiDesignTierStyle: Boolean = false,
    siteBarColorArgb: Int? = null,
    wallpaperTintColorArgb: Int? = null,
    forceSolidThemeBar: Boolean = false,
    floatingBackdropColor: Color? = null,
    overrideBarBgColor: Color? = null
) {
    val appTheme = LocalAppTheme.current
    val hasWallpaperTint = !forceSolidThemeBar && wallpaperTintColorArgb != null
    val effectiveBarColorArgb = if (forceSolidThemeBar) null else (wallpaperTintColorArgb ?: siteBarColorArgb)
    val hasSiteBarColor = effectiveBarColorArgb != null
    val isLightSiteBar = effectiveBarColorArgb?.let { SiteThemeColorExtractor.isLightColor(it) } ?: false
    val colorAnimSpec = appTheme.barColorMotionSpec()
    val lastForceSolidThemeBar = remember { mutableStateOf(forceSolidThemeBar) }
    val forceSolidJustToggled = lastForceSolidThemeBar.value != forceSolidThemeBar
    SideEffect {
        lastForceSolidThemeBar.value = forceSolidThemeBar
    }
    val isFloating = isFloatingOverride ?: appTheme.usesFloatingToolbar
    val forceOpaqueFloating = isFloating && !appTheme.allowBlur
    // Animate the full resolved color so switching Home -> Web transitions smoothly.
    // When floating toolbar has Blur UI off, keep it completely opaque with no transparency.
    val targetSolidBarBg = overrideBarBgColor ?: when {
        forceSolidThemeBar -> appTheme.toolbarBg
        hasWallpaperTint -> if (forceOpaqueFloating) {
            appTheme.toolbarBg
        } else {
            wallpaperTintColorArgb?.let { Color(it).copy(alpha = 0.10f) } ?: appTheme.toolbarBg
        }
        else -> siteBarColorArgb?.let { Color(it) } ?: appTheme.toolbarBg
    }
    val rawSolidBarBg = if (overrideBarBgColor != null) {
        overrideBarBgColor
    } else {
        rememberThemeAwareColor(
            targetValue = targetSolidBarBg,
            animationSpec = colorAnimSpec,
            label = "bottom_toolbar_bg_color",
            snapImmediately = forceSolidJustToggled
        )
    }
    val solidBarBg = if (forceOpaqueFloating) rawSolidBarBg.copy(alpha = 1f) else rawSolidBarBg
    val animatedFloatingBackdrop = rememberThemeAwareColor(
        targetValue = floatingBackdropColor ?: Color.Transparent,
        animationSpec = colorAnimSpec,
        label = "bottom_toolbar_floating_backdrop",
        snapImmediately = forceSolidJustToggled
    )
    val iconColor = rememberThemeAwareColor(
        targetValue = when {
            !hasSiteBarColor -> appTheme.onSurface
            isLightSiteBar -> Color(0xFF111827)
            else -> Color.White
        },
        animationSpec = colorAnimSpec,
        label = "bottom_toolbar_icon_color",
        snapImmediately = forceSolidJustToggled
    )
    val iconDisabledColor = rememberThemeAwareColor(
        targetValue = when {
            !hasSiteBarColor -> appTheme.onSurfaceVariant.copy(alpha = 0.35f)
            isLightSiteBar -> Color(0xFF111827).copy(alpha = 0.35f)
            else -> Color.White.copy(alpha = 0.38f)
        },
        animationSpec = colorAnimSpec,
        label = "bottom_toolbar_icon_disabled_color",
        snapImmediately = forceSolidJustToggled
    )
    val density = LocalDensity.current
    val swipeThresholdPx = remember(density) { with(density) { 48.dp.toPx() } }
    var accumulatedDragX by remember { mutableFloatStateOf(0f) }
    var swipeTriggered by remember { mutableStateOf(false) }

    LaunchedEffect(showClosedTabPopup, closedTabId) {
        if (showClosedTabPopup) {
            delay(3000L)
            onDismissClosedTabPopup()
        }
    }

    val isNarrow = appTheme.usesNarrowBars
    val geometrySpec = appTheme.motionSpec<androidx.compose.ui.unit.Dp>(
        baseMs = 260,
        dampingRatio = 0.86f,
        baseStiffness = 400f
    )
    val floatingPillCorner = if (isNarrow) 22.dp else 28.dp
    val targetTopCorner = when {
        isFloating -> floatingPillCorner
        useUiDesignTierStyle -> when (appTheme.uiDesignTier) {
            UiDesignTier.LITE -> 14.dp
            UiDesignTier.LITE_BALANCE -> 16.dp
            UiDesignTier.NORMAL -> 8.dp
            UiDesignTier.HIGH_BALANCE -> 28.dp
            UiDesignTier.HIGH -> 32.dp
        }
        else -> 0.dp
    }
    val targetBottomCorner = if (isFloating) floatingPillCorner else 0.dp
    val animatedTopCorner by animateDpAsState(targetTopCorner, animationSpec = geometrySpec, label = "toolbar_top_corner")
    val animatedBottomCorner by animateDpAsState(targetBottomCorner, animationSpec = geometrySpec, label = "toolbar_bottom_corner")
    val animatedOuterHPad by animateDpAsState(if (isFloating) 16.dp else 0.dp, animationSpec = geometrySpec, label = "toolbar_outer_hpad")
    val animatedOuterVPad by animateDpAsState(if (isFloating) 4.dp else 0.dp, animationSpec = geometrySpec, label = "toolbar_outer_vpad")
    val targetBarHeight = if (isFloating) {
        if (isNarrow) 44.dp else 56.dp
    } else {
        if (isNarrow) 38.4.dp else 48.dp
    }
    val animatedBarHeight by animateDpAsState(targetBarHeight, animationSpec = geometrySpec, label = "toolbar_height")
    val animatedRowHPad by animateDpAsState(if (isFloating) 10.dp else 6.dp, animationSpec = geometrySpec, label = "toolbar_row_hpad")
    val animatedBorderWidth by animateDpAsState(
        if (isFloating) appTheme.cardBorderWidthDp else 0.5.dp,
        animationSpec = geometrySpec,
        label = "toolbar_border_width"
    )
    val animatedShadowElevation by animateDpAsState(
        if (isFloating && !hasWallpaperTint) appTheme.floatingBarShadowElevation else if (appTheme.isAmoled || hasWallpaperTint) 0.dp else 1.dp,
        animationSpec = geometrySpec,
        label = "toolbar_shadow_elevation"
    )
    val toolbarShape = RoundedCornerShape(
        topStart = animatedTopCorner.coerceAtLeast(0.dp),
        topEnd = animatedTopCorner.coerceAtLeast(0.dp),
        bottomStart = animatedBottomCorner.coerceAtLeast(0.dp),
        bottomEnd = animatedBottomCorner.coerceAtLeast(0.dp)
    )
    val swipeModifier = if (swipeToSwitchTabsEnabled) {
        Modifier.pointerInput(swipeThresholdPx) {
            detectHorizontalDragGestures(
                onDragStart = {
                    accumulatedDragX = 0f
                    swipeTriggered = false
                },
                onDragCancel = {
                    accumulatedDragX = 0f
                    swipeTriggered = false
                },
                onDragEnd = {
                    accumulatedDragX = 0f
                    swipeTriggered = false
                },
                onHorizontalDrag = { _, dragAmount ->
                    if (swipeTriggered) return@detectHorizontalDragGestures
                    accumulatedDragX += dragAmount
                    if (accumulatedDragX <= -swipeThresholdPx) {
                        swipeTriggered = true
                        onSwipeTab(1)
                    } else if (accumulatedDragX >= swipeThresholdPx) {
                        swipeTriggered = true
                        onSwipeTab(-1)
                    }
                }
            )
        }
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                when {
                    hasWallpaperTint && isFloating -> Modifier.background(Color.Transparent)
                    isFloating && floatingBackdropColor != null && !appTheme.allowBlur -> Modifier.background(animatedFloatingBackdrop)
                    else -> Modifier
                }
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ClosedTabUndoPill(
            visible = showClosedTabPopup,
            onUndo = onUndoCloseTab,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
        )

        val effectiveBorderColor = rememberThemeAwareColor(
            targetValue = when {
                !hasSiteBarColor -> if (appTheme.allowTransparency && !forceOpaqueFloating) {
                    appTheme.toolbarBorder.copy(alpha = if (isFloating) 0.80f else 0.65f)
                } else {
                    appTheme.toolbarBorder
                }
                isLightSiteBar -> Color.Black.copy(alpha = 0.14f)
                else -> Color.White.copy(alpha = 0.22f)
            },
            animationSpec = colorAnimSpec,
            label = "bottom_toolbar_border_color",
            snapImmediately = forceSolidJustToggled
        )
        val useGradientToolbar = !hasSiteBarColor && !hasWallpaperTint && overrideBarBgColor == null && appTheme.hasExplicitUiGradient
        val gradientBarBrush = if (useGradientToolbar) appTheme.uiGradientBarBrush else null
        Box(modifier = Modifier.fillMaxWidth()) {
            val renderFullBackdrop = !isFloating || forceSolidThemeBar || (appTheme.allowBlur && floatingBackdropColor != null)
            if (renderFullBackdrop || includeNavigationBarsPadding) {
                val backdropColor = if (isFloating && !forceSolidThemeBar && floatingBackdropColor != null) {
                    animatedFloatingBackdrop
                } else {
                    solidBarBg
                }
                val useGradientBackdrop = gradientBarBrush != null && (!isFloating || forceSolidThemeBar)
                Box(
                    modifier = Modifier
                        .then(
                            if (renderFullBackdrop) {
                                Modifier.matchParentSize()
                            } else {
                                Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .windowInsetsBottomHeight(WindowInsets.navigationBars)
                            }
                        )
                        .clipToBounds()
                ) {
                    val frostedBarBrush = if (useGradientBackdrop) {
                        appTheme.uiGradientFrostedBarBrush(enabled = appTheme.allowBlur, alphaFactor = 0.50f)
                    } else {
                        null
                    }
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .browsonBackdropBlur(enabled = appTheme.allowBlur, radius = 14.dp)
                            .then(
                                if (frostedBarBrush != null) {
                                    Modifier.background(frostedBarBrush)
                                } else {
                                    Modifier.background(backdropColor.frostedSurface(enabled = appTheme.allowBlur, alphaFactor = 0.50f))
                                }
                            )
                    )
                }
            }
            val floatingPillUsesGradient = isFloating && gradientBarBrush != null
            Surface(
                shape = toolbarShape,
                color = when {
                    floatingPillUsesGradient -> Color.Transparent
                    isFloating -> solidBarBg
                    else -> Color.Transparent
                },
                border = BorderStroke(animatedBorderWidth.coerceAtLeast(0.dp), effectiveBorderColor),
                tonalElevation = if (isFloating && !hasSiteBarColor && !hasWallpaperTint && !appTheme.isAmoled && appTheme.allowTransparency && appTheme.allowBlur) 2.dp else 0.dp,
                shadowElevation = animatedShadowElevation.coerceAtLeast(0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isFloating && includeNavigationBarsPadding) {
                            Modifier.navigationBarsPadding()
                        } else {
                            Modifier
                        }
                    )
                    .padding(
                        horizontal = animatedOuterHPad.coerceAtLeast(0.dp),
                        vertical = animatedOuterVPad.coerceAtLeast(0.dp)
                    )
                    .then(swipeModifier)
                    .testTag("bottom_toolbar")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (floatingPillUsesGradient) {
                                Modifier.background(gradientBarBrush)
                            } else {
                                Modifier
                            }
                        )
                ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (!isFloating && includeNavigationBarsPadding) Modifier.navigationBarsPadding() else Modifier)
                            .height(animatedBarHeight.coerceAtLeast(0.dp))
                    ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = animatedRowHPad.coerceAtLeast(0.dp)),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                toolbarToolIds.forEach { toolId ->
                    when (toolId) {
                        "nav_back" -> BouncyIconButton(
                            onClick = onBackClick,
                            enabled = canGoBack,
                            modifier = Modifier.size(48.dp).testTag("toolbar_btn_back")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.nav_back),
                                tint = if (canGoBack) iconColor else iconDisabledColor,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        "nav_forward" -> BouncyIconButton(
                            onClick = onForwardClick,
                            enabled = canGoForward,
                            modifier = Modifier.size(48.dp).testTag("toolbar_btn_forward")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = stringResource(R.string.nav_forward),
                                tint = if (canGoForward) iconColor else iconDisabledColor,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        "nav_home" -> BouncyIconButton(
                            onClick = onHomeClick,
                            modifier = Modifier.size(48.dp).testTag("toolbar_btn_home")
                        ) {
                            Icon(
                                Icons.Filled.Home,
                                contentDescription = stringResource(R.string.nav_home),
                                tint = iconColor,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        "nav_tabs" -> BouncyIconButton(
                            onClick = onTabsClick,
                            modifier = Modifier.size(48.dp).testTag("toolbar_btn_tabs")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(21.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .border(1.6.dp, iconColor, RoundedCornerShape(5.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tabsCount.toString(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = iconColor
                                )
                            }
                        }

                        "nav_menu" -> BouncyIconButton(
                            onClick = onMenuClick,
                            modifier = Modifier.size(48.dp).testTag("toolbar_btn_me")
                        ) {
                            Icon(
                                Icons.Filled.Person,
                                contentDescription = stringResource(R.string.nav_me),
                                tint = iconColor,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        "dark_mode" -> BouncyIconButton(
                            onClick = { onToolAction("dark_mode") },
                            modifier = Modifier.size(48.dp).testTag("toolbar_btn_dark_mode")
                        ) {
                            val modeIcon = when {
                                appTheme.isAmoled -> Icons.Filled.Brightness4
                                appTheme.isDark -> Icons.Filled.DarkMode
                                else -> Icons.Filled.LightMode
                            }
                            val iconTint = if (hasSiteBarColor) {
                                iconColor
                            } else when {
                                appTheme.isAmoled -> Color(0xFF67E8F9)
                                appTheme.isDark -> Color(0xFF90CAF9)
                                else -> Color(0xFFF59E0B)
                            }
                            Icon(modeIcon, contentDescription = "Theme Switcher", tint = iconTint, modifier = Modifier.size(21.dp))
                        }

                        "close_app" -> BouncyIconButton(
                            onClick = { onToolAction("close_app") },
                            modifier = Modifier.size(48.dp).testTag("toolbar_btn_close_app")
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_power_bold),
                                contentDescription = stringResource(R.string.tool_close_app),
                                tint = if (hasSiteBarColor) iconColor else Color(0xFFE53935),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        else -> {
                            val tool = BrowserToolCatalog.getTool(toolId)
                            BouncyIconButton(
                                onClick = { onToolAction(toolId) },
                                modifier = Modifier.size(48.dp).testTag("toolbar_btn_$toolId")
                            ) {
                                Icon(tool.icon, contentDescription = tool.label, tint = iconColor, modifier = Modifier.size(21.dp))
                            }
                        }
                    }
                }
            }
                }
            }
            }
        }
    }
    }
}

@Composable
fun ClosedTabUndoPill(
    visible: Boolean,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    AnimatedVisibility(
        visible = visible,
        enter = appTheme.popupEnterTransition(160),
        exit = appTheme.popupExitTransition(120),
        modifier = modifier
    ) {
        Surface(
            color = appTheme.surfaceVariant,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, appTheme.cardBorder),
            tonalElevation = 2.dp,
            shadowElevation = 4.dp,
            modifier = Modifier
                .wrapContentWidth()
                .height(35.dp)
                .testTag("toolbar_closed_tab_undo_pill")
        ) {
            Row(
                modifier = Modifier
                    .wrapContentWidth()
                    .padding(start = 14.dp, end = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Tab closed",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = appTheme.onSurface,
                    maxLines = 1
                )
                BouncyTextButton(
                    onClick = onUndo,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(29.dp)
                        .testTag("toolbar_closed_tab_undo_btn")
                ) {
                    Text(
                        text = "Undo",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = appTheme.primary
                    )
                }
            }
        }
    }
}
