package com.example.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.WrapText
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BlurOn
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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.filled.ViewStream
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.core.graphics.ColorUtils
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntAsState
import com.example.R
import com.example.blocker.BlockerSettingsState
import com.example.blocker.ContentBlockerEngine
import com.example.data.SiteRule
import com.example.data.SiteSettingsStore
import com.example.dns.CustomDnsServer
import com.example.model.AnimationType
import com.example.model.UiDesignTier
import com.example.network.DnsProvider
import com.example.ui.components.AppNotificationBus
import com.example.ui.components.BouncyButton
import com.example.ui.components.PerSiteSettingsStorageCard
import com.example.ui.components.SettingsIconBadge
import com.example.ui.components.SettingsIconToggleRow
import com.example.ui.components.SettingsOptionCard
import com.example.ui.components.adBlockerSettingsItems
import com.example.ui.components.bouncyClickable
import com.example.ui.components.dnsSettingsItems
import com.example.ui.components.proxySettingsItems
import com.example.ui.components.savedLoginsSettingsItems
import com.example.ui.theme.LocalAppTheme
import com.example.ui.theme.NormalColorPresets
import com.example.ui.theme.UiGradientPresets
import com.example.ui.theme.paletteForUiDesignTier
import kotlin.math.abs
import kotlin.math.roundToInt

