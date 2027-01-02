package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LayersClear
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SiteRule
import com.example.data.SiteSettingsStore
import com.example.ui.theme.LocalAppTheme

private enum class SiteSettingsFilter(val label: String, val tag: String) {
    ALL("All", "site_filter_all"),
    CUSTOMIZED("Customized", "site_filter_customized"),
    PERMISSIONS("Permissions", "site_filter_permissions")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PerSiteSettingsStorageCard(
    visitedDomains: List<String>,
    siteRulesVersion: Int,
    globalAdBlockEnabled: Boolean,
    globalJavaScriptEnabled: Boolean,
    globalDesktopMode: Boolean,
    globalWebZoomPercent: Int,
    onUpdateSiteRule: (String, (SiteRule) -> SiteRule) -> Unit,
    onResetSiteRule: (String) -> Unit,
    onClearSiteDataForDomain: (String) -> Unit,
    onClearAllSiteData: () -> Unit,
    onClearCookiesForDomain: (String) -> Unit = onClearSiteDataForDomain,
    onClearStorageForDomain: (String) -> Unit = onClearSiteDataForDomain,
    onResetSitePermissionsForDomain: (String) -> Unit = onResetSiteRule
) {
    val appTheme = LocalAppTheme.current
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(SiteSettingsFilter.ALL) }
    var expandedDomain by remember { mutableStateOf<String?>(null) }

    val rulesByDomain = remember(siteRulesVersion) {
        SiteSettingsStore.getAllRules().associateBy { it.domain }
    }
    val allDomains = remember(visitedDomains, rulesByDomain) {
        (visitedDomains + rulesByDomain.keys).distinct()
    }
    val filteredDomains = remember(allDomains, rulesByDomain, searchQuery, activeFilter) {
        val q = searchQuery.trim().lowercase()
        allDomains.filter { domain ->
            val rule = rulesByDomain[domain]
            val matchesQuery = q.isBlank() || domain.contains(q)
            val matchesFilter = when (activeFilter) {
                SiteSettingsFilter.ALL -> true
                SiteSettingsFilter.CUSTOMIZED -> rule?.hasAnyOverride() == true
                SiteSettingsFilter.PERMISSIONS -> rule != null && (
                    rule.cameraAllowed != null ||
                        rule.micAllowed != null ||
                        rule.locationAllowed != null ||
                        rule.cookiesAllowed != null ||
                        rule.thirdPartyCookiesAllowed != null ||
                        rule.popupsAllowed != null ||
                        rule.autoplayAllowed != null ||
                        rule.protectedMediaAllowed != null ||
                        rule.allowHttpFallback != null
                    )
            }
            matchesQuery && matchesFilter
        }
    }

