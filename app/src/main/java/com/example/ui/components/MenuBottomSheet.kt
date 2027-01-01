package com.example.ui.components

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import com.example.ui.theme.browsonBackdropBlur
import com.example.ui.theme.frostedSurface
import com.example.ui.theme.rememberThemeAwareColor
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WebAssetOff
import androidx.compose.material.icons.filled.WebAssetOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.graphics.ColorUtils
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BrowserToolCatalog
import com.example.ui.ThemeMode
import com.example.ui.theme.BookmarkAddBgAmoled
import com.example.ui.theme.BookmarkAddBgDark
import com.example.ui.theme.BookmarkAddBgLight
import com.example.ui.theme.BookmarkAddIconDark
import com.example.ui.theme.BrowsonBlue
import com.example.ui.theme.BrowsonGreen
import com.example.ui.theme.ClearDataBgAmoled
import com.example.ui.theme.ClearDataBgDark
import com.example.ui.theme.ClearDataBgLight
import com.example.ui.theme.ClearDataRedDark
import com.example.ui.theme.ClearDataRedLight
import com.example.ui.theme.LocalAppTheme
import com.example.ui.theme.SettingsIconBgAmoled
import com.example.ui.theme.SettingsIconBgDark
import com.example.ui.theme.SettingsIconBgLight
import com.example.ui.theme.SettingsIconDark
import com.example.ui.theme.SettingsIconLight
import com.example.ui.theme.SpeedDialAddBgAmoled
import com.example.ui.theme.SpeedDialAddBgDark
import com.example.ui.theme.SpeedDialAddBgLight
import com.example.ui.theme.SpeedDialAddIconDark
import com.example.ui.theme.ThemeMoonBgAmoled
import com.example.ui.theme.ThemeMoonBgDark
import com.example.ui.theme.ThemeMoonIconDark
import com.example.ui.theme.ThemeSunBgLight
import com.example.ui.theme.ThemeSunIconLight
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MenuBottomSheet(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAddSpeedDial: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenBookmarks: () -> Unit = {},
    onAddBookmark: () -> Unit = {},
    onOpenClearData: () -> Unit = {},
    onToolSelected: (String) -> Unit,
    onToolLongPress: (String) -> Unit = {},
    activeToolIds: List<String> = BrowserToolCatalog.DEFAULT_ACTIVE_IDS,
    activeBottomToolIds: List<String> = BrowserToolCatalog.DEFAULT_BOTTOM_TOOL_MENU_IDS,
    desktopMode: Boolean = false,
    isIncognito: Boolean = false,
    adBlockEnabled: Boolean = true,
    popupBlockEnabled: Boolean = true,
    trackerBlockEnabled: Boolean = true,
    adultBlockEnabled: Boolean = true,
    dataSavingEnabled: Boolean = false,
    dnsEnabled: Boolean = true,
    proxyEnabled: Boolean = false,
    httpsOnlyEnabled: Boolean = false,
    backgroundMediaPlaybackEnabled: Boolean = true,
    pillUiEnabled: Boolean = false,
    amoledModeEnabled: Boolean = false,
    colorTopbarEnabled: Boolean = true,
    isFullscreen: Boolean = false,
    blockThirdPartyCookies: Boolean = false,
    forceDarkWeb: Boolean = false,
    isViewingWeb: Boolean = false,
    webpageIsDark: Boolean = false,
    isForceWebThemeActive: Boolean = forceDarkWeb,
    blockedAdsCount: Int = 0,
    blockedTrackersCount: Int = 0,
    blockedPopupsCount: Int = 0,
    blockedPrivacyCount: Int = 0,
    onOpenPrivacyDashboard: () -> Unit = {},
    onCloseApp: () -> Unit = {},
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 64.dp.toPx() }
    val dismissVelocityPx = with(density) { 550.dp.toPx() }
    val quickFlickMinDragPx = with(density) { 18.dp.toPx() }
    val contentScrollState = rememberScrollState()
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    val animatedOffsetY by animateFloatAsState(
        targetValue = dragOffsetY,
        animationSpec = appTheme.motionSpec(
            baseMs = 180,
            dampingRatio = Spring.DampingRatioNoBouncy,
            baseStiffness = Spring.StiffnessMedium
        ),
        label = "menu_sheet_drag_offset"
    )
    val effectiveOffsetY = (if (isDragging) dragOffsetY else animatedOffsetY).coerceAtLeast(0f)
    val dismissProgress = (effectiveOffsetY / (dismissThresholdPx * 3f)).coerceIn(0f, 1f)

    val sheetNestedScrollConnection = remember(
        contentScrollState,
        dismissThresholdPx,
        dismissVelocityPx,
        quickFlickMinDragPx
    ) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val dy = available.y
                if (dy < 0f && dragOffsetY > 0f) {
                    val consumedY = dy.coerceAtLeast(-dragOffsetY)
                    dragOffsetY = (dragOffsetY + consumedY).coerceAtLeast(0f)
                    isDragging = dragOffsetY > 0f
                    return Offset(0f, consumedY)
                }
                if (dy > 0f && contentScrollState.value == 0) {
                    isDragging = true
                    dragOffsetY = (dragOffsetY + dy).coerceAtLeast(0f)
                    return Offset(0f, dy)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val dy = available.y
                if (dy > 0f && contentScrollState.value == 0) {
                    isDragging = true
                    dragOffsetY = (dragOffsetY + dy).coerceAtLeast(0f)
                    return Offset(0f, dy)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dragOffsetY <= 0f) return Velocity.Zero
                val shouldDismiss = dragOffsetY >= dismissThresholdPx ||
                    (dragOffsetY >= quickFlickMinDragPx && available.y >= dismissVelocityPx)
                isDragging = false
                if (shouldDismiss) {
                    onDismiss()
                } else {
                    dragOffsetY = 0f
                }
                return available
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (isDragging || dragOffsetY > 0f) {
                    val shouldDismiss = dragOffsetY >= dismissThresholdPx ||
                        (dragOffsetY >= quickFlickMinDragPx && available.y >= dismissVelocityPx)
                    isDragging = false
                    if (shouldDismiss) {
                        onDismiss()
                    } else {
                        dragOffsetY = 0f
                    }
                }
                return Velocity.Zero
            }
        }
    }

    BackHandler { onDismiss() }

    val containerColor = appTheme.surface
    val tileBorder = appTheme.cardBorder
    val statPillAlpha = MENU_STAT_PILL_ALPHA
    val statBackgrounds = remember(appTheme.isDark) {
        resolveMenuStatPillBackgrounds(isDark = appTheme.isDark)
    }
    val adStatColors = remember(statBackgrounds.adBlocker, containerColor, statPillAlpha) {
        resolveMenuStatPillColors(statBackgrounds.adBlocker, containerColor, statPillAlpha)
    }
    val trackerStatColors = remember(statBackgrounds.trackerBlocker, containerColor, statPillAlpha) {
        resolveMenuStatPillColors(statBackgrounds.trackerBlocker, containerColor, statPillAlpha)
    }
    val popupStatColors = remember(statBackgrounds.popupBlocker, containerColor, statPillAlpha) {
        resolveMenuStatPillColors(statBackgrounds.popupBlocker, containerColor, statPillAlpha)
    }
    val privacyStatColors = remember(statBackgrounds.security, containerColor, statPillAlpha) {
        resolveMenuStatPillColors(statBackgrounds.security, containerColor, statPillAlpha)
    }
    val statIconColors = remember(appTheme.isDark) {
        resolveMenuStatIconColors(isDark = appTheme.isDark)
    }
    val closeAppColor = if (appTheme.isDark) ClearDataRedDark else ClearDataRedLight
    val closeAppBg = when {
        appTheme.isAmoled -> ClearDataBgAmoled
        appTheme.isDark -> ClearDataBgDark
        else -> ClearDataBgLight
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f * (1f - dismissProgress * 0.7f)))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )
        val sheetShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        val gradientMenuBrush = appTheme.uiGradientMenuBrush
        val useTransparentSurface = appTheme.allowBlur || gradientMenuBrush != null
        Surface(
            shape = sheetShape,
            color = if (useTransparentSurface) Color.Transparent else containerColor,
            tonalElevation = 0.dp,
            shadowElevation = if (useTransparentSurface) 0.dp else 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 390.dp)
                .offset { IntOffset(0, effectiveOffsetY.roundToInt()) }
                .nestedScroll(sheetNestedScrollConnection)
                .pointerInput(Unit) { detectTapGestures { } }
                .testTag("tool_menu_bottom_sheet")
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                if (appTheme.allowBlur) {
                    val frostedMenuBrush = appTheme.uiGradientFrostedMenuBrush(enabled = true, alphaFactor = 0.55f)
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clip(sheetShape)
                            .browsonBackdropBlur(enabled = true, radius = 18.dp)
                            .then(
                                if (frostedMenuBrush != null) {
                                    Modifier.background(frostedMenuBrush)
                                } else {
                                    Modifier.background(containerColor.frostedSurface(enabled = true, alphaFactor = 0.55f))
                                }
                            )
                    )
                } else if (gradientMenuBrush != null) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clip(sheetShape)
                            .background(gradientMenuBrush)
                    )
                }
                if (isIncognito || appTheme.isIncognito) {
                    IncognitoLogoWatermark(
                        color = incognitoSheetWatermarkColor(isDark = appTheme.isDark),
                        modifier = Modifier
                            .matchParentSize()
                            .padding(vertical = 16.dp, horizontal = 24.dp)
                            .testTag("tool_menu_incognito_watermark")
                    )
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(dismissThresholdPx) {
                            detectVerticalDragGestures(
                                onDragStart = { isDragging = true },
                                onDragCancel = {
                                    isDragging = false
                                    dragOffsetY = 0f
                                },
                                onDragEnd = {
                                    isDragging = false
                                    if (dragOffsetY >= dismissThresholdPx) {
                                        onDismiss()
                                    } else {
                                        dragOffsetY = 0f
                                    }
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffsetY = (dragOffsetY + dragAmount).coerceAtLeast(0f)
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 10.dp, bottom = 6.dp)
                            .width(36.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(appTheme.onSurfaceVariant.copy(alpha = 0.3f))
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .navigationBarsPadding()
                        .verticalScroll(contentScrollState)
                ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("menu_blocker_stats_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HeaderBlockerStatChip(
                        icon = Icons.Filled.Block,
                        label = "Ads",
                        count = blockedAdsCount,
                        accentColor = statIconColors.adBlocker,
                        backgroundColor = adStatColors.background,
                        textColor = adStatColors.foreground,
                        testTag = "menu_stat_ad_blocker",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onDismiss()
                            onOpenPrivacyDashboard()
                        }
                    )
                    HeaderBlockerStatChip(
                        icon = Icons.Filled.VisibilityOff,
                        label = "Tracker",
                        count = blockedTrackersCount,
                        accentColor = statIconColors.trackerBlocker,
                        backgroundColor = trackerStatColors.background,
                        textColor = trackerStatColors.foreground,
                        testTag = "menu_stat_tracker_blocker",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onDismiss()
                            onOpenPrivacyDashboard()
                        }
                    )
                    HeaderBlockerStatChip(
                        icon = Icons.Filled.WebAssetOff,
                        label = "Popups",
                        count = blockedPopupsCount,
                        accentColor = statIconColors.popupBlocker,
                        backgroundColor = popupStatColors.background,
                        textColor = popupStatColors.foreground,
                        testTag = "menu_stat_popup_blocker",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onDismiss()
                            onOpenPrivacyDashboard()
                        }
                    )
                    HeaderBlockerStatChip(
                        icon = Icons.Filled.Security,
                        label = "Privacy",
                        count = blockedPrivacyCount,
                        accentColor = statIconColors.security,
                        backgroundColor = privacyStatColors.background,
                        textColor = privacyStatColors.foreground,
                        testTag = "menu_stat_privacy_blocker",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onDismiss()
                            onOpenPrivacyDashboard()
                        }
                    )
                }
            }
            val chunkedToolRows = remember(activeToolIds) {
                activeToolIds
                    .filter { it in BrowserToolCatalog.ALLOWED_TOOL_MENU_IDS }
                    .chunked(3)
            }
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                chunkedToolRows.forEach { rowTools ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        rowTools.forEach { id ->
                            val tool = BrowserToolCatalog.getTool(id)
                            val isToggleFeature = id in TOGGLEABLE_TOOL_MENU_IDS
                            val isActive = when (id) {
                                "desktop" -> desktopMode
                                "incognito" -> isIncognito
                                "ad_block" -> adBlockEnabled
                                "popup_block" -> popupBlockEnabled
                                "tracker_block" -> trackerBlockEnabled
                                "adult_block" -> adultBlockEnabled
                                "data_saving" -> dataSavingEnabled
                                "dns" -> dnsEnabled
                                "proxy" -> proxyEnabled
                                "https_only" -> httpsOnlyEnabled
                                "media_play" -> backgroundMediaPlaybackEnabled
                                "pill_ui" -> pillUiEnabled
                                "amoled_mode" -> amoledModeEnabled
                                "color_topbar" -> colorTopbarEnabled
                                "full_screen" -> isFullscreen
                                "cookie" -> blockThirdPartyCookies
                                "night_light" -> if (isViewingWeb) isForceWebThemeActive else forceDarkWeb
                                "dark_mode" -> appTheme.isDark
                                else -> false
                            }
                            val hasRelatedSettings = BrowserToolCatalog.settingsPageForTool(id) != null
                            val resolvedIcon = when (id) {
                                "desktop" -> if (desktopMode) Icons.Filled.PhoneAndroid else tool.icon
                                "night_light" -> when {
                                    isViewingWeb && webpageIsDark -> Icons.Filled.LightMode
                                    !isViewingWeb && forceDarkWeb -> Icons.Filled.LightMode
                                    else -> Icons.Filled.Bedtime
                                }
                                else -> tool.icon
                            }
                            val resolvedLabel = when (id) {
                                "desktop" -> if (desktopMode) "Mobile Mode" else "PC Mode"
                                "night_light" -> when {
                                    isViewingWeb -> if (webpageIsDark) "Force light" else "Force dark"
                                    else -> tool.label
                                }
                                else -> tool.label
                            }
                            ToolMenuPill(
                                icon = resolvedIcon,
                                label = resolvedLabel,
                                testTag = "tool_${tool.id}",
                                isToggleFeature = isToggleFeature,
                                isActive = isActive,
                                activeAccentColor = appTheme.primary,
                                sheetSurfaceColor = containerColor,
                                onSurfaceColor = appTheme.onSurface,
                                modifier = Modifier.weight(1f),
                                onClick = { onToolSelected(id) },
                                onLongClick = if (hasRelatedSettings) {
                                    {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onToolLongPress(id)
                                    }
                                } else null
                            )
                        }
                        repeat((3 - rowTools.size).coerceAtLeast(0)) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                }
            }

            if (isViewingWeb) {
                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = tileBorder)
                Spacer(modifier = Modifier.height(12.dp))
            } else {
                Spacer(modifier = Modifier.height(14.dp))
            }

            val themeIcon = when (themeMode) {
                ThemeMode.SYSTEM -> Icons.Filled.BrightnessAuto
                ThemeMode.LIGHT -> Icons.Filled.LightMode
                ThemeMode.DARK -> Icons.Filled.DarkMode
            }
            val themeContentDesc = when (themeMode) {
                ThemeMode.SYSTEM -> "${stringResource(R.string.theme_switch_auto_light_dark)}: ${stringResource(R.string.theme_mode_auto)}"
                ThemeMode.LIGHT -> "${stringResource(R.string.theme_switch_auto_light_dark)}: ${stringResource(R.string.theme_mode_light)}"
                ThemeMode.DARK -> "${stringResource(R.string.theme_switch_auto_light_dark)}: ${stringResource(R.string.theme_mode_dark)}"
            }

            val bookmarkIconTint = if (appTheme.isDark) BookmarkAddIconDark else BrowsonGreen
            val bookmarkBg = when {
                appTheme.isAmoled -> BookmarkAddBgAmoled
                appTheme.isDark -> BookmarkAddBgDark
                else -> BookmarkAddBgLight
            }
            val bookmarkBorder = bookmarkIconTint.copy(alpha = if (appTheme.isAmoled) 0.30f else 0.28f)

            val speedDialIconTint = if (appTheme.isDark) SpeedDialAddIconDark else BrowsonBlue
            val speedDialBg = when {
                appTheme.isAmoled -> SpeedDialAddBgAmoled
                appTheme.isDark -> SpeedDialAddBgDark
                else -> SpeedDialAddBgLight
            }
            val speedDialBorder = speedDialIconTint.copy(alpha = if (appTheme.isAmoled) 0.30f else 0.28f)

            val useDarkThemeStyle = themeMode == ThemeMode.DARK ||
                (themeMode == ThemeMode.SYSTEM && appTheme.isDark)
            val themeIconTint = if (useDarkThemeStyle) ThemeMoonIconDark else ThemeSunIconLight
            val themeBg = if (useDarkThemeStyle) {
                if (appTheme.isAmoled) ThemeMoonBgAmoled else ThemeMoonBgDark
            } else {
                ThemeSunBgLight
            }
            val themeBorder = themeIconTint.copy(
                alpha = if (useDarkThemeStyle) 0.28f else 0.32f
            )

            val closeAppBorder = closeAppColor.copy(alpha = 0.34f)

            val settingsIconTint = if (appTheme.isDark) SettingsIconDark else SettingsIconLight
            val settingsBg = when {
                appTheme.isAmoled -> SettingsIconBgAmoled
                appTheme.isDark -> SettingsIconBgDark
                else -> SettingsIconBgLight
            }
            val settingsBorder = settingsIconTint.copy(alpha = 0.24f)

            val resolvedBottomToolIds = remember(activeBottomToolIds) {
                activeBottomToolIds
                    .filter { it in BrowserToolCatalog.ALLOWED_BOTTOM_TOOL_MENU_ID_SET }
                    .distinct()
                    .take(3)
            }
            val neutralBottomBg = if (appTheme.isDark) {
                appTheme.onSurface.copy(alpha = 0.10f)
            } else {
                appTheme.onSurface.copy(alpha = 0.07f)
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                resolvedBottomToolIds.forEach { bottomId ->
                    when (bottomId) {
                        "theme_switch" -> BottomActionPill(
                            icon = themeIcon,
                            contentDescription = themeContentDesc,
                            backgroundColor = themeBg,
                            borderColor = Color.Transparent,
                            iconTint = themeIconTint,
                            highlightIconOnClick = false,
                            testTag = "tool_menu_bottom_theme_icon",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onThemeModeChange(
                                    when (themeMode) {
                                        ThemeMode.SYSTEM -> ThemeMode.LIGHT
                                        ThemeMode.LIGHT -> ThemeMode.DARK
                                        ThemeMode.DARK -> ThemeMode.SYSTEM
                                    }
                                )
                            }
                        )
                        "add_bookmark" -> BottomActionPill(
                            icon = Icons.Filled.BookmarkAdd,
                            contentDescription = stringResource(R.string.add_bookmark),
                            backgroundColor = bookmarkBg,
                            borderColor = Color.Transparent,
                            iconTint = bookmarkIconTint,
                            highlightIconOnClick = false,
                            testTag = "tool_menu_bottom_bookmark",
                            modifier = Modifier.weight(1f),
                            onClick = onAddBookmark
                        )
                        "add_speed_dial" -> BottomActionPill(
                            icon = Icons.Filled.AddCircleOutline,
                            contentDescription = stringResource(R.string.tool_add_speed_dial),
                            backgroundColor = speedDialBg,
                            borderColor = Color.Transparent,
                            iconTint = speedDialIconTint,
                            highlightIconOnClick = false,
                            testTag = "tool_menu_bottom_speed_dial",
                            modifier = Modifier.weight(1f),
                            onClick = onAddSpeedDial
                        )
                        else -> {
                            val tool = BrowserToolCatalog.getTool(bottomId)
                            val isActive = when (bottomId) {
                                "proxy" -> proxyEnabled
                                "dns" -> dnsEnabled
                                "data_saving" -> dataSavingEnabled
                                "full_screen" -> isFullscreen
                                else -> false
                            }
                            val pillBg = if (isActive) {
                                appTheme.primary.copy(alpha = TOOL_MENU_PILL_SELECTED_ALPHA)
                            } else {
                                neutralBottomBg
                            }
                            val pillTint = if (isActive) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                appTheme.onSurface
                            }
                            BottomActionPill(
                                icon = tool.icon,
                                contentDescription = tool.label,
                                backgroundColor = pillBg,
                                borderColor = Color.Transparent,
                                iconTint = pillTint,
                                highlightIconOnClick = false,
                                testTag = "tool_menu_bottom_$bottomId",
                                modifier = Modifier.weight(1f),
                                onClick = { onToolSelected(bottomId) }
                            )
                        }
                    }
                }
                BottomActionPill(
                    icon = Icons.Filled.Settings,
                    contentDescription = stringResource(R.string.tool_settings),
                    backgroundColor = settingsBg,
                    borderColor = Color.Transparent,
                    iconTint = settingsIconTint,
                    highlightIconOnClick = false,
                    testTag = "tool_menu_bottom_settings",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenSettings
                )
                BottomActionPill(
                    painter = painterResource(R.drawable.ic_power_bold),
                    contentDescription = stringResource(R.string.tool_close_app),
                    backgroundColor = closeAppBg,
                    borderColor = Color.Transparent,
                    iconTint = closeAppColor,
                    highlightIconOnClick = false,
                    testTag = "tool_menu_close_button",
                    modifier = Modifier.weight(1f),
                    onClick = onCloseApp
                )
            }
                }
            }
            }
        }
    }
}

