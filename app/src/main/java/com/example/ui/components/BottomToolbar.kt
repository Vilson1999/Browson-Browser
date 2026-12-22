package com.example.ui.components

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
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
    wallpaperBlurBitmap: Bitmap? = null,
    wallpaperTintColorArgb: Int? = null
) {
    val appTheme = LocalAppTheme.current
    val hasWallpaperTint = wallpaperTintColorArgb != null
    val effectiveBarColorArgb = wallpaperTintColorArgb ?: siteBarColorArgb
    val hasSiteBarColor = effectiveBarColorArgb != null
    val isLightSiteBar = effectiveBarColorArgb?.let { SiteThemeColorExtractor.isLightColor(it) } ?: false
    val toolbarSurfaceBg = rememberThemeAwareColor(
        targetValue = effectiveBarColorArgb?.let { Color(it) } ?: appTheme.toolbarBg,
        animationSpec = appTheme.colorMotionSpec(baseMs = 200),
        label = "bottom_toolbar_bg_color"
    )
    val iconColor = when {
        !hasSiteBarColor -> appTheme.onSurface
        isLightSiteBar -> Color(0xFF111827)
        else -> Color.White
    }
    val iconDisabledColor = when {
        !hasSiteBarColor -> appTheme.onSurfaceVariant.copy(alpha = 0.35f)
        isLightSiteBar -> Color(0xFF111827).copy(alpha = 0.35f)
        else -> Color.White.copy(alpha = 0.38f)
    }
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

    val isFloating = isFloatingOverride ?: appTheme.usesFloatingToolbar
    val toolbarShape = remember(isFloating, useUiDesignTierStyle, appTheme.uiDesignTier) {
        when {
            isFloating -> RoundedCornerShape(999.dp)
            useUiDesignTierStyle -> {
                val topCorner = when (appTheme.uiDesignTier) {
                    UiDesignTier.LITE -> 14.dp
                    UiDesignTier.LITE_BALANCE -> 16.dp
                    UiDesignTier.NORMAL -> 8.dp
                    UiDesignTier.HIGH_BALANCE -> 28.dp
                    UiDesignTier.HIGH -> 32.dp
                }
                RoundedCornerShape(topStart = topCorner, topEnd = topCorner)
            }
            else -> RoundedCornerShape(0.dp)
        }
    }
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
                if (hasWallpaperTint && isFloating) {
                    Modifier.background(Color.Transparent)
                } else {
                    Modifier
                }
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ClosedTabUndoPill(
            visible = showClosedTabPopup,
            onUndo = onUndoCloseTab,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
        )

        val effectiveBorderColor = when {
            !hasSiteBarColor -> appTheme.toolbarBorder.copy(alpha = if (isFloating) 0.80f else 0.65f)
            isLightSiteBar -> Color.Black.copy(alpha = 0.14f)
            else -> Color.White.copy(alpha = 0.22f)
        }
        Box(modifier = Modifier.fillMaxWidth()) {
            if (hasWallpaperTint) {
                // Blurred wallpaper strip spanning toolbar + navigation bar area
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(RoundedCornerShape(0.dp))
                ) {
                    wallpaperBlurBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        Modifier.blur(radius = 22.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                                    } else {
                                        Modifier
                                    }
                                )
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(toolbarSurfaceBg.copy(alpha = if (isFloating) 0.68f else 0.72f))
                    )
                }
            } else if (isFloating) {
                val pillBackdropBg = if (appTheme.isDark) Color.Black else appTheme.background
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .then(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                Modifier.blur(radius = 8.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
                            } else {
                                Modifier
                            }
                        )
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    pillBackdropBg.copy(alpha = 0.18f),
                                    pillBackdropBg.copy(alpha = 0.55f),
                                    pillBackdropBg.copy(alpha = 0.85f)
                                )
                            )
                        )
                )
            }
            Surface(
                shape = toolbarShape,
                color = when {
                    hasWallpaperTint && isFloating -> toolbarSurfaceBg.copy(alpha = 0.48f)
                    hasWallpaperTint -> Color.Transparent
                    isFloating -> toolbarSurfaceBg.copy(alpha = 0.90f)
                    else -> toolbarSurfaceBg
                },
                border = if (isFloating) {
                    BorderStroke(appTheme.cardBorderWidthDp, effectiveBorderColor)
                } else {
                    BorderStroke(0.5.dp, effectiveBorderColor)
                },
                tonalElevation = if (isFloating && !hasSiteBarColor && !appTheme.isAmoled && appTheme.uiDesignTier != UiDesignTier.LITE) 2.dp else 0.dp,
                shadowElevation = if (isFloating && !hasWallpaperTint) appTheme.floatingBarShadowElevation else if (appTheme.isAmoled || hasWallpaperTint) 0.dp else 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isFloating && includeNavigationBarsPadding) {
                            Modifier.navigationBarsPadding()
                        } else {
                            Modifier
                        }
                    )
                    .then(
                        if (isFloating) {
                            Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 4.dp)
                        } else {
                            Modifier
                        }
                    )
                    .then(swipeModifier)
                    .testTag("bottom_toolbar")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (!isFloating && includeNavigationBarsPadding) Modifier.navigationBarsPadding() else Modifier)
                            .height(if (isFloating) 44.dp else 38.4.dp)
                    ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = if (isFloating) 10.dp else 6.dp),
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
