package com.example.ui

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.platform.testTag
import com.example.ui.theme.browsonBackdropBlur
import com.example.ui.theme.frostedSurface
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp as lerpDp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.UiDesignTier
import com.example.ui.components.BouncyDropdownMenuItem
import com.example.ui.components.BouncyIconButton
import com.example.ui.components.BrowsonDropdownMenu
import com.example.ui.components.bouncyClickable
import com.example.ui.theme.LocalAppTheme
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.webview.SiteThemeColorExtractor
import com.example.webview.SystemWebViewEngine

internal fun resolvePillAddressBarBackdropColor(
    pageBgColorArgb: Int?,
    isDark: Boolean,
    fallback: Color
): Color {
    if (pageBgColorArgb == null) {
        return if (isDark) Color.Black else fallback
    }
    val pageIsLight = SiteThemeColorExtractor.isLightColor(pageBgColorArgb)
    return when {
        isDark && pageIsLight -> Color.Black
        !isDark && !pageIsLight -> Color.White
        pageIsLight -> Color.White
        else -> Color.Black
    }
}

@Composable
internal fun BrowserHeaderBar(
    currentDisplayUrl: String,
    isEditingUrl: Boolean,
    editedUrlText: String,
    isLoading: Boolean,
    showMenu: Boolean,
    showFindInPage: Boolean,
    findQuery: String,
    findActiveMatch: Int = 0,
    findTotalMatches: Int = 0,
    clipboardPasteUrl: String?,
    adBlockEnabled: Boolean,
    dnsBlocksAds: Boolean,
    hasSiteBarColor: Boolean,
    isLightSiteBar: Boolean,
    barBg: Color,
    barPrimaryContentColor: Color,
    barSecondaryContentColor: Color,
    barAccentColor: Color,
    barBorder: Color,
    addressFocusRequester: FocusRequester,
    onShowProtectionDialog: () -> Unit,
    onEditedUrlChange: (String) -> Unit,
    onStartEditingUrl: () -> Unit,
    onClearEditingUrl: () -> Unit,
    onSubmitAddress: (String) -> Unit,
    onReloadOrStop: () -> Unit,
    onMenuExpandedChange: (Boolean) -> Unit,
    onSharePage: () -> Unit,
    onAddToBookmarks: () -> Unit,
    onAddToSpeedDial: () -> Unit,
    onOpenFindInPage: () -> Unit,
    onToggleZoomBar: () -> Unit,
    onSaveOffline: () -> Unit,
    onCopyLink: () -> Unit,
    onPasteAndGo: (String) -> Unit,
    onInsertClipPaste: (String) -> Unit,
    onFindQueryChange: (String) -> Unit,
    onFindNext: (Boolean) -> Unit,
    onCloseFind: () -> Unit,
    modifier: Modifier = Modifier,
    isDesktopMode: Boolean = false,
    onToggleDesktopMode: (() -> Unit)? = null,
    onStartElementZapper: (() -> Unit)? = null,
    onOpenPageMedia: (() -> Unit)? = null,
    outerPillBg: Color = Color.Transparent,
    floatingOverWeb: Boolean = false,
    loadingProgressProvider: () -> Float = { 0f },
    chromeMorphProgress: Float = 1f,
    isIncognito: Boolean = LocalAppTheme.current.isIncognito
) {
    val appTheme = LocalAppTheme.current
    val effectiveIsIncognito = isIncognito || appTheme.isIncognito
    val isFloating = appTheme.usesFloatingAddressBar
    val isPill = appTheme.usesPillAddressBar
    val isNarrow = appTheme.usesNarrowBars
    val morph = chromeMorphProgress.coerceIn(0f, 1f)
    val settledCornerRadius = if (isPill) (if (isNarrow) 20.dp else 25.dp) else 0.dp
    val barCornerRadius = lerpDp(25.dp, settledCornerRadius, morph)
    val barShape = RoundedCornerShape(barCornerRadius)
    val settledHeight = if (isNarrow) 40.dp else 50.dp
    val barHeight = lerpDp(50.dp, settledHeight, morph)
    val barHorizontalPadding = lerpDp(14.dp, if (isPill) 16.dp else 0.dp, morph)
    val barTopPadding = lerpDp(12.dp, if (isPill) (if (isNarrow) 3.dp else 4.dp) else 0.dp, morph)
    val barBottomPadding = lerpDp(0.dp, if (isPill) (if (isNarrow) 2.dp else 4.dp) else 0.dp, morph)
    val targetSurfaceColor = when {
        floatingOverWeb -> barBg.copy(alpha = if (appTheme.allowTransparency) 0.94f else 1f)
        isPill && appTheme.allowTransparency -> barBg.copy(alpha = 0.90f)
        else -> barBg
    }
    val morphedSurfaceColor = if (morph >= 0.999f) {
        targetSurfaceColor
    } else {
        lerpColor(appTheme.searchBarBg, targetSurfaceColor, morph)
    }
    val morphedBorder = when {
        isPill -> {
            val settledBorderColor = if (appTheme.allowTransparency) {
                barBorder.copy(alpha = if (hasSiteBarColor) 0.55f else 0.80f)
            } else {
                barBorder
            }
            val startBorderColor = if (appTheme.allowTransparency) {
                appTheme.searchBarBorder.copy(alpha = 0.55f)
            } else {
                appTheme.searchBarBorder
            }
            BorderStroke(
                width = lerpDp(0.5.dp, appTheme.cardBorderWidthDp, morph),
                color = if (morph >= 0.999f) settledBorderColor else lerpColor(startBorderColor, settledBorderColor, morph)
            )
        }
        morph < 0.999f -> BorderStroke(
            width = 0.5.dp,
            color = appTheme.searchBarBorder.copy(alpha = 0.55f * (1f - morph))
        )
        else -> null
    }
    val floatingTonalElevation = if (isPill && !hasSiteBarColor && !appTheme.isAmoled && appTheme.allowTransparency) 2.dp * morph else 0.dp
    val floatingShadowElevation = if (floatingOverWeb) 6.dp else if (isPill) appTheme.floatingBarShadowElevation * morph else 0.dp
    val innerContentAlpha = if (morph >= 0.999f) 1f else (0.35f + morph * 0.65f).coerceIn(0f, 1f)
    val useGradientAddressBar = !hasSiteBarColor && appTheme.hasExplicitUiGradient
    val gradientBarBrush = if (useGradientAddressBar) appTheme.uiGradientBarBrush else null
    val frostedBarBrush = if (useGradientAddressBar) appTheme.uiGradientFrostedBarBrush(enabled = appTheme.allowBlur, alphaFactor = 0.50f) else null
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                when {
                    isPill && !floatingOverWeb && !appTheme.allowBlur && gradientBarBrush != null -> Modifier.background(gradientBarBrush)
                    isPill && !floatingOverWeb && !appTheme.allowBlur -> Modifier.background(outerPillBg)
                    else -> Modifier
                }
            )
    ) {
        if (isPill && !floatingOverWeb && appTheme.allowBlur && !isFloating) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clipToBounds()
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .browsonBackdropBlur(enabled = true, radius = 14.dp)
                        .then(
                            if (frostedBarBrush != null) {
                                Modifier.background(frostedBarBrush)
                            } else {
                                Modifier.background(outerPillBg.frostedSurface(enabled = true, alphaFactor = 0.50f))
                            }
                        )
                )
            }
        }
        if (isFloating && !floatingOverWeb && morph > 0.01f && (appTheme.allowTransparency || appTheme.allowBlur)) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clipToBounds()
                    .graphicsLayer { alpha = morph }
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .browsonBackdropBlur(enabled = appTheme.allowBlur, radius = 12.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    outerPillBg.copy(alpha = if (appTheme.allowBlur) 0.55f else 0.90f),
                                    outerPillBg.copy(alpha = if (appTheme.allowBlur) 0.35f else 0.55f),
                                    outerPillBg.copy(alpha = if (appTheme.allowBlur) 0.12f else 0.20f)
                                )
                            )
                        )
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = barHorizontalPadding,
                    end = barHorizontalPadding,
                    top = barTopPadding,
                    bottom = barBottomPadding
                )
        ) {
            val useDockedBlur = !isPill && !floatingOverWeb && appTheme.allowBlur
            val useSurfaceGradient = gradientBarBrush != null && !useDockedBlur
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(barHeight)
                    .testTag("classic_top_address_bar"),
                shape = barShape,
                color = if (useDockedBlur || useSurfaceGradient) Color.Transparent else morphedSurfaceColor,
                border = morphedBorder,
                tonalElevation = floatingTonalElevation,
                shadowElevation = floatingShadowElevation
            ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (useSurfaceGradient) {
                            Modifier.background(
                                brush = appTheme.uiGradientFrostedBarBrush(
                                    enabled = appTheme.allowTransparency && (floatingOverWeb || isPill),
                                    alphaFactor = if (floatingOverWeb) 0.94f else 0.90f
                                ) ?: gradientBarBrush,
                                shape = barShape
                            )
                        } else {
                            Modifier
                        }
                    )
            ) {
            if (useDockedBlur) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(barShape)
                        .browsonBackdropBlur(enabled = true, radius = 14.dp)
                        .then(
                            if (frostedBarBrush != null) {
                                Modifier.background(frostedBarBrush)
                            } else {
                                Modifier.background(morphedSurfaceColor.frostedSurface(enabled = true, alphaFactor = 0.50f))
                            }
                        )
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = innerContentAlpha }
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (effectiveIsIncognito) {
                    Icon(
                        imageVector = Icons.Filled.VisibilityOff,
                        contentDescription = stringResource(R.string.incognito_tab_desc),
                        tint = if (hasSiteBarColor) barPrimaryContentColor else appTheme.primary,
                        modifier = Modifier
                            .padding(start = 2.dp, end = 6.dp)
                            .size(18.dp)
                            .testTag("browser_header_incognito_icon")
                    )
                }

                val isHttps = currentDisplayUrl.startsWith("https://", ignoreCase = true)
                val isPlainHttp = currentDisplayUrl.startsWith("http://", ignoreCase = true)
                val isFallbackHttp = isPlainHttp && SystemWebViewEngine.isHttpFallbackHost(currentDisplayUrl)
                val shieldDescription = when {
                    isFallbackHttp -> "Switched to HTTP — site does not support HTTPS"
                    isPlainHttp -> "Unencrypted HTTP connection"
                    else -> "Site Security, AdBlocker & DNS"
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                hasSiteBarColor -> barPrimaryContentColor.copy(alpha = if (isLightSiteBar) 0.10f else 0.20f)
                                isHttps && (adBlockEnabled || dnsBlocksAds) -> Color(0xFF10B981).copy(alpha = 0.14f)
                                isHttps -> appTheme.primary.copy(alpha = 0.12f)
                                else -> Color(0xFFF59E0B).copy(alpha = 0.16f)
                            }
                        )
                        .clickable { onShowProtectionDialog() }
                        .semantics { contentDescription = shieldDescription }
                        .testTag("webview_protection_shield")
                ) {
                    Icon(
                        imageVector = if (isHttps) Icons.Filled.Lock else Icons.Filled.LockOpen,
                        contentDescription = null,
                        tint = when {
                            hasSiteBarColor && isHttps -> barPrimaryContentColor
                            hasSiteBarColor -> if (isLightSiteBar) Color(0xFFB45309) else Color(0xFFFDE68A)
                            isHttps -> Color(0xFF10B981)
                            else -> Color(0xFFD97706)
                        },
                        modifier = Modifier.size(16.dp)
                    )
                }

                if (isPlainHttp && !isEditingUrl) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (appTheme.isDark) Color(0xFF78350F).copy(alpha = 0.85f) else Color(0xFFFEF3C7),
                        border = BorderStroke(
                            0.5.dp,
                            if (appTheme.isDark) Color(0xFFF59E0B).copy(alpha = 0.6f) else Color(0xFFD97706).copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .clickable { onShowProtectionDialog() }
                            .semantics {
                                contentDescription = if (isFallbackHttp) {
                                    "Switched to HTTP fallback"
                                } else {
                                    "Not secure HTTP connection"
                                }
                            }
                            .testTag("address_bar_http_warning_badge")
                    ) {
                        Text(
                            text = if (isFallbackHttp) "HTTP*" else "HTTP",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (appTheme.isDark) Color(0xFFFDE68A) else Color(0xFF92400E),
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                if (isEditingUrl) {
                    BasicTextField(
                        value = editedUrlText,
                        onValueChange = onEditedUrlChange,
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(addressFocusRequester)
                            .testTag("browser_address_input"),
                        singleLine = true,
                        textStyle = TextStyle(color = barPrimaryContentColor, fontSize = 14.sp),
                        cursorBrush = SolidColor(barAccentColor),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Go
                        ),
                        keyboardActions = KeyboardActions(
                            onGo = { onSubmitAddress(editedUrlText) },
                            onSearch = { onSubmitAddress(editedUrlText) },
                            onDone = { onSubmitAddress(editedUrlText) }
                        ),
                        decorationBox = { innerTextField ->
                            if (editedUrlText.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.search_hint),
                                    color = barSecondaryContentColor,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            innerTextField()
                        }
                    )
                    if (editedUrlText.isNotEmpty()) {
                        BouncyIconButton(
                            onClick = onClearEditingUrl,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("browser_address_clear_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Clear URL",
                                tint = barSecondaryContentColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        BouncyIconButton(
                            onClick = { onSubmitAddress(editedUrlText) },
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("browser_address_go_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Go to URL",
                                tint = barAccentColor,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onStartEditingUrl() }
                            .testTag("browser_address_display"),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = currentDisplayUrl,
                            fontSize = 14.sp,
                            color = barPrimaryContentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!isEditingUrl) {
                    BouncyIconButton(
                        onClick = onReloadOrStop,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            painter = painterResource(
                                if (isLoading) R.drawable.ic_close_bold else R.drawable.ic_refresh_bold
                            ),
                            contentDescription = if (isLoading) "Stop Loading" else "Reload Page",
                            tint = barPrimaryContentColor,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }

                Box {
                    BouncyIconButton(
                        onClick = { onMenuExpandedChange(true) },
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("browser_more_options_button")
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_more_vert_bold),
                            contentDescription = "More Options",
                            tint = barPrimaryContentColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    BrowsonDropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { onMenuExpandedChange(false) },
                        modifier = Modifier.testTag("browser_options_dropdown")
                    ) {
                        BouncyDropdownMenuItem(
                            text = { Text("Share", fontSize = 14.sp) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Share,
                                    contentDescription = "Share",
                                    tint = appTheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                onMenuExpandedChange(false)
                                onSharePage()
                            },
                            modifier = Modifier.testTag("menu_option_share")
                        )
                        BouncyDropdownMenuItem(
                            text = { Text("Add to Bookmark", fontSize = 14.sp) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Bookmark,
                                    contentDescription = "Bookmark",
                                    tint = Color(0xFF16A34A),
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                onMenuExpandedChange(false)
                                onAddToBookmarks()
                            },
                            modifier = Modifier.testTag("menu_option_add_bookmark")
                        )
                        BouncyDropdownMenuItem(
                            text = { Text("Add to Speed Dial", fontSize = 14.sp) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Speed,
                                    contentDescription = "Speed Dial",
                                    tint = Color(0xFFDC2626),
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                onMenuExpandedChange(false)
                                onAddToSpeedDial()
                            },
                            modifier = Modifier.testTag("menu_option_add_speed_dial")
                        )
                        BouncyDropdownMenuItem(
                            text = { Text("Find in Page", fontSize = 14.sp) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.FindInPage,
                                    contentDescription = "Find",
                                    tint = Color(0xFF2563EB),
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                onMenuExpandedChange(false)
                                onOpenFindInPage()
                            },
                            modifier = Modifier.testTag("menu_option_find_in_page")
                        )
                        BouncyDropdownMenuItem(
                            text = { Text("Page Zoom", fontSize = 14.sp) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.ZoomIn,
                                    contentDescription = "Webpage Zoom",
                                    tint = appTheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                onMenuExpandedChange(false)
                                onToggleZoomBar()
                            },
                            modifier = Modifier.testTag("menu_option_zoom")
                        )
                        if (onToggleDesktopMode != null) {
                            BouncyDropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (isDesktopMode) "Mobile Mode" else "PC Mode",
                                        fontSize = 14.sp
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isDesktopMode) Icons.Filled.PhoneAndroid else Icons.Filled.DesktopWindows,
                                        contentDescription = if (isDesktopMode) "Switch to Mobile Mode" else "Switch to PC Mode",
                                        tint = if (isDesktopMode) appTheme.primary else Color(0xFF6366F1),
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    onMenuExpandedChange(false)
                                    onToggleDesktopMode()
                                },
                                modifier = Modifier.testTag("menu_option_pc_mode")
                            )
                        }
                        BouncyDropdownMenuItem(
                            text = { Text("Save Page Offline", fontSize = 14.sp) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Download,
                                    contentDescription = "Save Page Offline",
                                    tint = Color(0xFF0D9488),
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                onMenuExpandedChange(false)
                                onSaveOffline()
                            },
                            modifier = Modifier.testTag("menu_option_save_offline")
                        )
                        if (onStartElementZapper != null) {
                            BouncyDropdownMenuItem(
                                text = { Text("Hide Page Element", fontSize = 14.sp) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.TouchApp,
                                        contentDescription = "Hide Page Element",
                                        tint = Color(0xFFEF4444),
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    onMenuExpandedChange(false)
                                    onStartElementZapper()
                                },
                                modifier = Modifier.testTag("menu_option_element_zapper")
                            )
                        }
                        if (onOpenPageMedia != null) {
                            BouncyDropdownMenuItem(
                                text = { Text("Media Grabber", fontSize = 14.sp) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.VideoLibrary,
                                        contentDescription = "Media Grabber",
                                        tint = Color(0xFF7C3AED),
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    onMenuExpandedChange(false)
                                    onOpenPageMedia()
                                },
                                modifier = Modifier.testTag("menu_option_page_media")
                            )
                        }
                        BouncyDropdownMenuItem(
                            text = { Text("Copy Link", fontSize = 14.sp) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.ContentCopy,
                                    contentDescription = "Copy",
                                    tint = appTheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                onMenuExpandedChange(false)
                                onCopyLink()
                            },
                            modifier = Modifier.testTag("menu_option_copy_link")
                        )
                    }
                }
            }
            if (isLoading) {
                BrowserLoadingProgressBar(
                    progressProvider = loadingProgressProvider,
                    topOffsetPxProvider = { 0 },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = lerpDp(14.dp, if (isFloating) 14.dp else 0.dp, morph))
                        .height(3.dp)
                        .align(Alignment.BottomCenter)
                        .clip(barShape)
                )
            }
            }
        }

        val clipPasteTarget = clipboardPasteUrl
        if (isEditingUrl && !clipPasteTarget.isNullOrBlank()) {
            if (isFloating) Spacer(modifier = Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isFloating) {
                            Modifier
                        } else {
                            Modifier.background(barBg).padding(horizontal = 10.dp, vertical = 6.dp)
                        }
                    )
                    .testTag("browser_paste_and_go_bar")
            ) {
                val pasteShape = RoundedCornerShape(if (isFloating) 999.dp else 14.dp)
                Surface(
                    shape = pasteShape,
                    color = appTheme.searchBarBg,
                    border = BorderStroke(1.dp, appTheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(pasteShape)
                        .bouncyClickable(pressedScale = 0.96f) { onPasteAndGo(clipPasteTarget) }
                        .testTag("browser_paste_and_go_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentPaste,
                            contentDescription = "Copied link",
                            tint = barAccentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = clipPasteTarget,
                            fontSize = 12.sp,
                            color = barPrimaryContentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        BouncyIconButton(
                            onClick = { onPasteAndGo(clipPasteTarget) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("browser_paste_insert_btn")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(barAccentColor.copy(alpha = 0.14f))
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "Go to copied link",
                                    tint = barAccentColor,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showFindInPage,
            enter = appTheme.panelEnterTransition(160),
            exit = appTheme.panelExitTransition(120)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isFloating) Modifier.padding(top = 6.dp) else Modifier)
            ) {
                Surface(
                    shape = RoundedCornerShape(if (isFloating) 999.dp else 0.dp),
                    color = barBg,
                    border = if (isFloating) BorderStroke(appTheme.cardBorderWidthDp, barBorder.copy(alpha = 0.85f)) else null,
                    tonalElevation = floatingTonalElevation,
                    shadowElevation = floatingShadowElevation,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                    Icon(
                        Icons.Filled.FindInPage,
                        contentDescription = null,
                        tint = barAccentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    BasicTextField(
                        value = findQuery,
                        onValueChange = onFindQueryChange,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("find_query_input"),
                        singleLine = true,
                        textStyle = TextStyle(color = barPrimaryContentColor, fontSize = 13.sp),
                        cursorBrush = SolidColor(barAccentColor),
                        decorationBox = { innerTextField ->
                            if (findQuery.isEmpty()) {
                                Text("Find in page...", fontSize = 13.sp, color = barSecondaryContentColor)
                            }
                            innerTextField()
                        }
                    )
                    if (findQuery.isNotEmpty()) {
                        val activeOrdinalDisplay = if (findTotalMatches > 0) {
                            (findActiveMatch + 1).coerceIn(1, findTotalMatches)
                        } else {
                            0
                        }
                        Text(
                            text = "$activeOrdinalDisplay/$findTotalMatches",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = barSecondaryContentColor,
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .testTag("find_match_counter")
                        )
                    }
                    BouncyIconButton(
                        onClick = { onFindNext(false) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("find_prev_btn")
                    ) {
                        Text("▲", fontSize = 12.sp, color = barPrimaryContentColor)
                    }
                    BouncyIconButton(
                        onClick = { onFindNext(true) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("find_next_btn")
                    ) {
                        Text("▼", fontSize = 12.sp, color = barPrimaryContentColor)
                    }
                    BouncyIconButton(
                        onClick = onCloseFind,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("find_close_btn")
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Close Find",
                            tint = barSecondaryContentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    }
                }
                if (!isFloating) {
                    HorizontalDivider(thickness = 1.dp, color = barBorder)
                }
            }
        }
    }
    }
}