private val TOGGLEABLE_TOOL_MENU_IDS: Set<String> = setOf(
    "incognito", "ad_block", "popup_block", "tracker_block", "adult_block", "data_saving", "dns", "proxy",
    "https_only", "media_play", "pill_ui", "amoled_mode", "color_topbar",
    "full_screen", "cookie", "night_light", "dark_mode"
)

@Composable
private fun HeaderBlockerStatChip(
    icon: ImageVector,
    label: String,
    count: Int,
    accentColor: Color,
    backgroundColor: Color,
    textColor: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val shape = RoundedCornerShape(10.dp)
    val animatedTint = rememberThemeAwareColor(
        targetValue = accentColor,
        animationSpec = appTheme.colorMotionSpec(140),
        label = "stat_chip_icon_tint"
    )
    Row(
        modifier = modifier
            .height(40.dp)
            .clip(shape)
            .background(backgroundColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = "$label: $count",
            tint = animatedTint,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = formatCompactStat(count),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = textColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

private fun formatCompactStat(count: Int): String {
    return when {
        count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000f).removeSuffix(".0")
        count >= 10_000 -> "${count / 1_000}K"
        count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000f).removeSuffix(".0")
        else -> count.toString()
    }
}

internal const val MENU_STAT_PILL_ALPHA = 1f
internal const val TOOL_MENU_PILL_UNSELECTED_ALPHA = 0.10f
internal const val TOOL_MENU_PILL_SELECTED_ALPHA = 0.80f

internal data class MenuStatPillColors(
    val background: Color,
    val border: Color,
    val foreground: Color
)

internal fun resolveMenuStatPillColors(
    baseColor: Color,
    sheetSurface: Color,
    alpha: Float = MENU_STAT_PILL_ALPHA
): MenuStatPillColors {
    val bg = baseColor.copy(alpha = alpha)
    val compositedBg = bg.compositeOver(sheetSurface)
    val whiteContrast = ColorUtils.calculateContrast(Color.White.toArgb(), compositedBg.toArgb())
    val blackContrast = ColorUtils.calculateContrast(Color.Black.toArgb(), compositedBg.toArgb())
    val fg = if (whiteContrast >= blackContrast) Color.White else Color.Black
    return MenuStatPillColors(
        background = bg,
        border = Color.Transparent,
        foreground = fg
    )
}

internal data class MenuStatPillBackgrounds(
    val adBlocker: Color,
    val trackerBlocker: Color,
    val popupBlocker: Color,
    val security: Color
)

internal fun resolveMenuStatPillBackgrounds(isDark: Boolean): MenuStatPillBackgrounds {
    return if (isDark) {
        MenuStatPillBackgrounds(
            adBlocker = Color(0xFF451A1E),
            trackerBlocker = Color(0xFF172B4D),
            popupBlocker = Color(0xFF3E3111),
            security = Color(0xFF143524)
        )
    } else {
        MenuStatPillBackgrounds(
            adBlocker = Color(0xFFFEE2E2),
            trackerBlocker = Color(0xFFDBEAFE),
            popupBlocker = Color(0xFFFEF9C3),
            security = Color(0xFFDCFCE7)
        )
    }
}

internal data class MenuStatIconColors(
    val adBlocker: Color,
    val trackerBlocker: Color,
    val popupBlocker: Color,
    val security: Color
)

internal fun resolveMenuStatIconColors(isDark: Boolean): MenuStatIconColors {
    return if (isDark) {
        MenuStatIconColors(
            adBlocker = Color(0xFFEF4444),
            trackerBlocker = Color(0xFF3B82F6),
            popupBlocker = Color(0xFFFACC15),
            security = Color(0xFF22C55E)
        )
    } else {
        MenuStatIconColors(
            adBlocker = Color(0xFFDC2626),
            trackerBlocker = Color(0xFF2563EB),
            popupBlocker = Color(0xFFEAB308),
            security = Color(0xFF16A34A)
        )
    }
}

internal data class ToolMenuPillColors(
    val background: Color,
    val border: Color,
    val iconTint: Color,
    val textColor: Color
)

internal fun resolveToolMenuPillColors(
    accentColor: Color,
    sheetSurface: Color,
    isSelected: Boolean,
    onSurface: Color,
    allowTransparency: Boolean = true
): ToolMenuPillColors {
    val bgAlpha = if (isSelected) TOOL_MENU_PILL_SELECTED_ALPHA else TOOL_MENU_PILL_UNSELECTED_ALPHA
    val rawBackground = accentColor.copy(alpha = bgAlpha)
    val compositedBg = rawBackground.compositeOver(sheetSurface)
    val resolvedBackground = if (allowTransparency) rawBackground else compositedBg
    val whiteContrast = ColorUtils.calculateContrast(Color.White.toArgb(), compositedBg.toArgb())
    val darkContrast = ColorUtils.calculateContrast(Color(0xFF0F172A).toArgb(), compositedBg.toArgb())
    val bestContrastColor = if (darkContrast >= whiteContrast) Color(0xFF0F172A) else Color.White
    val onSurfaceContrast = ColorUtils.calculateContrast(onSurface.toArgb(), compositedBg.toArgb())
    val resolvedTextColor = if (onSurfaceContrast >= 4.5) onSurface else bestContrastColor
    val resolvedIconTint = if (isSelected) {
        resolvedTextColor
    } else {
        val accentContrast = ColorUtils.calculateContrast(accentColor.toArgb(), compositedBg.toArgb())
        if (accentContrast >= 3.0) accentColor else resolvedTextColor
    }
    return ToolMenuPillColors(
        background = resolvedBackground,
        border = Color.Transparent,
        iconTint = resolvedIconTint,
        textColor = resolvedTextColor
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ToolMenuPill(
    icon: ImageVector,
    label: String,
    testTag: String,
    isToggleFeature: Boolean,
    isActive: Boolean,
    activeAccentColor: Color,
    sheetSurfaceColor: Color,
    onSurfaceColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val appTheme = LocalAppTheme.current
    val shape = RoundedCornerShape(12.dp)

    val isSelected = isToggleFeature && isActive
    val pillColors = remember(
        activeAccentColor,
        sheetSurfaceColor,
        isSelected,
        onSurfaceColor,
        appTheme.allowTransparency
    ) {
        resolveToolMenuPillColors(
            accentColor = activeAccentColor,
            sheetSurface = sheetSurfaceColor,
            isSelected = isSelected,
            onSurface = onSurfaceColor,
            allowTransparency = appTheme.allowTransparency
        )
    }
    val targetBg = pillColors.background
    val targetIconTint = pillColors.iconTint
    val targetTextColor = pillColors.textColor

    val animatedBg = rememberThemeAwareColor(
        targetValue = targetBg,
        animationSpec = appTheme.colorMotionSpec(150),
        label = "tool_pill_bg"
    )
    val animatedIconTint = rememberThemeAwareColor(
        targetValue = targetIconTint,
        animationSpec = appTheme.colorMotionSpec(130),
        label = "tool_pill_icon_tint"
    )
    val animatedTextColor = rememberThemeAwareColor(
        targetValue = targetTextColor,
        animationSpec = appTheme.colorMotionSpec(130),
        label = "tool_pill_text_color"
    )

    Row(
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .background(animatedBg)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = if (onLongClick != null) "Open related settings" else null
            )
            .padding(horizontal = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = animatedIconTint, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = animatedTextColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BottomActionPill(
    contentDescription: String,
    backgroundColor: Color,
    borderColor: Color,
    iconTint: Color,
    highlightIconOnClick: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    painter: Painter? = null,
    onClick: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val shape = RoundedCornerShape(12.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val animatedBg = rememberThemeAwareColor(
        targetValue = backgroundColor,
        animationSpec = appTheme.colorMotionSpec(160),
        label = "bottom_action_pill_bg"
    )
    val animatedIconTint = rememberThemeAwareColor(
        targetValue = if (highlightIconOnClick && isPressed) appTheme.primary else iconTint,
        animationSpec = appTheme.colorMotionSpec(130),
        label = "bottom_action_pill_icon_tint"
    )
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .background(animatedBg)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        when {
            painter != null -> Icon(
                painter = painter,
                contentDescription = contentDescription,
                tint = animatedIconTint,
                modifier = Modifier.size(21.dp)
            )
            icon != null -> Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = animatedIconTint,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}
