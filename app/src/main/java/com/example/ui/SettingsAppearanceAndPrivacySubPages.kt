package com.example.ui

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NightlightRound
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import com.example.R
import com.example.blocker.BlockerSettingsState
import com.example.blocker.ContentBlockerEngine
import com.example.dns.CustomDnsServer
import com.example.model.AnimationType
import com.example.network.DnsProvider
import com.example.ui.components.AppNotificationBus
import com.example.ui.components.BouncyButton
import com.example.ui.components.BouncyTextButton
import com.example.ui.components.SettingsIconBadge
import com.example.ui.components.SettingsIconToggleRow
import com.example.ui.components.SettingsOptionCard
import com.example.ui.components.adBlockerSettingsItems
import com.example.ui.components.bouncyClickable
import com.example.ui.components.dnsSettingsItems
import com.example.ui.components.savedLoginsSettingsItems
import com.example.ui.theme.DualColorPresets
import com.example.ui.theme.LocalAppTheme
import com.example.ui.theme.NormalColorPresets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

internal fun LazyListScope.settingsAppearanceSubPage(
    uiState: BrowserUiState,
    badgeBgColor: Color,
    onToggleMaterialDesignUi: (Boolean) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onToggleAmoledMode: (Boolean) -> Unit,
    onSelectNormalColor: (Long) -> Unit,
    onSelectDualColor: (Long, Long) -> Unit,
    onResetColor: () -> Unit,
    onToggleSiteThemeColorBar: (Boolean) -> Unit,
    onToggleForceDarkWeb: (Boolean) -> Unit,
    onToggleAnimationsEnabled: (Boolean) -> Unit,
    onToggleReduceAnimations: (Boolean) -> Unit,
    onAnimationScaleChange: (Float) -> Unit,
    onAnimationTypeChange: (AnimationType) -> Unit
) {
    item {
        SettingsOptionCard(title = "UI Style") {
            SettingsIconToggleRow(
                title = "Material Design UI",
                subtitle = if (uiState.materialDesignUi) "Material 3 Expressive" else "Default Compose UI",
                checked = uiState.materialDesignUi,
                onCheckedChange = onToggleMaterialDesignUi,
                icon = Icons.Filled.Palette,
                iconTint = Color(0xFF7C3AED),
                modifier = Modifier.testTag("switch_material_design_ui")
            )
        }
    }
    item {
        val appTheme = LocalAppTheme.current
        SettingsOptionCard(
            title = "Theme Mode",
            icon = Icons.Filled.DarkMode,
            iconTint = Color(0xFF6366F1)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    Triple(ThemeMode.LIGHT, "Light", Icons.Filled.LightMode),
                    Triple(ThemeMode.DARK, "Dark", Icons.Filled.DarkMode),
                    Triple(ThemeMode.SYSTEM, "Auto", Icons.Filled.BrightnessAuto)
                ).forEach { (mode, label, icon) ->
                    val selected = uiState.themeMode == mode
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) appTheme.primary.copy(alpha = 0.18f) else badgeBgColor,
                        border = BorderStroke(1.dp, if (selected) appTheme.primary else appTheme.cardBorder),
                        modifier = Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(12.dp)).bouncyClickable { onThemeModeChange(mode) }
                    ) {
                        Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            Icon(icon, contentDescription = label, tint = if (selected) appTheme.primary else appTheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(label, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = if (selected) appTheme.onSurface else appTheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
    item {
        SettingsOptionCard(title = "AMOLED Mode") {
            SettingsIconToggleRow(
                title = "AMOLED Pure Black Mode",
                checked = uiState.amoledMode,
                onCheckedChange = { enabled ->
                    onToggleAmoledMode(enabled)
                    if (enabled && uiState.themeMode == ThemeMode.LIGHT) {
                        onThemeModeChange(ThemeMode.DARK)
                    }
                },
                icon = Icons.Filled.NightlightRound,
                iconTint = Color(0xFF8B5CF6),
                modifier = Modifier.testTag("toggle_amoled_mode")
            )
        }
    }
    item {
        val appTheme = LocalAppTheme.current
        SettingsOptionCard(
            title = stringResource(R.string.settings_app_colour),
            icon = Icons.Filled.Palette,
            iconTint = Color(0xFFEC4899)
        ) {
            Text("Solid Colors", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = appTheme.onSurface)
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NormalColorPresets.forEach { preset ->
                    val selected = !uiState.isDualColorActive && uiState.customPrimaryHex == preset.colorHex
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onSelectNormalColor(preset.colorHex) }) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(preset.color)
                                .border(if (selected) 3.dp else 1.dp, if (selected) appTheme.onSurface else Color.Transparent, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) Icon(Icons.Filled.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(preset.name.split(" ").first(), fontSize = 10.sp, color = appTheme.onSurface, maxLines = 1)
                    }
                }
            }

            HorizontalDivider(color = appTheme.cardBorder, modifier = Modifier.padding(vertical = 12.dp))
            Text("Dual-Tone Colors", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = appTheme.onSurface)
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DualColorPresets.forEach { preset ->
                    val selected = uiState.isDualColorActive && uiState.customPrimaryHex == preset.darkHex && uiState.customIconBgHex == preset.lightHex
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onSelectDualColor(preset.darkHex, preset.lightHex) }) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .border(if (selected) 3.dp else 1.5.dp, if (selected) appTheme.onSurface else appTheme.cardBorder, CircleShape)
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawArc(preset.darkColor, 90f, 180f, true)
                                drawArc(preset.lightColor, 270f, 180f, true)
                            }
                            if (selected) {
                                Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.55f), modifier = Modifier.size(24.dp).align(Alignment.Center)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Filled.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(preset.name.split(" ").first(), fontSize = 10.sp, color = appTheme.onSurface, maxLines = 1)
                    }
                }
            }

            if (uiState.customPrimaryHex != null || uiState.isDualColorActive) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.clip(RoundedCornerShape(8.dp)).bouncyClickable(onClick = onResetColor)) {
                        Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Filled.RestartAlt, contentDescription = "Reset", tint = appTheme.primary, modifier = Modifier.size(14.dp))
                            Text("Reset Color", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = appTheme.primary)
                        }
                    }
                }
            }
        }
    }
    item {
        val appTheme = LocalAppTheme.current
        SettingsOptionCard(title = "Web Display") {
            SettingsIconToggleRow(
                title = "Website Color Address & Status Bar",
                checked = uiState.siteThemeColorBarEnabled,
                onCheckedChange = onToggleSiteThemeColorBar,
                icon = Icons.Filled.FormatColorFill,
                iconTint = Color(0xFF0EA5E9),
                modifier = Modifier.testTag("toggle_site_theme_color_bar")
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "Force Dark Mode on Web Pages",
                checked = uiState.forceDarkWeb,
                onCheckedChange = onToggleForceDarkWeb,
                icon = Icons.Filled.DarkMode,
                iconTint = Color(0xFF6366F1)
            )
        }
    }
    item {
        val appTheme = LocalAppTheme.current
        SettingsOptionCard(title = "Animation") {
            val animationsEnabled = uiState.animationScale > 0f
            SettingsIconToggleRow(
                title = stringResource(R.string.settings_animation_scale),
                checked = animationsEnabled,
                onCheckedChange = { enabled ->
                    onToggleAnimationsEnabled(enabled)
                    onToggleReduceAnimations(!enabled)
                },
                icon = Icons.Filled.Speed,
                iconTint = Color(0xFF10B981),
                modifier = Modifier.testTag("toggle_animation_scale")
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (animationsEnabled) 1f else 0.45f)
                    .testTag("animation_scale_pills_row"),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("1x" to 1f, "0.75x" to 0.75f, "0.5x" to 0.5f, "0.25x" to 0.25f).forEach { (label, scale) ->
                    val selected = animationsEnabled && abs(uiState.animationScale - scale) < 0.05f
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) appTheme.primary.copy(alpha = 0.18f) else badgeBgColor,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) appTheme.primary else appTheme.cardBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .bouncyClickable {
                                onAnimationScaleChange(scale)
                                onToggleReduceAnimations(scale < 0.75f)
                            }
                            .testTag("animation_scale_pill_$label")
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) appTheme.primary else appTheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = appTheme.cardBorder, modifier = Modifier.padding(vertical = 12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("animation_type_menu_header"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SettingsIconBadge(
                    icon = Icons.Filled.Tune,
                    tint = Color(0xFF0D9488),
                    size = 34.dp,
                    iconSize = 18.dp,
                    cornerRadius = 10.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_animation_type),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (animationsEnabled) appTheme.onSurface else appTheme.onSurfaceVariant
                    )
                    Text(
                        text = if (animationsEnabled) {
                            uiState.animationType.summary
                        } else {
                            "Turned off when Animation Scale is off"
                        },
                        fontSize = 11.sp,
                        color = appTheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (animationsEnabled) appTheme.primary.copy(alpha = 0.14f) else appTheme.surfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        if (animationsEnabled) appTheme.primary.copy(alpha = 0.4f) else appTheme.cardBorder
                    ),
                    modifier = Modifier
                        .semantics(mergeDescendants = true) {}
                        .testTag("animation_type_status")
                ) {
                    Text(
                        text = if (animationsEnabled) uiState.animationType.label else "Off",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (animationsEnabled) appTheme.primary else appTheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (animationsEnabled) 1f else 0.45f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnimationType.entries.forEach { type ->
                    val selected = animationsEnabled && uiState.animationType == type
                    val modeIcon = if (type == AnimationType.LITE) Icons.Filled.Bolt else Icons.Filled.AutoAwesome
                    val modeTint = if (type == AnimationType.LITE) Color(0xFFF59E0B) else Color(0xFF7C3AED)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) appTheme.primary.copy(alpha = 0.12f) else Color.Transparent,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) appTheme.primary else appTheme.cardBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .bouncyClickable(enabled = animationsEnabled, pressedScale = 0.96f) {
                                onAnimationTypeChange(type)
                            }
                            .testTag("animation_type_${type.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SettingsIconBadge(
                                icon = modeIcon,
                                tint = if (selected) appTheme.primary else modeTint,
                                size = 32.dp,
                                iconSize = 17.dp,
                                cornerRadius = 9.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = type.label,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = appTheme.onSurface
                                )
                                Text(
                                    text = type.summary,
                                    fontSize = 11.sp,
                                    color = appTheme.onSurfaceVariant
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = appTheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.settingsAdsBlockerSubPage(
    context: Context,
    coroutineScope: CoroutineScope,
    blockerState: BlockerSettingsState,
    badgeBgColor: Color,
    accentTint: Color,
    cardBgColor: Color,
    cardBorderColor: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    onToggleAdBlock: (Boolean) -> Unit,
    onResetPrivacyStats: () -> Unit
) {
    adBlockerSettingsItems(
        blockerState = blockerState,
        onToggleAdBlocker = { enabled ->
            ContentBlockerEngine.setAdBlockerEnabled(enabled)
            onToggleAdBlock(enabled)
        },
        onSelectAdBlockerMode = { mode ->
            ContentBlockerEngine.setAdBlockerMode(mode)
            AppNotificationBus.show(
                "Ads Blocker mode: ${mode.label} (${mode.subtitle})"
            )
        },
        onToggleTrackerBlocker = { ContentBlockerEngine.setTrackerBlockerEnabled(it) },
        onToggleMalwareBlocker = { ContentBlockerEngine.setMalwareBlockerEnabled(it) },
        onTogglePopupBlocker = { ContentBlockerEngine.setPopupBlockerEnabled(it) },
        onToggleAutoUpdate = { ContentBlockerEngine.setAutoUpdateFilters(it) },
        onSyncFiltersNow = { ContentBlockerEngine.syncFilterLists(forceRefresh = true) },
        onResetCounters = onResetPrivacyStats,
        cardBgColor = cardBgColor,
        cardBorderColor = cardBorderColor,
        badgeBgColor = badgeBgColor,
        accentTint = accentTint,
        primaryTextColor = primaryTextColor,
        secondaryTextColor = secondaryTextColor,
        onToggleUseAllFilterLists = { ContentBlockerEngine.setUseAllFilterLists(it) },
        onImportCustomFilterList = { uri, category ->
            coroutineScope.launch {
                val result = withContext(Dispatchers.IO) {
                    ContentBlockerEngine.importCustomFilterList(context, uri, category)
                }
                result
                    .onSuccess { added ->
                        AppNotificationBus.show("Imported ${added.name}")
                    }
                    .onFailure { err ->
                        AppNotificationBus.show(
                            err.message ?: "Failed to import filter list",
                            isError = true
                        )
                    }
            }
        },
        onToggleCustomFilterList = { id, enabled ->
            ContentBlockerEngine.setCustomFilterListEnabled(id, enabled)
        },
        onRemoveCustomFilterList = { id ->
            ContentBlockerEngine.removeCustomFilterList(id)
        }
    )
}

internal fun LazyListScope.settingsDnsSubPage(
    uiState: BrowserUiState,
    badgeBgColor: Color,
    cardBgColor: Color,
    cardBorderColor: Color,
    accentTint: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    onToggleDnsEnabled: (Boolean) -> Unit,
    onDnsProviderChange: (DnsProvider) -> Unit,
    onSelectCustomDns: (String) -> Unit,
    onAddCustomDns: (String, String, Boolean?) -> Result<CustomDnsServer>,
    onUpdateCustomDns: (String, String, String, Boolean?) -> Result<CustomDnsServer>,
    onRemoveCustomDns: (String) -> Unit
) {
    dnsSettingsItems(
        dnsEnabled = uiState.dnsEnabled,
        onToggleDnsEnabled = onToggleDnsEnabled,
        selectedProvider = uiState.dnsProvider,
        customDnsServers = uiState.customDnsServers,
        activeCustomDnsId = uiState.activeCustomDnsId,
        dnsBlockedCount = uiState.dnsBlockedCount,
        lastResolvedHost = uiState.lastResolvedHost,
        lastResolvedIp = uiState.lastResolvedIp,
        lastDnsLatencyMs = uiState.lastDnsLatencyMs,
        onSelectProvider = onDnsProviderChange,
        onSelectCustomDns = onSelectCustomDns,
        onAddCustomDns = onAddCustomDns,
        onUpdateCustomDns = onUpdateCustomDns,
        onRemoveCustomDns = onRemoveCustomDns,
        cardBgColor = cardBgColor,
        cardBorderColor = cardBorderColor,
        badgeBgColor = badgeBgColor,
        accentTint = accentTint,
        primaryTextColor = primaryTextColor,
        secondaryTextColor = secondaryTextColor
    )
}

internal fun LazyListScope.settingsSavedLoginsSubPage(
    uiState: BrowserUiState,
    badgeBgColor: Color,
    cardBgColor: Color,
    cardBorderColor: Color,
    accentTint: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    onToggleSaveLoginDetails: (Boolean) -> Unit,
    onToggleKeepWebsitesLoggedIn: (Boolean) -> Unit,
    onDeleteSavedLogin: (String) -> Unit,
    onClearAllSavedLogins: () -> Unit,
    onClearNeverSaveDomains: () -> Unit,
    onRequireSavedLoginAuth: ((() -> Unit) -> Unit)?,
    onOpenExportDialog: (() -> Unit)?,
    onOpenImportDialog: (() -> Unit)?
) {
    savedLoginsSettingsItems(
        saveLoginDetailsEnabled = uiState.saveLoginDetailsEnabled,
        keepWebsitesLoggedIn = uiState.keepWebsitesLoggedIn,
        savedLogins = uiState.savedLogins,
        neverSaveDomains = uiState.neverSaveDomains,
        onToggleSaveLoginDetails = onToggleSaveLoginDetails,
        onToggleKeepWebsitesLoggedIn = onToggleKeepWebsitesLoggedIn,
        onDeleteLogin = onDeleteSavedLogin,
        onClearAllLogins = onClearAllSavedLogins,
        onClearNeverSaveDomains = onClearNeverSaveDomains,
        cardBgColor = cardBgColor,
        cardBorderColor = cardBorderColor,
        badgeBgColor = badgeBgColor,
        accentTint = accentTint,
        primaryTextColor = primaryTextColor,
        secondaryTextColor = secondaryTextColor,
        onRequireAuth = onRequireSavedLoginAuth,
        onExportEncryptedLogins = onOpenExportDialog,
        onImportEncryptedLogins = onOpenImportDialog
    )
}

internal fun LazyListScope.settingsPrivacySecuritySubPage(
    uiState: BrowserUiState,
    onToggleAppSecurity: (Boolean) -> Unit,
    onToggleLockIncognito: (Boolean) -> Unit,
    onToggleLockSavedLogins: (Boolean) -> Unit,
    onToggleSafeBrowsing: (Boolean) -> Unit,
    onToggleHttpsOnly: (Boolean) -> Unit,
    onToggleBlockThirdPartyCookies: (Boolean) -> Unit,
    onToggleJavaScript: (Boolean) -> Unit,
    onClearBrowsingData: () -> Unit,
    onClearSiteDataForDomain: (String) -> Unit
) {
    item {
        val appTheme = LocalAppTheme.current
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_app_security_card"),
            shape = RoundedCornerShape(16.dp),
            color = appTheme.cardBg,
            border = BorderStroke(1.dp, appTheme.cardBorder)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SettingsIconBadge(
                        icon = Icons.Filled.Security,
                        tint = Color(0xFF4F46E5),
                        size = 40.dp,
                        iconSize = 21.dp,
                        cornerRadius = 12.dp,
                        contentDescription = "App Security"
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "App Security (Lite)",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = appTheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = uiState.appSecurityEnabled,
                        onCheckedChange = onToggleAppSecurity,
                        modifier = Modifier.testTag("toggle_app_security"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = appTheme.primary
                        )
                    )
                }
            }
        }
    }
    item {
        val appTheme = LocalAppTheme.current
        SettingsOptionCard(title = "Biometric & Device Locks") {
            SettingsIconToggleRow(
                title = "Lock Incognito Mode",
                checked = uiState.lockIncognito,
                onCheckedChange = onToggleLockIncognito,
                icon = Icons.Filled.VisibilityOff,
                iconTint = Color(0xFF7C3AED),
                modifier = Modifier.testTag("toggle_lock_incognito")
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "Lock Saved Login Passwords",
                checked = uiState.lockSavedLogins,
                onCheckedChange = onToggleLockSavedLogins,
                icon = Icons.Filled.Key,
                iconTint = Color(0xFFD97706),
                modifier = Modifier.testTag("toggle_lock_saved_logins")
            )
        }
    }
    item {
        val appTheme = LocalAppTheme.current
        SettingsOptionCard(title = "Web Protection & Cookies") {
            SettingsIconToggleRow(
                title = "Safe Browsing Protection",
                checked = uiState.safeBrowsingEnabled,
                onCheckedChange = onToggleSafeBrowsing,
                icon = Icons.Filled.GppGood,
                iconTint = Color(0xFF059669)
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "HTTPS-Only Mode",
                checked = uiState.httpsOnlyMode,
                onCheckedChange = onToggleHttpsOnly,
                icon = Icons.Filled.Lock,
                iconTint = Color(0xFF0284C7)
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "Block Third-Party Cookies",
                checked = uiState.blockThirdPartyCookies,
                onCheckedChange = onToggleBlockThirdPartyCookies,
                icon = Icons.Filled.Block,
                iconTint = Color(0xFFE11D48)
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "JavaScript Enabled",
                checked = uiState.javaScriptEnabled,
                onCheckedChange = onToggleJavaScript,
                icon = Icons.Filled.Code,
                iconTint = Color(0xFF6366F1)
            )
            Spacer(modifier = Modifier.height(10.dp))
            BouncyButton(
                onClick = {
                    onClearBrowsingData()
                    AppNotificationBus.show("History, cache, DNS cache & cookies cleared")
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFBA1A1A), contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Clear Browsing Data & Cache Now", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
    item {
        val appTheme = LocalAppTheme.current
        SettingsOptionCard(
            title = "Site Cookies & Storage",
            icon = Icons.Filled.Storage,
            iconTint = Color(0xFFF59E0B)
        ) {
            Text(
                text = "Manage per-site cookies and local web storage saved while browsing.",
                fontSize = 12.sp,
                color = appTheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (uiState.visitedDomains.isEmpty()) {
                Text(
                    text = "No site storage recorded yet.",
                    fontSize = 12.sp,
                    color = appTheme.onSurfaceVariant,
                    modifier = Modifier.testTag("site_storage_empty_text")
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    uiState.visitedDomains.forEachIndexed { idx, domain ->
                        if (idx > 0) HorizontalDivider(color = appTheme.cardBorder)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = domain,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = appTheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            BouncyTextButton(
                                onClick = {
                                    onClearSiteDataForDomain(domain)
                                    AppNotificationBus.show("Cleared storage for $domain")
                                },
                                modifier = Modifier.testTag("clear_site_storage_$domain")
                            ) {
                                Text("Clear", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.settingsWebpageZoomSubPage(
    uiState: BrowserUiState,
    onWebZoomChange: (Int) -> Unit,
    onTogglePinchToZoom: (Boolean) -> Unit,
    onTextZoomChange: (Int) -> Unit
) {
    item {
        val appTheme = LocalAppTheme.current
        SettingsOptionCard(
            title = "Webpage Zoom In / Out",
            icon = Icons.Filled.ZoomIn,
            iconTint = Color(0xFF0891B2)
        ) {
            Text("Default Page Zoom", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = appTheme.onSurface)
            Spacer(modifier = Modifier.height(10.dp))
            ZoomPercentSliderControl(
                percent = uiState.webZoomPercent,
                onPercentChange = onWebZoomChange,
                sliderTag = "settings_zoom_slider",
                percentBadgeTag = "settings_zoom_percent_label",
                minLabelTag = "settings_zoom_min_label",
                maxLabelTag = "settings_zoom_max_label",
                accentColor = appTheme.primary
            )
            if (uiState.webZoomPercent != 100) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .bouncyClickable { onWebZoomChange(100) }
                            .testTag("settings_zoom_reset_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Filled.RestartAlt, contentDescription = stringResource(R.string.zoom_reset), tint = appTheme.primary, modifier = Modifier.size(16.dp))
                            Text(stringResource(R.string.zoom_reset), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = appTheme.primary)
                        }
                    }
                }
            }
        }
    }
    item {
        val appTheme = LocalAppTheme.current
        SettingsOptionCard(
            title = "Live Preview",
            icon = Icons.Filled.Visibility,
            iconTint = Color(0xFF7C3AED)
        ) {
            val previewScale = (uiState.webZoomPercent.coerceIn(70, 150) / 100f).coerceIn(0.70f, 1.50f)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = appTheme.background,
                border = BorderStroke(1.dp, appTheme.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "Article Headline",
                        fontSize = (14f * previewScale).coerceIn(9f, 24f).sp,
                        fontWeight = FontWeight.Bold,
                        color = appTheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Webpage content, cards, and media scale smoothly.",
                        fontSize = (11.5f * previewScale).coerceIn(8f, 20f).sp,
                        color = appTheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
    item {
        SettingsOptionCard(title = "Pinch & Gesture Zoom") {
            SettingsIconToggleRow(
                title = stringResource(R.string.zoom_pinch_title),
                checked = uiState.pinchToZoomEnabled,
                onCheckedChange = onTogglePinchToZoom,
                icon = Icons.Filled.ZoomIn,
                iconTint = Color(0xFF10B981),
                modifier = Modifier.testTag("toggle_pinch_to_zoom")
            )
        }
    }
    item {
        val appTheme = LocalAppTheme.current
        SettingsOptionCard(
            title = "Text-Only Scaling",
            icon = Icons.Filled.TextFields,
            iconTint = Color(0xFFF59E0B)
        ) {
            Text("Text Font Size", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = appTheme.onSurface)
            Spacer(modifier = Modifier.height(10.dp))
            ZoomPercentSliderControl(
                percent = uiState.textZoomPercent,
                onPercentChange = onTextZoomChange,
                sliderTag = "settings_text_zoom_slider",
                percentBadgeTag = "settings_text_zoom_percent_label",
                minLabelTag = "settings_text_zoom_min_label",
                maxLabelTag = "settings_text_zoom_max_label",
                accentColor = appTheme.primary
            )
            if (uiState.textZoomPercent != 100) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .bouncyClickable { onTextZoomChange(100) }
                            .testTag("settings_text_zoom_reset_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Filled.RestartAlt, contentDescription = stringResource(R.string.zoom_reset), tint = appTheme.primary, modifier = Modifier.size(16.dp))
                            Text(stringResource(R.string.zoom_reset), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = appTheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomPercentSliderControl(
    percent: Int,
    onPercentChange: (Int) -> Unit,
    sliderTag: String,
    percentBadgeTag: String,
    minLabelTag: String,
    maxLabelTag: String,
    accentColor: Color
) {
    val appTheme = LocalAppTheme.current
    val snapped = ((percent / 5f).roundToInt() * 5).coerceIn(70, 150)
    val fraction = ((snapped - 70) / 80f).coerceIn(0f, 1f)

    Column(modifier = Modifier.fillMaxWidth()) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val density = LocalDensity.current
            val containerWidthPx = constraints.maxWidth
            var badgeWidthPx by remember {
                mutableIntStateOf(with(density) { 46.dp.toPx().roundToInt() })
            }
            val thumbInsetPx = with(density) { 10.dp.toPx() }
            val usableWidthPx = (containerWidthPx - 2f * thumbInsetPx).coerceAtLeast(0f)
            val thumbCenterXPx = thumbInsetPx + usableWidthPx * fraction
            val targetOffsetX = (thumbCenterXPx - badgeWidthPx / 2f)
                .coerceIn(0f, (containerWidthPx - badgeWidthPx).toFloat().coerceAtLeast(0f))
                .roundToInt()
            val animatedOffsetX by animateIntAsState(
                targetValue = targetOffsetX,
                animationSpec = spring(
                    stiffness = Spring.StiffnessMedium,
                    dampingRatio = Spring.DampingRatioNoBouncy
                ),
                label = "${sliderTag}_badge_offset"
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = accentColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                modifier = Modifier
                    .offset { IntOffset(animatedOffsetX, 0) }
                    .onSizeChanged { badgeWidthPx = it.width }
                    .semantics(mergeDescendants = true) {}
                    .testTag(percentBadgeTag)
            ) {
                Text(
                    text = "$snapped%",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Slider(
            value = snapped.toFloat(),
            onValueChange = { raw ->
                val updated = ((raw / 5f).roundToInt() * 5).coerceIn(70, 150)
                onPercentChange(updated)
            },
            valueRange = 70f..150f,
            steps = 15,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(sliderTag),
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = accentColor.copy(alpha = 0.2f),
                activeTickColor = Color.White.copy(alpha = 0.85f),
                inactiveTickColor = accentColor.copy(alpha = 0.6f)
            )
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "70%",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = appTheme.onSurfaceVariant,
                modifier = Modifier.testTag(minLabelTag)
            )
            Text(
                text = "150%",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = appTheme.onSurfaceVariant,
                modifier = Modifier.testTag(maxLabelTag)
            )
        }
    }
}