internal fun LazyListScope.settingsUiAndDesignSubPage(
    uiState: BrowserUiState,
    badgeBgColor: Color,
    onToggleMaterialDesignUi: (Boolean) -> Unit,
    onUiDesignTierChange: (UiDesignTier) -> Unit = {},
    onToggleBlurUi: (Boolean) -> Unit = {},
    onToggleUiGradient: (Boolean) -> Unit = {},
    onSelectUiGradient: (String?) -> Unit = {},
    onToggleAnimationsEnabled: (Boolean) -> Unit,
    onToggleReduceAnimations: (Boolean) -> Unit,
    onAnimationScaleChange: (Float) -> Unit,
    onToggleTabAnimation: (Boolean) -> Unit = {},
    onTabAnimationScaleChange: (Float) -> Unit = {},
    onAnimationTypeChange: (AnimationType) -> Unit
) {
    item {
        SettingsOptionCard {
            SettingsIconToggleRow(
                title = "Material Design UI",
                subtitle = if (uiState.materialDesignUi) "Material 3 Expressive UI, theme & colors" else "Jetpack Compose UI, theme & colors only",
                checked = uiState.materialDesignUi,
                onCheckedChange = onToggleMaterialDesignUi,
                icon = Icons.Filled.Palette,
                iconTint = Color(0xFF7C3AED),
                modifier = Modifier.testTag("switch_material_design_ui")
            )
        }
    }
    item {
        UiDesignTierSelectorCard(
            selectedTier = uiState.uiDesignTier,
            onSelectTier = onUiDesignTierChange
        )
    }
    item {
        SettingsOptionCard {
            SettingsIconToggleRow(
                title = "Blur UI",
                subtitle = if (uiState.blurUiEnabled) {
                    "Frosted blur on bar backdrops, menus, sheets, settings & floating pills"
                } else {
                    "Solid backgrounds without backdrop blur"
                },
                checked = uiState.blurUiEnabled,
                onCheckedChange = onToggleBlurUi,
                icon = Icons.Filled.BlurOn,
                iconTint = Color(0xFF0EA5E9),
                modifier = Modifier.testTag("toggle_blur_ui")
            )
        }
    }
    item {
        val appTheme = LocalAppTheme.current
        val gradientEnabled = uiState.uiGradientEnabled
        val selectedGradientId = uiState.uiGradientId ?: UiGradientPresets.first().id
        SettingsOptionCard {
            SettingsIconToggleRow(
                title = "Gradient UI",
                subtitle = if (gradientEnabled) {
                    if (appTheme.isDark) "Dark gradient on bars, menus & settings" else "Light gradient on bars, menus & settings"
                } else {
                    "Off — solid backgrounds on bars, menus & settings"
                },
                checked = gradientEnabled,
                onCheckedChange = onToggleUiGradient,
                icon = Icons.Filled.AutoAwesome,
                iconTint = Color(0xFFEC4899),
                modifier = Modifier.testTag("toggle_gradient_ui")
            )
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (gradientEnabled) 1f else 0.50f)
                    .testTag("gradient_ui_grid"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                UiGradientPresets.chunked(5).forEach { rowPresets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        rowPresets.forEach { preset ->
                            val selected = gradientEnabled && selectedGradientId == preset.id
                            val swatchColors = preset.colorsFor(appTheme.isDark)
                            val accentColors = preset.colors
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectUiGradient(preset.id) }
                                    .padding(vertical = 4.dp)
                                    .testTag("gradient_preset_${preset.id}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(swatchColors))
                                        .border(
                                            width = if (selected) 2.5.dp else 1.2.dp,
                                            brush = Brush.linearGradient(
                                                if (selected) listOf(appTheme.onSurface, appTheme.onSurface) else accentColors
                                            ),
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        val checkTint = if (appTheme.isDark) Color.White else Color(0xFF0F172A)
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = "Selected ${preset.name}",
                                            tint = checkTint,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = preset.name,
                                    fontSize = 10.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = appTheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        repeat((5 - rowPresets.size).coerceAtLeast(0)) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
    item {
        val appTheme = LocalAppTheme.current
        val gradientEnabled = uiState.uiGradientEnabled
        val selectedGradientId = uiState.uiGradientId ?: UiGradientPresets.first().id
        SettingsOptionCard {
            SettingsIconToggleRow(
                title = "Gradient UI",
                subtitle = if (gradientEnabled) {
                    if (appTheme.isDark) "Dark gradient on bars, menus & settings" else "Light gradient on bars, menus & settings"
                } else {
                    "Off — solid backgrounds on bars, menus & settings"
                },
                checked = gradientEnabled,
                onCheckedChange = onToggleUiGradient,
                icon = Icons.Filled.AutoAwesome,
                iconTint = Color(0xFFEC4899),
                modifier = Modifier.testTag("toggle_gradient_ui")
            )
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (gradientEnabled) 1f else 0.50f)
                    .testTag("gradient_ui_grid"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                UiGradientPresets.chunked(5).forEach { rowPresets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        rowPresets.forEach { preset ->
                            val selected = gradientEnabled && selectedGradientId == preset.id
                            val swatchColors = preset.colorsFor(appTheme.isDark)
                            val accentColors = preset.colors
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectUiGradient(preset.id) }
                                    .padding(vertical = 4.dp)
                                    .testTag("gradient_preset_${preset.id}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(swatchColors))
                                        .border(
                                            width = if (selected) 2.5.dp else 1.2.dp,
                                            brush = Brush.linearGradient(
                                                if (selected) listOf(appTheme.onSurface, appTheme.onSurface) else accentColors
                                            ),
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        val checkTint = if (appTheme.isDark) Color.White else Color(0xFF0F172A)
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = "Selected ${preset.name}",
                                            tint = checkTint,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = preset.name,
                                    fontSize = 10.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = appTheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        repeat((5 - rowPresets.size).coerceAtLeast(0)) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
    item {
        val appTheme = LocalAppTheme.current
        SettingsOptionCard {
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
                listOf("High" to 1f, "Medium" to 0.75f, "Low" to 0.5f, "Smooth" to 0.25f).forEach { (label, scale) ->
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
        }
    }
    item {
        val appTheme = LocalAppTheme.current
        val isAnimOn = uiState.tabAnimationEnabled
        val currentScale = uiState.tabAnimationScale.coerceIn(0.25f, 1f)
        val scaleOptions = listOf(
            1.0f to "1x",
            0.75f to "0.75x",
            0.5f to "0.5x",
            0.25f to "0.25x"
        )
        SettingsOptionCard {
            SettingsIconToggleRow(
                title = "Tab switching animation",
                checked = isAnimOn,
                onCheckedChange = onToggleTabAnimation,
                icon = Icons.Filled.SwapHoriz,
                iconTint = Color(0xFF8B5CF6),
                modifier = Modifier.testTag("toggle_tab_animation")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (isAnimOn) "Animation speed" else "Off — no animation when switching tabs",
                fontSize = 12.sp,
                color = appTheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 46.dp, bottom = 8.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 46.dp, end = 4.dp, bottom = 4.dp)
                    .alpha(if (isAnimOn) 1f else 0.45f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                scaleOptions.forEach { (value, label) ->
                    val isSelected = abs(currentScale - value) < 0.01f
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isSelected && isAnimOn) {
                            appTheme.primary
                        } else {
                            appTheme.onSurfaceVariant.copy(alpha = 0.10f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isSelected && isAnimOn) {
                                appTheme.primary
                            } else {
                                appTheme.cardBorder
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .bouncyClickable(enabled = isAnimOn, pressedScale = 0.90f) {
                                onTabAnimationScaleChange(value)
                            }
                            .testTag("tab_anim_scale_${label}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected && isAnimOn) {
                                    Color.White
                                } else {
                                    appTheme.onSurface
                                },
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
    item {
        val appTheme = LocalAppTheme.current
        val animationsEnabled = uiState.animationScale > 0f
        SettingsOptionCard(
            title = stringResource(R.string.settings_animation_type),
            modifier = Modifier.testTag("animation_type_menu_header")
        ) {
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

internal fun LazyListScope.settingsAppearanceSubPage(
    uiState: BrowserUiState,
    badgeBgColor: Color,
    onThemeModeChange: (ThemeMode) -> Unit,
    onToggleAmoledMode: (Boolean) -> Unit,
    onSelectNormalColor: (Long) -> Unit,
    onResetColor: () -> Unit,
    onToggleFloatingToolbar: (Boolean) -> Unit = {},
    onTogglePillAddressBar: (Boolean) -> Unit = {},
    onToggleFloatingAddressBar: (Boolean) -> Unit = {},
    onAddressBarPositionChange: (com.example.model.AddressBarPosition) -> Unit = {},
    onToggleNarrowBars: (Boolean) -> Unit = {}
) {
    item {
        val appTheme = LocalAppTheme.current
        SettingsOptionCard(title = "Bars & Navigation") {
            val isPillCombinedOn = uiState.floatingToolbarEnabled || uiState.pillAddressBarEnabled
            SettingsIconToggleRow(
                title = "Pill Toolbar / Address Bar",
                subtitle = when {
                    isPillCombinedOn && uiState.floatingAddressBarEnabled ->
                        "Pill bottom bar • Address bar switched to Floating"
                    isPillCombinedOn ->
                        "Pill bottom bar & pill address bar"
                    else ->
                        "Docked full-width bars"
                },
                checked = isPillCombinedOn,
                onCheckedChange = { enabled ->
                    onToggleFloatingToolbar(enabled)
                    onTogglePillAddressBar(enabled)
                },
                icon = Icons.Filled.ViewStream,
                iconTint = Color(0xFF0EA5E9),
                modifier = Modifier.testTag("toggle_floating_toolbar")
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "Floating Address Bar",
                subtitle = if (uiState.floatingAddressBarEnabled) {
                    "Floating pill over webpage • auto-hides after 3s"
                } else {
                    "Docked top bar"
                },
                checked = uiState.floatingAddressBarEnabled,
                onCheckedChange = onToggleFloatingAddressBar,
                icon = Icons.Filled.Search,
                iconTint = Color(0xFF10B981),
                modifier = Modifier.testTag("toggle_floating_address_bar")
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 48.dp, top = 4.dp, bottom = 10.dp)
                    .alpha(if (uiState.floatingAddressBarEnabled) 1f else 0.55f)
                    .testTag("address_bar_position_section")
            ) {
                Text(
                    text = "Address Bar Position",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = appTheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("address_bar_position_row"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(
                        Triple(
                            com.example.model.AddressBarPosition.TOP,
                            "Top",
                            Icons.Filled.VerticalAlignTop
                        ),
                        Triple(
                            com.example.model.AddressBarPosition.BOTTOM,
                            "Bottom",
                            Icons.Filled.VerticalAlignBottom
                        )
                    ).forEach { (position, label, icon) ->
                        val selected = uiState.addressBarPosition == position
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) {
                                appTheme.primary.copy(alpha = 0.16f)
                            } else {
                                appTheme.surfaceVariant.copy(alpha = 0.55f)
                            },
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) appTheme.primary else appTheme.cardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(
                                    role = androidx.compose.ui.semantics.Role.Tab,
                                    onClickLabel = "$label address bar position"
                                ) { onAddressBarPositionChange(position) }
                                .testTag("address_bar_position_${position.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label,
                                    tint = if (selected) appTheme.primary else appTheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = label,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) appTheme.primary else appTheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = "Narrow Top/Bottom Bar",
                subtitle = if (uiState.narrowBarsEnabled) "Compact address bar & toolbar height" else "Default address bar & toolbar height",
                checked = uiState.narrowBarsEnabled,
                onCheckedChange = onToggleNarrowBars,
                icon = Icons.Filled.UnfoldLess,
                iconTint = Color(0xFFF59E0B),
                modifier = Modifier.testTag("toggle_narrow_bars")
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
        SettingsOptionCard {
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("appearance_color_grid"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                NormalColorPresets.chunked(5).forEach { rowPresets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        rowPresets.forEach { preset ->
                            val selected = uiState.customPrimaryHex == preset.colorHex
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectNormalColor(preset.colorHex) }
                                    .padding(vertical = 4.dp)
                                    .testTag("appearance_color_${preset.id}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(preset.color)
                                        .border(
                                            width = if (selected) 3.dp else 1.dp,
                                            color = if (selected) appTheme.onSurface else Color.Transparent,
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        val checkTint = if (ColorUtils.calculateLuminance(preset.color.toArgb()) > 0.55) {
                                            Color(0xFF0F172A)
                                        } else {
                                            Color.White
                                        }
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = "Selected ${preset.name}",
                                            tint = checkTint,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = preset.name.split(" ").first(),
                                    fontSize = 10.sp,
                                    color = appTheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        repeat((5 - rowPresets.size).coerceAtLeast(0)) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            if (uiState.customPrimaryHex != null) {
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
}

internal fun LazyListScope.settingsAdsBlockerSubPage(
    blockerState: BlockerSettingsState,
    badgeBgColor: Color,
    accentTint: Color,
    cardBgColor: Color,
    cardBorderColor: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    onToggleAdBlock: (Boolean) -> Unit,
    onResetPrivacyStats: () -> Unit,
    antiTrackingStrictEnabled: Boolean = false,
    onToggleAntiTrackingStrict: (Boolean) -> Unit = {}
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
        onResetCounters = onResetPrivacyStats,
        cardBgColor = cardBgColor,
        cardBorderColor = cardBorderColor,
        badgeBgColor = badgeBgColor,
        accentTint = accentTint,
        primaryTextColor = primaryTextColor,
        secondaryTextColor = secondaryTextColor,
        onToggleAdultBlocker = { enabled ->
            ContentBlockerEngine.setAdultBlockerEnabled(enabled)
        },
        antiTrackingStrictEnabled = antiTrackingStrictEnabled,
        onToggleAntiTrackingStrict = onToggleAntiTrackingStrict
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

internal fun LazyListScope.settingsProxySubPage(
    uiState: BrowserUiState,
    badgeBgColor: Color,
    cardBgColor: Color,
    cardBorderColor: Color,
    accentTint: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    onToggleProxyEnabled: (Boolean) -> Unit,
    onSelectProxy: (String) -> Unit,
    onAddProxy: (
        name: String,
        type: com.example.proxy.ProxyType,
        host: String,
        portText: String,
        username: String,
        password: String,
        bypassRules: String
    ) -> Result<com.example.proxy.ProxyServer>,
    onUpdateProxy: (
        id: String,
        name: String,
        type: com.example.proxy.ProxyType,
        host: String,
        portText: String,
        username: String,
        password: String,
        bypassRules: String
    ) -> Result<com.example.proxy.ProxyServer>,
    onRemoveProxy: (String) -> Unit,
    onGlobalBypassRulesChange: (String) -> Unit,
    onToggleRouteDownloads: (Boolean) -> Unit,
    onToggleRouteSuggestions: (Boolean) -> Unit,
    onToggleDirectFallback: (Boolean) -> Unit,
    onToggleIncognitoOnly: (Boolean) -> Unit
) {
    proxySettingsItems(
        proxyEnabled = uiState.proxyEnabled,
        proxyServers = uiState.proxyServers,
        activeProxyId = uiState.activeProxyId,
        globalBypassRules = uiState.proxyBypassRules,
        routeDownloads = uiState.proxyRouteDownloads,
        routeSuggestions = uiState.proxyRouteSuggestions,
        directFallback = uiState.proxyDirectFallback,
        incognitoOnly = uiState.proxyIncognitoOnly,
        onToggleProxyEnabled = onToggleProxyEnabled,
        onSelectProxy = onSelectProxy,
        onAddProxy = onAddProxy,
        onUpdateProxy = onUpdateProxy,
        onRemoveProxy = onRemoveProxy,
        onGlobalBypassRulesChange = onGlobalBypassRulesChange,
        onToggleRouteDownloads = onToggleRouteDownloads,
        onToggleRouteSuggestions = onToggleRouteSuggestions,
        onToggleDirectFallback = onToggleDirectFallback,
        onToggleIncognitoOnly = onToggleIncognitoOnly,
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
    onDeleteSavedLogin: (String) -> Unit,
    onClearAllSavedLogins: () -> Unit,
    onClearNeverSaveDomains: () -> Unit,
    onRequireSavedLoginAuth: ((() -> Unit) -> Unit)?
) {
    savedLoginsSettingsItems(
        saveLoginDetailsEnabled = uiState.saveLoginDetailsEnabled,
        savedLogins = uiState.savedLogins,
        neverSaveDomains = uiState.neverSaveDomains,
        onToggleSaveLoginDetails = onToggleSaveLoginDetails,
        onDeleteLogin = onDeleteSavedLogin,
        onClearAllLogins = onClearAllSavedLogins,
        onClearNeverSaveDomains = onClearNeverSaveDomains,
        cardBgColor = cardBgColor,
        cardBorderColor = cardBorderColor,
        badgeBgColor = badgeBgColor,
        accentTint = accentTint,
        primaryTextColor = primaryTextColor,
        secondaryTextColor = secondaryTextColor,
        onRequireAuth = onRequireSavedLoginAuth
    )
}

internal fun LazyListScope.settingsPrivacySecuritySubPage(
    uiState: BrowserUiState,
    onToggleAppSecurity: (Boolean) -> Unit,
    onToggleLockIncognito: (Boolean) -> Unit,
    onToggleLockSavedLogins: (Boolean) -> Unit,
    onToggleSafeBrowsing: (Boolean) -> Unit,
    onToggleAntiTrackingStrict: (Boolean) -> Unit = {},
    onToggleHttpsOnly: (Boolean) -> Unit,
    onToggleBlockThirdPartyCookies: (Boolean) -> Unit,
    onToggleJavaScript: (Boolean) -> Unit,
    onClearBrowsingData: () -> Unit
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
                        text = "App Security",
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
                title = "Strict Anti-Tracking, GPC & Fingerprint Guard",
                checked = uiState.antiTrackingStrictEnabled,
                onCheckedChange = onToggleAntiTrackingStrict,
                icon = Icons.Filled.Security,
                iconTint = Color(0xFF7C3AED),
                modifier = Modifier.testTag("toggle_anti_tracking_strict")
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
        }
    }
}

internal fun LazyListScope.settingsSiteSettingsStorageSubPage(
    uiState: BrowserUiState,
    onClearSiteDataForDomain: (String) -> Unit,
    onUpdateSiteRule: (String, (SiteRule) -> SiteRule) -> Unit = { domain, transform ->
        SiteSettingsStore.updateRule(domain, transform)
    },
    onResetSiteRule: (String) -> Unit = { domain ->
        SiteSettingsStore.clearRule(domain)
    },
    onClearAllSiteData: () -> Unit = {
        uiState.visitedDomains.forEach { onClearSiteDataForDomain(it) }
        SiteSettingsStore.clearVisitedDomains()
    }
) {
    item {
        PerSiteSettingsStorageCard(
            visitedDomains = uiState.visitedDomains,
            siteRulesVersion = uiState.siteRulesVersion,
            globalAdBlockEnabled = uiState.adBlockEnabled,
            globalJavaScriptEnabled = uiState.javaScriptEnabled,
            globalDesktopMode = uiState.desktopMode,
            globalWebZoomPercent = uiState.webZoomPercent,
            onUpdateSiteRule = onUpdateSiteRule,
            onResetSiteRule = onResetSiteRule,
            onClearSiteDataForDomain = onClearSiteDataForDomain,
            onClearAllSiteData = onClearAllSiteData
        )
    }
}

internal fun LazyListScope.settingsWebpageZoomSubPage(
    uiState: BrowserUiState,
    onWebZoomChange: (Int) -> Unit,
    onTogglePinchToZoom: (Boolean) -> Unit,
    onTextZoomChange: (Int) -> Unit,
    onToggleTextWrap: (Boolean) -> Unit = {}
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
        val appTheme = LocalAppTheme.current
        SettingsOptionCard {
            SettingsIconToggleRow(
                title = stringResource(R.string.zoom_pinch_title),
                checked = uiState.pinchToZoomEnabled,
                onCheckedChange = onTogglePinchToZoom,
                icon = Icons.Filled.ZoomIn,
                iconTint = Color(0xFF10B981),
                modifier = Modifier.testTag("toggle_pinch_to_zoom")
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = stringResource(R.string.settings_text_wrap),
                subtitle = stringResource(R.string.settings_text_wrap_desc),
                checked = uiState.textWrapEnabled,
                onCheckedChange = onToggleTextWrap,
                icon = Icons.AutoMirrored.Filled.WrapText,
                iconTint = Color(0xFF0EA5E9),
                modifier = Modifier.testTag("toggle_text_wrap")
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
                animationSpec = appTheme.motionSpec(
                    baseMs = 160,
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    baseStiffness = Spring.StiffnessMedium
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

@Composable
private fun UiDesignTierSelectorCard(
    selectedTier: UiDesignTier,
    onSelectTier: (UiDesignTier) -> Unit
) {
    val appTheme = LocalAppTheme.current
    SettingsOptionCard(
        title = "UI Design",
        subtitle = selectedTier.label,
        icon = Icons.Filled.AutoAwesome,
        iconTint = appTheme.primary,
        modifier = Modifier.testTag("ui_design_card")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            UiDesignTier.entries.forEach { tier ->
                val isSelected = tier == selectedTier
                val tierPalette = remember(tier, appTheme.isDark) {
                    paletteForUiDesignTier(tier, appTheme.isDark)
                }
                val itemCorner = when (tier) {
                    UiDesignTier.LITE -> 10.dp
                    UiDesignTier.LITE_BALANCE -> 13.dp
                    UiDesignTier.NORMAL -> 16.dp
                    UiDesignTier.HIGH_BALANCE -> 18.dp
                    UiDesignTier.HIGH -> 22.dp
                }
                val itemShape = RoundedCornerShape(itemCorner)
                val rowBg = if (isSelected) {
                    tierPalette.primary.copy(alpha = if (appTheme.isDark) 0.18f else 0.10f)
                } else {
                    appTheme.surfaceVariant.copy(alpha = if (appTheme.isDark) 0.42f else 0.52f)
                }
                val rowBorderColor = if (isSelected) {
                    tierPalette.primary
                } else {
                    appTheme.cardBorder
                }
                val rowBorderWidth = if (isSelected) 1.5.dp else 0.8.dp

                Surface(
                    shape = itemShape,
                    color = rowBg,
                    border = BorderStroke(rowBorderWidth, rowBorderColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .clip(itemShape)
                        .bouncyClickable(pressedScale = 0.98f) { onSelectTier(tier) }
                        .testTag("ui_design_option_${tier.testTagSuffix}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UiDesignMiniPreview(
                            tier = tier,
                            isDark = appTheme.isDark,
                            isAmoled = appTheme.isAmoled
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tier.label,
                                fontSize = 14.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                color = appTheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = tier.summary,
                                fontSize = 11.5.sp,
                                color = appTheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "${tier.label} selected",
                                tint = tierPalette.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .border(1.5.dp, appTheme.onSurfaceVariant.copy(alpha = 0.35f), CircleShape)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UiDesignMiniPreview(
    tier: UiDesignTier,
    isDark: Boolean,
    isAmoled: Boolean
) {
    val palette = remember(tier, isDark) { paletteForUiDesignTier(tier, isDark) }
    val outerCorner = when (tier) {
        UiDesignTier.LITE -> 5.dp
        UiDesignTier.LITE_BALANCE -> 7.dp
        UiDesignTier.NORMAL -> 9.dp
        UiDesignTier.HIGH_BALANCE -> 11.dp
        UiDesignTier.HIGH -> 13.dp
    }
    val barCorner = when (tier) {
        UiDesignTier.LITE -> 2.dp
        UiDesignTier.LITE_BALANCE -> 4.dp
        UiDesignTier.NORMAL -> 6.dp
        UiDesignTier.HIGH_BALANCE -> 8.dp
        UiDesignTier.HIGH -> 999.dp
    }
    val floatingBar = tier == UiDesignTier.HIGH_BALANCE || tier == UiDesignTier.HIGH
    val bgModifier = if (!isAmoled && palette.backgroundEnd != null) {
        Modifier.background(Brush.verticalGradient(listOf(palette.background, palette.backgroundEnd)))
    } else {
        Modifier.background(if (isAmoled) Color(0xFF000000) else palette.background)
    }

    Box(
        modifier = Modifier
            .size(width = 58.dp, height = 42.dp)
            .clip(RoundedCornerShape(outerCorner))
            .then(bgModifier)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(outerCorner))
            .padding(4.dp)
    ) {
        // Mini search/address bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(9.dp)
                .clip(RoundedCornerShape(barCorner))
                .background(if (isAmoled) Color(0xFF0B0B0D) else palette.searchBarBg)
                .border(0.6.dp, palette.searchBarBorder, RoundedCornerShape(barCorner))
                .padding(horizontal = 3.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(palette.primary)
            )
        }

        // Mini speed-dial tile trio
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val tileCorner = if (tier == UiDesignTier.LITE) 2.dp else if (tier == UiDesignTier.HIGH) 5.dp else 3.dp
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(RoundedCornerShape(tileCorner))
                    .background(palette.primary.copy(alpha = if (isDark) 0.45f else 0.35f))
            )
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(RoundedCornerShape(tileCorner))
                    .background(palette.secondary.copy(alpha = if (isDark) 0.45f else 0.35f))
            )
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(RoundedCornerShape(tileCorner))
                    .background(palette.cardBg)
                    .border(0.6.dp, palette.cardBorder, RoundedCornerShape(tileCorner))
            )
        }

        // Mini bottom toolbar (docked rounded classic vs floating pill)
        val miniToolbarShape = when {
            floatingBar -> RoundedCornerShape(999.dp)
            tier == UiDesignTier.LITE -> RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)
            tier == UiDesignTier.LITE_BALANCE -> RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)
            else -> RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp)
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(if (floatingBar) 0.86f else 1f)
                .height(if (floatingBar) 6.dp else 5.dp)
                .clip(miniToolbarShape)
                .background(if (isAmoled) Color(0xFF121215) else palette.toolbarBg)
                .border(0.5.dp, palette.toolbarBorder, miniToolbarShape)
        )
    }
}