    SettingsOptionCard(
        title = "Per-Site Settings & Storage",
        icon = Icons.Filled.Storage,
        iconTint = Color(0xFFF59E0B)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Saved only for bookmarked and speed dial sites. Other visited sites are cleared with Smart Clean.",
                fontSize = 12.sp,
                color = appTheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (allDomains.isNotEmpty()) {
                Spacer(modifier = Modifier.width(8.dp))
                BouncyTextButton(
                    onClick = {
                        onClearAllSiteData()
                        AppNotificationBus.show("Cleared cookies & storage for all sites")
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("clear_all_site_storage_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteSweep,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Clear All", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                }
            }
        }

        if (allDomains.isEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "No site storage recorded yet.",
                fontSize = 12.sp,
                color = appTheme.onSurfaceVariant,
                modifier = Modifier.testTag("site_storage_empty_text")
            )
        } else {
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                placeholder = { Text("Search domains...", fontSize = 13.sp) },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = "Search sites", modifier = Modifier.size(18.dp))
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        BouncyIconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.Clear, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                        }
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("site_settings_search_input")
            )

            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SiteSettingsFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = activeFilter == filter,
                        onClick = { activeFilter = filter },
                        label = { Text(filter.label, fontSize = 12.sp) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(filter.tag)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            if (filteredDomains.isEmpty()) {
                Text(
                    text = "No matching sites found.",
                    fontSize = 12.sp,
                    color = appTheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(vertical = 8.dp)
                        .testTag("site_settings_no_match_text")
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    filteredDomains.forEachIndexed { idx, domain ->
                        if (idx > 0) HorizontalDivider(color = appTheme.cardBorder)
                        val rule = rulesByDomain[domain]
                        val isExpanded = expandedDomain == domain
                        val badges = remember(rule) { buildRuleSummaryBadges(rule) }

                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .bouncyClickable(pressedScale = 0.98f) {
                                        expandedDomain = if (isExpanded) null else domain
                                    }
                                    .padding(vertical = 6.dp, horizontal = 4.dp)
                                    .testTag("site_row_$domain"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = domain,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = appTheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (badges.isEmpty()) {
                                            "Default rules • Storage saved"
                                        } else {
                                            badges.joinToString(" • ")
                                        },
                                        fontSize = 11.sp,
                                        color = if (badges.isEmpty()) appTheme.onSurfaceVariant else appTheme.primary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BouncyTextButton(
                                    onClick = {
                                        onClearSiteDataForDomain(domain)
                                        AppNotificationBus.show("Cleared storage for $domain")
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("clear_site_storage_$domain")
                                ) {
                                    Text("Clear", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                                }
                                Icon(
                                    imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                    contentDescription = if (isExpanded) "Collapse $domain settings" else "Expand $domain settings",
                                    tint = appTheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            AnimatedVisibility(
                                visible = isExpanded,
                                enter = appTheme.panelEnterTransition(160),
                                exit = appTheme.panelExitTransition(120)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = appTheme.surfaceVariant.copy(alpha = 0.4f),
                                    border = BorderStroke(1.dp, appTheme.cardBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp, bottom = 4.dp)
                                        .testTag("site_expanded_panel_$domain")
                                ) {
                                    val siteAdBlock = rule?.adBlockEnabled ?: globalAdBlockEnabled
                                    val siteJs = rule?.javaScriptEnabled ?: globalJavaScriptEnabled
                                    val siteDesktop = rule?.desktopMode ?: globalDesktopMode
                                    val siteZoom = rule?.zoomPercent ?: globalWebZoomPercent
                                    val hiddenCount = rule?.hiddenSelectors?.size ?: 0

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        SiteSettingToggleLine(
                                            icon = Icons.Filled.Shield,
                                            label = "Shields on $domain",
                                            checked = siteAdBlock,
                                            testTag = "site_settings_adblock_$domain",
                                            onCheckedChange = { enabled ->
                                                onUpdateSiteRule(domain) { it.copy(adBlockEnabled = enabled) }
                                            }
                                        )
                                        SiteSettingToggleLine(
                                            icon = Icons.Filled.Code,
                                            label = "JavaScript",
                                            checked = siteJs,
                                            testTag = "site_settings_js_$domain",
                                            onCheckedChange = { enabled ->
                                                onUpdateSiteRule(domain) { it.copy(javaScriptEnabled = enabled) }
                                            }
                                        )
                                        SiteSettingToggleLine(
                                            icon = Icons.Filled.DesktopWindows,
                                            label = "Desktop mode",
                                            checked = siteDesktop,
                                            testTag = "site_settings_desktop_$domain",
                                            onCheckedChange = { enabled ->
                                                onUpdateSiteRule(domain) { it.copy(desktopMode = enabled) }
                                            }
                                        )

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.ZoomIn,
                                                    contentDescription = null,
                                                    tint = appTheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = "Page zoom ($siteZoom%)",
                                                    fontSize = 13.sp,
                                                    color = appTheme.onSurface
                                                )
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                BouncyIconButton(
                                                    onClick = {
                                                        val next = (siteZoom - 10).coerceAtLeast(70)
                                                        onUpdateSiteRule(domain) { it.copy(zoomPercent = next) }
                                                    },
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .testTag("site_settings_zoom_dec_$domain")
                                                ) {
                                                    Icon(Icons.Filled.ZoomOut, contentDescription = "Decrease zoom for $domain")
                                                }
                                                BouncyIconButton(
                                                    onClick = {
                                                        val next = (siteZoom + 10).coerceAtMost(150)
                                                        onUpdateSiteRule(domain) { it.copy(zoomPercent = next) }
                                                    },
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .testTag("site_settings_zoom_inc_$domain")
                                                ) {
                                                    Icon(Icons.Filled.ZoomIn, contentDescription = "Increase zoom for $domain")
                                                }
                                            }
                                        }

                                        HorizontalDivider(color = appTheme.cardBorder)
                                        Text(
                                            text = "Permissions",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = appTheme.onSurfaceVariant
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            SitePermissionCycleChip(
                                                icon = Icons.Filled.CameraAlt,
                                                label = "Camera",
                                                state = rule?.cameraAllowed,
                                                testTag = "site_settings_camera_$domain",
                                                onCycle = { next ->
                                                    onUpdateSiteRule(domain) { it.copy(cameraAllowed = next) }
                                                }
                                            )
                                            SitePermissionCycleChip(
                                                icon = Icons.Filled.Mic,
                                                label = "Mic",
                                                state = rule?.micAllowed,
                                                testTag = "site_settings_mic_$domain",
                                                onCycle = { next ->
                                                    onUpdateSiteRule(domain) { it.copy(micAllowed = next) }
                                                }
                                            )
                                            SitePermissionCycleChip(
                                                icon = Icons.Filled.LocationOn,
                                                label = "Location",
                                                state = rule?.locationAllowed,
                                                testTag = "site_settings_location_$domain",
                                                onCycle = { next ->
                                                    onUpdateSiteRule(domain) { it.copy(locationAllowed = next) }
                                                }
                                            )
                                            SitePermissionCycleChip(
                                                icon = Icons.Filled.Cookie,
                                                label = "Cookies",
                                                state = rule?.cookiesAllowed,
                                                defaultLabel = "Default",
                                                testTag = "site_settings_cookies_$domain",
                                                onCycle = { next ->
                                                    onUpdateSiteRule(domain) { it.copy(cookiesAllowed = next) }
                                                }
                                            )
                                            SitePermissionCycleChip(
                                                icon = Icons.Filled.Cookie,
                                                label = "3P Cookies",
                                                state = rule?.thirdPartyCookiesAllowed,
                                                defaultLabel = "Default",
                                                testTag = "site_settings_3p_cookies_$domain",
                                                onCycle = { next ->
                                                    onUpdateSiteRule(domain) { it.copy(thirdPartyCookiesAllowed = next) }
                                                }
                                            )
                                            SitePermissionCycleChip(
                                                icon = Icons.Filled.OpenInNew,
                                                label = "Pop-ups",
                                                state = rule?.popupsAllowed,
                                                defaultLabel = "Default",
                                                testTag = "site_settings_popups_$domain",
                                                onCycle = { next ->
                                                    onUpdateSiteRule(domain) { it.copy(popupsAllowed = next) }
                                                }
                                            )
                                            SitePermissionCycleChip(
                                                icon = Icons.Filled.PlayArrow,
                                                label = "Autoplay",
                                                state = rule?.autoplayAllowed,
                                                defaultLabel = "Default",
                                                testTag = "site_settings_autoplay_$domain",
                                                onCycle = { next ->
                                                    onUpdateSiteRule(domain) { it.copy(autoplayAllowed = next) }
                                                }
                                            )
                                            SitePermissionCycleChip(
                                                icon = Icons.Filled.Videocam,
                                                label = "Protected Media",
                                                state = rule?.protectedMediaAllowed,
                                                defaultLabel = "Default",
                                                testTag = "site_settings_protected_media_$domain",
                                                onCycle = { next ->
                                                    onUpdateSiteRule(domain) { it.copy(protectedMediaAllowed = next) }
                                                }
                                            )
                                            SitePermissionCycleChip(
                                                icon = Icons.Filled.LockOpen,
                                                label = "HTTP Fallback",
                                                state = rule?.allowHttpFallback,
                                                defaultLabel = "Auto",
                                                testTag = "site_settings_http_fallback_$domain",
                                                onCycle = { next ->
                                                    onUpdateSiteRule(domain) { it.copy(allowHttpFallback = next) }
                                                }
                                            )
                                        }
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            BouncyOutlinedButton(
                                                onClick = {
                                                    onClearCookiesForDomain(domain)
                                                    AppNotificationBus.show("Cleared cookies for $domain")
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("site_settings_clear_cookies_$domain")
                                            ) {
                                                Icon(Icons.Filled.Cookie, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Cookies", fontSize = 11.sp)
                                            }
                                            BouncyOutlinedButton(
                                                onClick = {
                                                    onClearStorageForDomain(domain)
                                                    AppNotificationBus.show("Cleared storage for $domain")
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("site_settings_clear_storage_$domain")
                                            ) {
                                                Icon(Icons.Filled.Storage, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Storage", fontSize = 11.sp)
                                            }
                                            BouncyOutlinedButton(
                                                onClick = {
                                                    onResetSitePermissionsForDomain(domain)
                                                    AppNotificationBus.show("Reset permissions for $domain")
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("site_settings_reset_perms_$domain")
                                            ) {
                                                Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Reset Perms", fontSize = 11.sp)
                                            }
                                        }

                                        if (hiddenCount > 0) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.LayersClear,
                                                        contentDescription = null,
                                                        tint = appTheme.primary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Text(
                                                        text = "$hiddenCount hidden element${if (hiddenCount == 1) "" else "s"}",
                                                        fontSize = 12.sp,
                                                        color = appTheme.onSurface
                                                    )
                                                }
                                                BouncyTextButton(
                                                    onClick = {
                                                        onUpdateSiteRule(domain) { it.copy(hiddenSelectors = emptyList()) }
                                                        AppNotificationBus.show("Cleared hidden elements for $domain")
                                                    },
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("site_settings_clear_hidden_$domain")
                                                ) {
                                                    Text("Clear Hidden", fontSize = 12.sp)
                                                }
                                            }
                                        }

                                        if (rule?.hasAnyOverride() == true) {
                                            BouncyOutlinedButton(
                                                onClick = {
                                                    onResetSiteRule(domain)
                                                    AppNotificationBus.show("Reset site rules for $domain")
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .testTag("site_settings_reset_rule_$domain")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.RestartAlt,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Reset Site Rules", fontSize = 12.sp)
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
private fun SiteSettingToggleLine(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    val appTheme = LocalAppTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = appTheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                fontSize = 13.sp,
                color = appTheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SitePermissionCycleChip(
    icon: ImageVector,
    label: String,
    state: Boolean?,
    testTag: String,
    onCycle: (Boolean?) -> Unit,
    defaultLabel: String = "Ask"
) {
    val statusLabel = when (state) {
        true -> "Allow"
        false -> "Block"
        null -> defaultLabel
    }
    val chipBounce = rememberBouncyClickAnimation(pressedScale = 0.91f)
    FilterChip(
        selected = state == true,
        onClick = chipBounce.wrap {
            val next = when (state) {
                null -> true
                true -> false
                false -> null
            }
            onCycle(next)
        },
        interactionSource = chipBounce.interactionSource,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .bouncyScale(chipBounce)
            .testTag(testTag),
        leadingIcon = {
            Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
        },
        label = { Text("$label: $statusLabel", fontSize = 11.sp) }
    )
}

private fun buildRuleSummaryBadges(rule: SiteRule?): List<String> {
    if (rule == null) return emptyList()
    return buildList {
        rule.cameraAllowed?.let { add("Camera: ${if (it) "Allow" else "Block"}") }
        rule.micAllowed?.let { add("Mic: ${if (it) "Allow" else "Block"}") }
        rule.locationAllowed?.let { add("Location: ${if (it) "Allow" else "Block"}") }
        rule.cookiesAllowed?.let { add("Cookies: ${if (it) "Allow" else "Block"}") }
        rule.thirdPartyCookiesAllowed?.let { add("3P Cookies: ${if (it) "Allow" else "Block"}") }
        rule.popupsAllowed?.let { add("Pop-ups: ${if (it) "Allow" else "Block"}") }
        rule.autoplayAllowed?.let { add("Autoplay: ${if (it) "Allow" else "Block"}") }
        rule.protectedMediaAllowed?.let { add("DRM: ${if (it) "Allow" else "Block"}") }
        rule.allowHttpFallback?.let { add("HTTP: ${if (it) "Allow" else "Strict HTTPS"}") }
        rule.adBlockEnabled?.let { add(if (it) "Shields On" else "Shields Off") }
        rule.javaScriptEnabled?.let { add(if (it) "JS On" else "JS Off") }
        rule.desktopMode?.let { add(if (it) "Desktop" else "Mobile") }
        rule.zoomPercent?.let { add("Zoom $it%") }
        if (rule.hiddenSelectors.isNotEmpty()) {
            add("${rule.hiddenSelectors.size} hidden")
        }
    }
}
