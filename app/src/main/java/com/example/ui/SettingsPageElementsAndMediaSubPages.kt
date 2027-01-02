package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LayersClear
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.blocker.ElementZapper
import com.example.data.SiteRule
import com.example.data.SiteSettingsStore
import com.example.ui.components.AppNotificationBus
import com.example.ui.components.BouncyButton
import com.example.ui.components.BouncyDropdownMenuItem
import com.example.ui.components.BouncyIconButton
import com.example.ui.components.BouncyOutlinedButton
import com.example.ui.components.BouncyTextButton
import com.example.ui.components.BrowsonDropdownMenu
import com.example.ui.components.MediaGrabberSiteFolderRow
import com.example.ui.components.SettingsIconToggleRow
import com.example.ui.components.SettingsOptionCard
import com.example.ui.theme.LocalAppTheme
import com.example.webview.PageMediaSniffer

internal fun LazyListScope.settingsPageElementsSubPage(
    uiState: BrowserUiState,
    onUpdateSiteRule: (String, (SiteRule) -> SiteRule) -> Unit
) {
    item {
        PageElementsSettingsContent(
            siteRulesVersion = uiState.siteRulesVersion,
            onUpdateSiteRule = onUpdateSiteRule
        )
    }
}

@Composable
private fun PageElementsSettingsContent(
    siteRulesVersion: Int,
    onUpdateSiteRule: (String, (SiteRule) -> SiteRule) -> Unit
) {
    val appTheme = LocalAppTheme.current
    val rulesWithHidden = remember(siteRulesVersion) {
        SiteSettingsStore.getAllRules().filter { it.hiddenSelectors.isNotEmpty() }
    }
    val totalHiddenCount = remember(rulesWithHidden) {
        rulesWithHidden.sumOf { it.hiddenSelectors.size }
    }

    var domainInput by remember { mutableStateOf("") }
    var selectorInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_page_elements_content"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SettingsOptionCard(
            title = "Hidden Page Elements",
            subtitle = if (totalHiddenCount == 0) {
                "No hidden elements saved yet"
            } else {
                "$totalHiddenCount rule${if (totalHiddenCount == 1) "" else "s"} across ${rulesWithHidden.size} site${if (rulesWithHidden.size == 1) "" else "s"}"
            },
            icon = Icons.Filled.LayersClear,
            iconTint = Color(0xFFE11D48)
        ) {
            Text(
                text = "Tip: While browsing any site, open the address bar 3-dot menu and choose Hide Element to tap and hide annoying banners or widgets visually.",
                fontSize = 11.sp,
                color = appTheme.onSurfaceVariant,
                lineHeight = 16.sp
            )
            if (totalHiddenCount > 0) {
                Spacer(modifier = Modifier.height(8.dp))
                BouncyTextButton(
                    onClick = {
                        rulesWithHidden.forEach { rule ->
                            onUpdateSiteRule(rule.domain) { it.copy(hiddenSelectors = emptyList()) }
                        }
                        AppNotificationBus.show("Cleared all hidden elements")
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("page_elements_clear_all_btn")
                ) {
                    Text(
                        text = "Clear All Hidden Elements",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFDC2626)
                    )
                }
            }
        }

        SettingsOptionCard(
            title = "Add Hidden Element Rule",
            subtitle = "Hide matching CSS selector on a site",
            icon = Icons.Filled.Add,
            iconTint = appTheme.primary
        ) {
            OutlinedTextField(
                value = domainInput,
                onValueChange = { domainInput = it },
                label = { Text("Site domain (e.g. example.com)", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("page_elements_domain_input")
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = selectorInput,
                onValueChange = { selectorInput = it },
                label = { Text("CSS selector (e.g. .banner, #popup)", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("page_elements_selector_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            BouncyButton(
                onClick = {
                    val host = SiteSettingsStore.normalizeHost(domainInput.trim())
                    val selector = ElementZapper.sanitizeSelector(selectorInput.trim())
                    if (host.isBlank()) {
                        AppNotificationBus.show("Enter a valid site domain", isError = true)
                    } else if (selector.isNullOrBlank()) {
                        AppNotificationBus.show("Enter a valid CSS selector", isError = true)
                    } else {
                        onUpdateSiteRule(host) { rule ->
                            val updated = (rule.hiddenSelectors.filterNot { it == selector } + selector).takeLast(64)
                            rule.copy(hiddenSelectors = updated)
                        }
                        selectorInput = ""
                        AppNotificationBus.show("Hidden element rule added for $host")
                    }
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = appTheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("page_elements_add_rule_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add Hide Rule", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        if (rulesWithHidden.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = appTheme.cardBg,
                border = BorderStroke(1.dp, appTheme.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.VisibilityOff,
                        contentDescription = null,
                        tint = appTheme.onSurfaceVariant,
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = "No sites have hidden elements",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = appTheme.onSurface
                    )
                    Text(
                        text = "Use Hide Element on any webpage or add a CSS rule above.",
                        fontSize = 11.sp,
                        color = appTheme.onSurfaceVariant
                    )
                }
            }
        } else {
            rulesWithHidden.forEach { rule ->
                SettingsOptionCard(
                    title = rule.domain,
                    subtitle = "${rule.hiddenSelectors.size} hidden element${if (rule.hiddenSelectors.size == 1) "" else "s"}",
                    icon = Icons.Filled.VisibilityOff,
                    iconTint = appTheme.primary
                ) {
                    BouncyOutlinedButton(
                        onClick = {
                            onUpdateSiteRule(rule.domain) { it.copy(hiddenSelectors = emptyList()) }
                            AppNotificationBus.show("Cleared hidden elements for ${rule.domain}")
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("page_elements_clear_site_${rule.domain}")
                    ) {
                        Text("Restore All for ${rule.domain}", fontSize = 12.sp)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    rule.hiddenSelectors.forEachIndexed { idx, selector ->
                        if (idx > 0) {
                            HorizontalDivider(color = appTheme.cardBorder, thickness = 1.dp)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = selector,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = appTheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )
                            BouncyIconButton(
                                onClick = {
                                    onUpdateSiteRule(rule.domain) { current ->
                                        current.copy(hiddenSelectors = current.hiddenSelectors.filterNot { it == selector })
                                    }
                                    AppNotificationBus.show("Restored element on ${rule.domain}")
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Restore hidden element",
                                    tint = Color(0xFFDC2626),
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

internal fun LazyListScope.settingsMediaVideosSubPage(
    uiState: BrowserUiState,
    onToggleMediaGrabberEnabled: (Boolean) -> Unit = {},
    onTogglePageMediaSniffing: (Boolean) -> Unit,
    onToggleDetectHlsStreams: (Boolean) -> Unit,
    onToggleDetectAudioMedia: (Boolean) -> Unit,
    onToggleBackgroundMediaPlayback: (Boolean) -> Unit,
    onToggleMediaFilter: (Boolean) -> Unit = {},
    onMediaFilterMinDurationChange: (Int) -> Unit = {},
    onMediaFilterMinSizeChange: (Long) -> Unit = {},
    onMediaFilterMaxQualityChange: (Int) -> Unit = {},
    onOpenFolderPage: (SettingsMenuPage) -> Unit = {}
) {
    val grabberMasterEnabled = uiState.mediaGrabberEnabled
    item {
        val appTheme = LocalAppTheme.current
        SettingsOptionCard(
            title = "Disable Media Grabber",
            subtitle = if (grabberMasterEnabled) {
                "Media detection, remuxer, and HLS/DASH/M3U8 downloader are active"
            } else {
                "Media detection, remuxer, and HLS/DASH/M3U8 downloader are completely turned off"
            },
            icon = Icons.Filled.VideoLibrary,
            iconTint = if (grabberMasterEnabled) Color(0xFF7C3AED) else Color(0xFFDC2626),
            trailingContent = {
                Switch(
                    checked = !grabberMasterEnabled,
                    onCheckedChange = { disabled -> onToggleMediaGrabberEnabled(!disabled) },
                    modifier = Modifier.testTag("settings_toggle_disable_media_grabber")
                )
            },
            modifier = Modifier.testTag("settings_disable_media_grabber_card")
        ) {}
    }

    item {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_media_grabber_folders_top"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MediaGrabberSiteFolderRow(
                folderTitle = "Wish list",
                folderSubtitle = "Auto-scan website media when opening Wish-list sites",
                siteCount = uiState.mediaGrabberWishlist.size,
                accentColor = Color(0xFF10B981),
                testTag = "media_grabber_wishlist_folder_card",
                onClick = { if (grabberMasterEnabled) onOpenFolderPage(SettingsMenuPage.MEDIA_GRABBER_WISHLIST) }
            )

            MediaGrabberSiteFolderRow(
                folderTitle = "Blocklist",
                folderSubtitle = "Media Grabber stays disabled on Blocklist sites",
                siteCount = uiState.mediaGrabberBlacklist.size,
                accentColor = Color(0xFFEF4444),
                testTag = "media_grabber_blacklist_folder_card",
                onClick = { if (grabberMasterEnabled) onOpenFolderPage(SettingsMenuPage.MEDIA_GRABBER_BLACKLIST) }
            )
        }
    }

    item {
        val mediaGrabberEnabled = grabberMasterEnabled && uiState.pageMediaSniffingEnabled
        val appTheme = LocalAppTheme.current
        SettingsOptionCard(
            title = "Auto-Scan Media",
            subtitle = if (grabberMasterEnabled) {
                "Turn on to auto-scan, or run Media Grabber manually anytime"
            } else {
                "Disabled while Media Grabber is turned off"
            },
            icon = Icons.Filled.VideoLibrary,
            iconTint = Color(0xFF7C3AED),
            trailingContent = {
                Switch(
                    checked = mediaGrabberEnabled,
                    onCheckedChange = onTogglePageMediaSniffing,
                    enabled = grabberMasterEnabled,
                    colors = if (appTheme.isMaterialDesignUi) {
                        SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary,
                            uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                    } else {
                        SwitchDefaults.colors()
                    },
                    modifier = Modifier.testTag("settings_toggle_page_media_sniffing")
                )
            },
            modifier = Modifier.testTag("settings_media_videos_content")
        ) {
            SettingsIconToggleRow(
                title = "Detect HLS & DASH Streams",
                subtitle = "Detect & convert .m3u8/.mpd streams. Off = normal downloads are never intercepted",
                icon = Icons.Filled.LiveTv,
                iconTint = Color(0xFFEA580C),
                checked = uiState.detectHlsStreamsEnabled,
                onCheckedChange = onToggleDetectHlsStreams,
                enabled = grabberMasterEnabled,
                modifier = Modifier.testTag("settings_toggle_detect_hls_streams")
            )
            HorizontalDivider(color = appTheme.cardBorder, thickness = 1.dp)
            SettingsIconToggleRow(
                title = "Detect Audio Files",
                subtitle = "Include .mp3, .m4a, .ogg and other audio files in Media Grabber",
                icon = Icons.Filled.AudioFile,
                iconTint = Color(0xFF0891B2),
                checked = uiState.detectAudioMediaEnabled,
                onCheckedChange = onToggleDetectAudioMedia,
                enabled = mediaGrabberEnabled,
                modifier = Modifier.testTag("settings_toggle_detect_audio_media")
            )
        }
    }

    item {
        MediaFilterSettingsCard(
            enabled = grabberMasterEnabled && uiState.mediaFilterEnabled,
            switchEnabled = grabberMasterEnabled,
            minDurationSeconds = uiState.mediaFilterMinDurationSec,
            minSizeBytes = uiState.mediaFilterMinSizeBytes,
            maxQualityHeight = uiState.mediaFilterMaxQualityP,
            onToggleEnabled = onToggleMediaFilter,
            onSelectMinDuration = onMediaFilterMinDurationChange,
            onSelectMinSize = onMediaFilterMinSizeChange,
            onSelectMaxQuality = onMediaFilterMaxQualityChange
        )
    }

    item {
        val appTheme = LocalAppTheme.current
        SettingsOptionCard(
            title = "YouTube Playback & Layout",
            icon = Icons.Filled.PlayCircle,
            iconTint = Color(0xFFEF4444)
        ) {
            SettingsIconToggleRow(
                title = "Background Media Playback",
                subtitle = "Keep video and audio playing when switching tabs or closing the app directly, with notification controls",
                icon = Icons.Filled.PlayCircle,
                iconTint = Color(0xFF10B981),
                checked = uiState.backgroundMediaPlaybackEnabled,
                onCheckedChange = onToggleBackgroundMediaPlayback,
                modifier = Modifier.testTag("settings_toggle_background_media_playback")
            )
        }
    }

    item {
        SettingsOptionCard(
            title = "How to access Scan Media",
            icon = Icons.Filled.Info,
            iconTint = LocalAppTheme.current.primary
        ) {
            Text(
                text = "While watching a video or browsing any webpage, open the address bar 3-dot menu and tap Scan Media to inspect, open, or download detected streams.",
                fontSize = 11.sp,
                color = LocalAppTheme.current.onSurfaceVariant,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun MediaFilterSettingsCard(
    enabled: Boolean,
    switchEnabled: Boolean = true,
    minDurationSeconds: Int,
    minSizeBytes: Long,
    maxQualityHeight: Int,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectMinDuration: (Int) -> Unit,
    onSelectMinSize: (Long) -> Unit,
    onSelectMaxQuality: (Int) -> Unit
) {
    val appTheme = LocalAppTheme.current
    val resolvedDuration = PageMediaSniffer.sanitizeMediaFilterMinDurationSec(minDurationSeconds)
    val resolvedSize = PageMediaSniffer.sanitizeMediaFilterMinSizeBytes(minSizeBytes)
    val resolvedQuality = PageMediaSniffer.sanitizeMediaFilterMaxQualityP(maxQualityHeight)

    SettingsOptionCard(
        title = "Media Filter",
        subtitle = "Hide media outside selected time, size, and quality limits",
        icon = Icons.Filled.FilterList,
        iconTint = Color(0xFF0EA5E9),
        trailingContent = {
            Switch(
                checked = enabled,
                onCheckedChange = onToggleEnabled,
                enabled = switchEnabled,
                colors = if (appTheme.isMaterialDesignUi) {
                    SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                        uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                        uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                } else {
                    SwitchDefaults.colors()
                },
                modifier = Modifier.testTag("settings_toggle_media_filter")
            )
        },
        modifier = Modifier.testTag("settings_media_filter_card")
    ) {
        MediaFilterDropdownRow(
            title = "Time filter",
            subtitle = "Exclude media shorter than selected duration",
            icon = Icons.Filled.Schedule,
            iconTint = Color(0xFF10B981),
            enabled = enabled,
            selectedLabel = PageMediaSniffer.formatTimeFilterLabel(resolvedDuration),
            buttonContentDescription = "Select minimum media duration filter",
            buttonTestTag = "settings_media_filter_time_btn",
            options = PageMediaSniffer.TIME_FILTER_OPTIONS_SECONDS,
            selectedValue = resolvedDuration,
            optionLabel = { PageMediaSniffer.formatTimeFilterLabel(it) },
            optionTestTag = { "settings_media_filter_time_$it" },
            onSelect = onSelectMinDuration
        )
        HorizontalDivider(color = appTheme.cardBorder, thickness = 1.dp)
        MediaFilterDropdownRow(
            title = "Size filter",
            subtitle = "Exclude media smaller than selected size",
            icon = Icons.Filled.Storage,
            iconTint = Color(0xFFF59E0B),
            enabled = enabled,
            selectedLabel = PageMediaSniffer.formatSizeFilterLabel(resolvedSize),
            buttonContentDescription = "Select minimum media size filter",
            buttonTestTag = "settings_media_filter_size_btn",
            options = PageMediaSniffer.SIZE_FILTER_OPTIONS_BYTES,
            selectedValue = resolvedSize,
            optionLabel = { PageMediaSniffer.formatSizeFilterLabel(it) },
            optionTestTag = { "settings_media_filter_size_$it" },
            onSelect = onSelectMinSize
        )
        HorizontalDivider(color = appTheme.cardBorder, thickness = 1.dp)
        MediaFilterDropdownRow(
            title = "Quality limit",
            subtitle = "Exclude media above selected quality",
            icon = Icons.Filled.HighQuality,
            iconTint = Color(0xFF6366F1),
            enabled = enabled,
            selectedLabel = PageMediaSniffer.formatQualityLimitLabel(resolvedQuality),
            buttonContentDescription = "Select maximum media quality limit",
            buttonTestTag = "settings_media_filter_quality_btn",
            options = PageMediaSniffer.QUALITY_LIMIT_OPTIONS,
            selectedValue = resolvedQuality,
            optionLabel = { PageMediaSniffer.formatQualityLimitLabel(it) },
            optionTestTag = { "settings_media_filter_quality_$it" },
            onSelect = onSelectMaxQuality
        )
    }
}

@Composable
private fun <T> MediaFilterDropdownRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color,
    enabled: Boolean,
    selectedLabel: String,
    buttonContentDescription: String,
    buttonTestTag: String,
    options: List<T>,
    selectedValue: T,
    optionLabel: (T) -> String,
    optionTestTag: (T) -> String,
    onSelect: (T) -> Unit
) {
    val appTheme = LocalAppTheme.current
    var expanded by remember { mutableStateOf(false) }
    val rowAlpha = if (enabled) 1f else 0.55f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .alpha(rowAlpha),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) iconTint else appTheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = if (enabled) appTheme.onSurface else appTheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = appTheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box {
            BouncyOutlinedButton(
                onClick = { expanded = true },
                enabled = enabled,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(buttonTestTag)
            ) {
                Text(
                    text = selectedLabel,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (enabled) appTheme.onSurface else appTheme.onSurfaceVariant,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = buttonContentDescription,
                    tint = if (enabled) appTheme.primary else appTheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            BrowsonDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                options.forEach { option ->
                    val isSelected = option == selectedValue
                    BouncyDropdownMenuItem(
                        text = {
                            Text(
                                text = optionLabel(option),
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) appTheme.primary else appTheme.onSurface
                            )
                        },
                        onClick = {
                            expanded = false
                            onSelect(option)
                        },
                        trailingIcon = if (isSelected) {
                            {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Selected",
                                    tint = appTheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else null,
                        modifier = Modifier.testTag(optionTestTag(option))
                    )
                }
            }
        }
    }
}

internal fun LazyListScope.settingsMediaGrabberSiteListSubPage(
    uiState: BrowserUiState,
    folderTitle: String,
    folderSubtitle: String,
    emptyTitle: String,
    emptyHint: String,
    clearButtonLabel: String,
    sites: List<String>,
    accentColor: Color,
    badgeIcon: ImageVector,
    testTagPrefix: String,
    onAddSite: (String) -> Result<String>,
    onRemoveSite: (String) -> Unit,
    onClearAll: () -> Unit
) {
    val currentSiteHost = if (uiState.isViewingWeb && uiState.currentUrl.isNotBlank()) {
        PageMediaSniffer.normalizeSiteDomain(uiState.currentUrl)
    } else ""

    item {
        val appTheme = LocalAppTheme.current
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = appTheme.cardBg,
            border = BorderStroke(1.dp, appTheme.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("${testTagPrefix}_page_header")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = accentColor.copy(alpha = 0.14f),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FolderOpen,
                            contentDescription = folderTitle,
                            tint = accentColor,
                            modifier = Modifier.padding(9.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = folderTitle,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = appTheme.onSurface
                        )
                        Text(
                            text = folderSubtitle,
                            fontSize = 12.sp,
                            color = appTheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accentColor.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = "${sites.size} site${if (sites.size == 1) "" else "s"}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                if (currentSiteHost.isNotBlank() && currentSiteHost !in sites) {
                    BouncyOutlinedButton(
                        onClick = { onAddSite(currentSiteHost) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("${testTagPrefix}_add_current_btn")
                    ) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Add current site ($currentSiteHost)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (sites.isNotEmpty()) {
                    BouncyOutlinedButton(
                        onClick = onClearAll,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("${testTagPrefix}_clear_all_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteSweep,
                            contentDescription = null,
                            tint = Color(0xFFDC2626),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = clearButtonLabel,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFDC2626)
                        )
                    }
                }
            }
        }
    }

    if (sites.isEmpty()) {
        item {
            val appTheme = LocalAppTheme.current
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = appTheme.cardBg,
                border = BorderStroke(1.dp, appTheme.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = accentColor.copy(alpha = 0.12f),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = badgeIcon,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Text(
                        text = emptyTitle,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = appTheme.onSurface,
                        modifier = Modifier.testTag("${testTagPrefix}_empty_text")
                    )
                    Text(
                        text = emptyHint,
                        fontSize = 12.sp,
                        color = appTheme.onSurfaceVariant
                    )
                }
            }
        }
    } else {
        items(sites, key = { it }) { domain ->
            val appTheme = LocalAppTheme.current
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = appTheme.cardBg,
                border = BorderStroke(1.dp, appTheme.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_item_$domain")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accentColor.copy(alpha = 0.12f),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Public,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = domain,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = appTheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    BouncyIconButton(
                        onClick = { onRemoveSite(domain) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("${testTagPrefix}_remove_$domain")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Remove $domain",
                            tint = Color(0xFFDC2626),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    item { Spacer(modifier = Modifier.height(84.dp)) }
}
