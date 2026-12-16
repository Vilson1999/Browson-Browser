package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LayersClear
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import com.example.ui.components.BouncyIconButton
import com.example.ui.components.BouncyOutlinedButton
import com.example.ui.components.BouncyTextButton
import com.example.ui.components.SettingsIconToggleRow
import com.example.ui.components.SettingsOptionCard
import com.example.ui.theme.LocalAppTheme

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
    onTogglePageMediaSniffing: (Boolean) -> Unit,
    onToggleDetectHlsStreams: (Boolean) -> Unit,
    onToggleDetectAudioMedia: (Boolean) -> Unit,
    onToggleBackgroundMediaPlayback: (Boolean) -> Unit,
    onAddWishlistSite: (String) -> Result<String> = { Result.failure(IllegalStateException()) },
    onRemoveWishlistSite: (String) -> Unit = {},
    onClearWishlist: () -> Unit = {},
    onAddBlacklistSite: (String) -> Result<String> = { Result.failure(IllegalStateException()) },
    onRemoveBlacklistSite: (String) -> Unit = {},
    onClearBlacklist: () -> Unit = {}
) {
    item {
        SettingsOptionCard(
            title = "Media Detection",
            subtitle = "Choose which media types appear in Media Grabber",
            icon = Icons.Filled.VideoLibrary,
            iconTint = Color(0xFF7C3AED),
            modifier = Modifier.testTag("settings_media_videos_content")
        ) {
            SettingsIconToggleRow(
                title = "Page Media Detection",
                subtitle = "Automatically detect videos and playable media on webpages",
                icon = Icons.Filled.VideoLibrary,
                iconTint = Color(0xFF7C3AED),
                checked = uiState.pageMediaSniffingEnabled,
                onCheckedChange = onTogglePageMediaSniffing,
                modifier = Modifier.testTag("settings_toggle_page_media_sniffing")
            )
            HorizontalDivider(color = LocalAppTheme.current.cardBorder, thickness = 1.dp)
            SettingsIconToggleRow(
                title = "Detect HLS & DASH Streams",
                subtitle = "Include .m3u8 and .mpd adaptive streams in Media Grabber",
                icon = Icons.Filled.LiveTv,
                iconTint = Color(0xFFEA580C),
                checked = uiState.detectHlsStreamsEnabled,
                onCheckedChange = {
                    if (uiState.pageMediaSniffingEnabled) onToggleDetectHlsStreams(it)
                },
                modifier = Modifier
                    .alpha(if (uiState.pageMediaSniffingEnabled) 1f else 0.5f)
                    .testTag("settings_toggle_detect_hls_streams")
            )
            HorizontalDivider(color = LocalAppTheme.current.cardBorder, thickness = 1.dp)
            SettingsIconToggleRow(
                title = "Detect Audio Files",
                subtitle = "Include .mp3, .m4a, .ogg and other audio files in Media Grabber",
                icon = Icons.Filled.AudioFile,
                iconTint = Color(0xFF0891B2),
                checked = uiState.detectAudioMediaEnabled,
                onCheckedChange = {
                    if (uiState.pageMediaSniffingEnabled) onToggleDetectAudioMedia(it)
                },
                modifier = Modifier
                    .alpha(if (uiState.pageMediaSniffingEnabled) 1f else 0.5f)
                    .testTag("settings_toggle_detect_audio_media")
            )
        }
    }

    item {
        val currentSiteHost = if (uiState.isViewingWeb && uiState.currentUrl.isNotBlank()) {
            com.example.webview.PageMediaSniffer.normalizeSiteDomain(uiState.currentUrl)
        } else ""

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MediaGrabberSiteFolderCard(
                folderTitle = "Wish list",
                folderSubtitle = "Auto-scan website media when opening Wish-list sites",
                emptyText = "No Wish-list websites added yet.",
                inputPlaceholder = "Website (e.g. youtube.com)",
                addButtonLabel = "Add to Wish list",
                clearButtonLabel = "Clear Wish list",
                sites = uiState.mediaGrabberWishlist,
                currentSiteHost = currentSiteHost,
                accentColor = Color(0xFF10B981),
                badgeIcon = Icons.Filled.Star,
                testTagPrefix = "media_grabber_wishlist",
                onAddSite = { site ->
                    onAddWishlistSite(site).onSuccess { added ->
                        AppNotificationBus.show("Added $added to Wish list")
                    }.onFailure { err ->
                        AppNotificationBus.show(err.message ?: "Enter a valid website", isError = true)
                    }
                },
                onRemoveSite = { domain ->
                    onRemoveWishlistSite(domain)
                    AppNotificationBus.show("Removed $domain from Wish list")
                },
                onClearAll = {
                    onClearWishlist()
                    AppNotificationBus.show("Cleared Wish list folder")
                }
            )

            MediaGrabberSiteFolderCard(
                folderTitle = "Black list",
                folderSubtitle = "Media Grabber does not run on Black-list sites",
                emptyText = "No Black-list websites added yet.",
                inputPlaceholder = "Website (e.g. example.com)",
                addButtonLabel = "Add to Black list",
                clearButtonLabel = "Clear Black list",
                sites = uiState.mediaGrabberBlacklist,
                currentSiteHost = currentSiteHost,
                accentColor = Color(0xFFEF4444),
                badgeIcon = Icons.Filled.Block,
                testTagPrefix = "media_grabber_blacklist",
                onAddSite = { site ->
                    onAddBlacklistSite(site).onSuccess { added ->
                        AppNotificationBus.show("Added $added to Black list")
                    }.onFailure { err ->
                        AppNotificationBus.show(err.message ?: "Enter a valid website", isError = true)
                    }
                },
                onRemoveSite = { domain ->
                    onRemoveBlacklistSite(domain)
                    AppNotificationBus.show("Removed $domain from Black list")
                },
                onClearAll = {
                    onClearBlacklist()
                    AppNotificationBus.show("Cleared Black list folder")
                }
            )
        }
    }

    item {
        SettingsOptionCard(
            title = "Playback",
            subtitle = "Background audio & video behavior",
            icon = Icons.Filled.PlayCircle,
            iconTint = Color(0xFF10B981)
        ) {
            SettingsIconToggleRow(
                title = "Background Media Playback",
                subtitle = "Keep video and audio playing with notification controls when leaving the app",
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
            title = "How to access Media Grabber",
            icon = Icons.Filled.Info,
            iconTint = LocalAppTheme.current.primary
        ) {
            Text(
                text = "While watching a video or browsing any webpage, open the address bar 3-dot menu and tap Media Grabber to inspect, copy, open, or download detected streams.",
                fontSize = 11.sp,
                color = LocalAppTheme.current.onSurfaceVariant,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun MediaGrabberSiteFolderCard(
    folderTitle: String,
    folderSubtitle: String,
    emptyText: String,
    inputPlaceholder: String,
    addButtonLabel: String,
    clearButtonLabel: String,
    sites: List<String>,
    currentSiteHost: String,
    accentColor: Color,
    badgeIcon: androidx.compose.ui.graphics.vector.ImageVector,
    testTagPrefix: String,
    onAddSite: (String) -> Result<String>,
    onRemoveSite: (String) -> Unit,
    onClearAll: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    var expanded by remember { mutableStateOf(false) }
    var siteInput by remember { mutableStateOf("") }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = appTheme.cardBg,
        border = BorderStroke(1.dp, appTheme.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_folder_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("${testTagPrefix}_folder_header"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accentColor.copy(alpha = 0.14f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Filled.FolderOpen else Icons.Filled.Folder,
                        contentDescription = folderTitle,
                        tint = accentColor,
                        modifier = Modifier.padding(9.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = folderTitle,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = appTheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = accentColor.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "${sites.size} site${if (sites.size == 1) "" else "s"}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = accentColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = folderSubtitle,
                        fontSize = 11.sp,
                        color = appTheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse $folderTitle" else "Expand $folderTitle",
                    tint = appTheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = appTheme.cardBorder, thickness = 1.dp)

                    OutlinedTextField(
                        value = siteInput,
                        onValueChange = { siteInput = it },
                        label = { Text(inputPlaceholder, fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("${testTagPrefix}_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BouncyButton(
                            onClick = {
                                if (onAddSite(siteInput).isSuccess) {
                                    siteInput = ""
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("${testTagPrefix}_add_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(addButtonLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (sites.isEmpty()) {
                        Text(
                            text = emptyText,
                            fontSize = 12.sp,
                            color = appTheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(vertical = 4.dp)
                                .testTag("${testTagPrefix}_empty_text")
                        )
                    } else {
                        sites.forEachIndexed { idx, domain ->
                            if (idx > 0) {
                                HorizontalDivider(color = appTheme.cardBorder, thickness = 1.dp)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                                    .testTag("${testTagPrefix}_item_$domain"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Public,
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = domain,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = appTheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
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

                        BouncyTextButton(
                            onClick = onClearAll,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("${testTagPrefix}_clear_btn")
                        ) {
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
    }
}
