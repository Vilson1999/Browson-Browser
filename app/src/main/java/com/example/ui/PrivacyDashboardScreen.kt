package com.example.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.Https
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.blocker.AdBlockerMode
import com.example.blocker.BlockerCategory
import com.example.blocker.BlockerSettingsState
import com.example.blocker.PrivacyBlockEvent
import com.example.network.WebViewDnsResolver
import com.example.ui.components.LiteTopAppBar
import com.example.ui.theme.LocalAppTheme
import com.example.webview.SystemWebViewEngine

private val ColorAd = Color(0xFF4F46E5)
private val ColorTracker = Color(0xFF8B5CF6)
private val ColorMalware = Color(0xFFDC2626)
private val ColorPopup = Color(0xFFF59E0B)
private val ColorDns = Color(0xFF10B981)

private enum class PrivacyEventFilter(val label: String) {
    ALL("All"),
    ADS("Ads"),
    TRACKERS("Trackers"),
    MALWARE("Security"),
    POPUPS("Pop-ups"),
    DNS("DNS")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrivacyDashboardScreen(
    uiState: BrowserUiState,
    blockerState: BlockerSettingsState,
    onToggleAdBlocker: (Boolean) -> Unit,
    onSelectAdBlockerMode: (AdBlockerMode) -> Unit,
    onToggleTrackerBlocker: (Boolean) -> Unit,
    onToggleMalwareBlocker: (Boolean) -> Unit,
    onTogglePopupBlocker: (Boolean) -> Unit,
    onSyncFiltersNow: () -> Unit,
    onResetStats: () -> Unit,
    onOpenAdBlockerSettings: () -> Unit,
    onOpenDnsSettings: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val appTheme = LocalAppTheme.current
    val osDnsStatus = remember { WebViewDnsResolver.inspectSystemPrivateDns(context) }
    val engineInfo by SystemWebViewEngine.engineInfo.collectAsStateWithLifecycle()
    var selectedEventFilter by remember { mutableStateOf(PrivacyEventFilter.ALL) }
    val filteredEvents = remember(blockerState.recentBlockedEvents, selectedEventFilter) {
        when (selectedEventFilter) {
            PrivacyEventFilter.ALL -> blockerState.recentBlockedEvents
            PrivacyEventFilter.ADS -> blockerState.recentBlockedEvents.filter { it.category == BlockerCategory.ADS }
            PrivacyEventFilter.TRACKERS -> blockerState.recentBlockedEvents.filter { it.category == BlockerCategory.TRACKERS }
            PrivacyEventFilter.MALWARE -> blockerState.recentBlockedEvents.filter { it.category == BlockerCategory.MALWARE }
            PrivacyEventFilter.POPUPS -> blockerState.recentBlockedEvents.filter { it.category == BlockerCategory.POPUPS }
            PrivacyEventFilter.DNS -> blockerState.recentBlockedEvents.filter { it.category == null }
        }
    }

    BackHandler { onClose() }

    val totalBlocked = blockerState.totalBlockedCount + uiState.dnsBlockedCount
    val shieldActive = blockerState.anyBlockerEnabled || uiState.dnsProvider.blocksAds || uiState.activeCustomDns != null

    val segments = remember(
        blockerState.blockedAdsCount,
        blockerState.blockedTrackersCount,
        blockerState.blockedMalwareCount,
        blockerState.blockedPopupsCount,
        uiState.dnsBlockedCount
    ) {
        listOf(
            MetricSegment("Ads", blockerState.blockedAdsCount, ColorAd),
            MetricSegment("Trackers", blockerState.blockedTrackersCount, ColorTracker),
            MetricSegment("Security", blockerState.blockedMalwareCount, ColorMalware),
            MetricSegment("Pop-ups", blockerState.blockedPopupsCount, ColorPopup),
            MetricSegment("DNS", uiState.dnsBlockedCount, ColorDns)
        )
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("privacy_dashboard_screen"),
        containerColor = appTheme.background,
        topBar = {
            LiteTopAppBar(
                title = stringResource(R.string.privacy_dashboard_title),
                subtitle = stringResource(R.string.privacy_dashboard_subtitle),
                onBack = onClose,
                backContentDescription = stringResource(R.string.nav_back),
                backButtonTestTag = "privacy_dashboard_back_button",
                actions = {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = appTheme.primary.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, appTheme.primary.copy(alpha = 0.28f)),
                        tonalElevation = 0.dp,
                        shadowElevation = 0.dp,
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onResetStats()
                                Toast.makeText(context, "Privacy counters reset", Toast.LENGTH_SHORT).show()
                            }
                            .testTag("privacy_dashboard_reset_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RestartAlt,
                                contentDescription = stringResource(R.string.privacy_dashboard_reset_stats),
                                tint = appTheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Reset",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = appTheme.primary
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            val contentMaxWidth = if (maxWidth > 600.dp) 680.dp else maxWidth

            LazyColumn(
                modifier = Modifier
                    .widthIn(max = contentMaxWidth)
                    .fillMaxSize()
                    .testTag("privacy_dashboard_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Hero Shield & Donut Breakdown Card
                item {
                    HeroTelemetryCard(
                        totalBlocked = totalBlocked,
                        shieldActive = shieldActive,
                        blockerState = blockerState,
                        activeDnsLabel = uiState.activeDnsLabel,
                        segments = segments,
                        onSyncFiltersNow = onSyncFiltersNow
                    )
                }

                // 2. Real-time Category Counters + Quick Toggles (2x2 Grid)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Shield Modules",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = appTheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CategoryMetricCard(
                                title = "Ads Blocked",
                                count = blockerState.blockedAdsCount,
                                rulesCount = blockerState.adsRulesCount,
                                enabled = blockerState.adBlockerEnabled,
                                accentColor = ColorAd,
                                icon = Icons.Filled.Block,
                                cardTag = "privacy_card_ads",
                                switchTag = "privacy_switch_ads",
                                onToggle = onToggleAdBlocker,
                                modifier = Modifier.weight(1f)
                            )
                            CategoryMetricCard(
                                title = "Trackers",
                                count = blockerState.blockedTrackersCount,
                                rulesCount = blockerState.trackerRulesCount,
                                enabled = blockerState.trackerBlockerEnabled,
                                accentColor = ColorTracker,
                                icon = Icons.Filled.VisibilityOff,
                                cardTag = "privacy_card_trackers",
                                switchTag = "privacy_switch_trackers",
                                onToggle = onToggleTrackerBlocker,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CategoryMetricCard(
                                title = "Security Threats",
                                count = blockerState.blockedMalwareCount,
                                rulesCount = blockerState.malwareRulesCount,
                                enabled = blockerState.malwareBlockerEnabled,
                                accentColor = ColorMalware,
                                icon = Icons.Filled.Security,
                                cardTag = "privacy_card_malware",
                                switchTag = "privacy_switch_malware",
                                onToggle = onToggleMalwareBlocker,
                                modifier = Modifier.weight(1f)
                            )
                            CategoryMetricCard(
                                title = "Pop-ups",
                                count = blockerState.blockedPopupsCount,
                                rulesCount = blockerState.popupRulesCount,
                                enabled = blockerState.popupBlockerEnabled,
                                accentColor = ColorPopup,
                                icon = Icons.AutoMirrored.Filled.OpenInNew,
                                cardTag = "privacy_card_popups",
                                switchTag = "privacy_switch_popups",
                                onToggle = onTogglePopupBlocker,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // 3. Filter Strength & DNS Security Telemetry Card
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("privacy_dns_card"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = appTheme.cardBg),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        border = BorderStroke(1.dp, appTheme.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Filter Strength & DNS Security",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = appTheme.onSurface
                                )
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = ColorDns.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = "${blockerState.totalRulesLoaded} rules",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ColorDns,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Text(
                                text = "Filter Tier (Ads, Trackers, Privacy, Popups)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = appTheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AdBlockerMode.entries.forEach { mode ->
                                    val selected = blockerState.adBlockerMode == mode
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSelectAdBlockerMode(mode) },
                                        label = {
                                            Text(
                                                text = mode.label,
                                                fontSize = 12.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = appTheme.primary.copy(alpha = 0.16f),
                                            selectedLabelColor = appTheme.primary
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("privacy_mode_${mode.name.lowercase()}")
                                    )
                                }
                            }

                            Text(
                                text = "Active list stack: ${blockerState.adBlockerMode.subtitle}",
                                fontSize = 11.sp,
                                color = appTheme.onSurfaceVariant
                            )

                            HorizontalDivider(color = appTheme.cardBorder)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = ColorDns.copy(alpha = 0.14f),
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Filled.Dns,
                                                contentDescription = "Active DNS",
                                                tint = ColorDns,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = uiState.activeDnsLabel,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = appTheme.onSurface
                                        )
                                        Text(
                                            text = "$osDnsStatus • Sinkholed: ${uiState.dnsBlockedCount}",
                                            fontSize = 11.sp,
                                            color = appTheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            if (!uiState.lastResolvedHost.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = appTheme.surfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Last lookup: ${uiState.lastResolvedHost} → ${uiState.lastResolvedIp ?: "Blocked"} (${uiState.lastDnsLatencyMs}ms)",
                                        fontSize = 11.sp,
                                        color = appTheme.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val engineLabel = if (engineInfo.isGoogleWebView) {
                                    "Google WebView (${engineInfo.versionName})"
                                } else {
                                    "System WebView (${engineInfo.versionName})"
                                }
                                SecurityStatusBadge(
                                    icon = Icons.Filled.GppGood,
                                    label = engineLabel,
                                    active = true
                                )
                                SecurityStatusBadge(
                                    icon = Icons.Filled.GppGood,
                                    label = if (uiState.safeBrowsingEnabled) "Safe Browsing ON" else "Safe Browsing OFF",
                                    active = uiState.safeBrowsingEnabled
                                )
                                SecurityStatusBadge(
                                    icon = Icons.Filled.Https,
                                    label = if (uiState.httpsOnlyMode) "HTTPS-Only ON" else "HTTPS-Only OFF",
                                    active = uiState.httpsOnlyMode
                                )
                                SecurityStatusBadge(
                                    icon = Icons.Filled.Shield,
                                    label = if (uiState.blockThirdPartyCookies) "3rd-Party Cookies Blocked" else "Cookies Allowed",
                                    active = uiState.blockThirdPartyCookies
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onOpenAdBlockerSettings,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("privacy_open_adblocker_settings_btn"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Filter Lists", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Button(
                                    onClick = onOpenDnsSettings,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = appTheme.primary,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("privacy_open_dns_settings_btn"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Filled.Dns, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("DNS Settings", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                // 4. Real-Time Live Activity Section Header
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .testTag("privacy_live_events_section"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.privacy_dashboard_live_activity),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = appTheme.onSurface
                            )
                            Text(
                                text = "Updates automatically as pages load",
                                fontSize = 11.sp,
                                color = appTheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = appTheme.primary.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "${filteredEvents.size} shown",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = appTheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PrivacyEventFilter.entries.forEach { filter ->
                            val selected = selectedEventFilter == filter
                            val countForFilter = when (filter) {
                                PrivacyEventFilter.ALL -> blockerState.recentBlockedEvents.size
                                PrivacyEventFilter.ADS -> blockerState.recentBlockedEvents.count { it.category == BlockerCategory.ADS }
                                PrivacyEventFilter.TRACKERS -> blockerState.recentBlockedEvents.count { it.category == BlockerCategory.TRACKERS }
                                PrivacyEventFilter.MALWARE -> blockerState.recentBlockedEvents.count { it.category == BlockerCategory.MALWARE }
                                PrivacyEventFilter.POPUPS -> blockerState.recentBlockedEvents.count { it.category == BlockerCategory.POPUPS }
                                PrivacyEventFilter.DNS -> blockerState.recentBlockedEvents.count { it.category == null }
                            }
                            FilterChip(
                                selected = selected,
                                onClick = { selectedEventFilter = filter },
                                label = {
                                    Text(
                                        text = if (countForFilter > 0) "${filter.label} ($countForFilter)" else filter.label,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = appTheme.primary.copy(alpha = 0.16f),
                                    selectedLabelColor = appTheme.primary
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("privacy_event_filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                }

                if (filteredEvents.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("privacy_empty_events_card"),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = appTheme.cardBg),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            border = BorderStroke(1.dp, appTheme.cardBorder)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = ColorDns.copy(alpha = 0.12f),
                                    modifier = Modifier.size(52.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.GppGood,
                                            contentDescription = null,
                                            tint = ColorDns,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = if (selectedEventFilter == PrivacyEventFilter.ALL) {
                                        "Ready to Monitor Traffic"
                                    } else {
                                        "No ${selectedEventFilter.label} Events"
                                    },
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = appTheme.onSurface
                                )
                                Text(
                                    text = if (selectedEventFilter == PrivacyEventFilter.ALL) {
                                        stringResource(R.string.privacy_dashboard_no_events)
                                    } else {
                                        "No blocked ${selectedEventFilter.label.lowercase()} events recorded yet."
                                    },
                                    fontSize = 12.sp,
                                    color = appTheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(filteredEvents, key = { it.id }) { event ->
                        LiveBlockedEventRow(event = event)
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}

private data class MetricSegment(
    val label: String,
    val count: Int,
    val color: Color
)

@Composable
private fun HeroTelemetryCard(
    totalBlocked: Int,
    shieldActive: Boolean,
    blockerState: BlockerSettingsState,
    activeDnsLabel: String,
    segments: List<MetricSegment>,
    onSyncFiltersNow: () -> Unit
) {
    val appTheme = LocalAppTheme.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("privacy_hero_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = appTheme.cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(
            1.dp,
            if (shieldActive) ColorDns.copy(alpha = 0.45f) else appTheme.cardBorder
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = (if (shieldActive) ColorDns else ColorPopup).copy(alpha = 0.18f),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = if (shieldActive) ColorDns else ColorPopup,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = if (shieldActive) "SHIELD ACTIVE" else "SHIELD PAUSED",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (shieldActive) ColorDns else ColorPopup,
                            letterSpacing = 0.6.sp
                        )
                        Text(
                            text = "${blockerState.adBlockerMode.label} • $activeDnsLabel",
                            fontSize = 12.sp,
                            color = appTheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = appTheme.primary.copy(alpha = 0.12f),
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !blockerState.isSyncing, onClick = onSyncFiltersNow)
                        .testTag("privacy_sync_filters_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Sync Filter Lists",
                            tint = appTheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (blockerState.isSyncing) "Syncing..." else "Sync Lists",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = appTheme.primary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                DonutBreakdownChart(
                    segments = segments,
                    totalBlocked = totalBlocked,
                    trackColor = appTheme.surfaceVariant.copy(alpha = 0.45f),
                    primaryTextColor = appTheme.onSurface,
                    secondaryTextColor = appTheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(118.dp)
                        .testTag("privacy_breakdown_chart")
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.privacy_dashboard_total_blocked),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = appTheme.onSurfaceVariant
                    )
                    Text(
                        text = totalBlocked.toString(),
                        style = TextStyle(
                            fontSize = 32.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = appTheme.onSurface,
                            fontFeatureSettings = "tnum"
                        ),
                        modifier = Modifier.testTag("privacy_total_blocked_value")
                    )

                    val maxSegment = segments.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
                    segments.forEach { seg ->
                        val ratio = if (totalBlocked > 0) (seg.count.toFloat() / maxSegment.toFloat()).coerceIn(0f, 1f) else 0f
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(seg.color)
                            )
                            Text(
                                text = seg.label,
                                fontSize = 11.sp,
                                color = appTheme.onSurfaceVariant,
                                modifier = Modifier.width(52.dp),
                                maxLines = 1
                            )
                            LinearProgressIndicator(
                                progress = { ratio },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(5.dp)
                                    .clip(CircleShape),
                                color = seg.color,
                                trackColor = appTheme.surfaceVariant.copy(alpha = 0.35f)
                            )
                            Text(
                                text = seg.count.toString(),
                                style = TextStyle(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = appTheme.onSurface,
                                    fontFeatureSettings = "tnum"
                                ),
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(28.dp)
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = blockerState.syncStatusMessage.isNotBlank()) {
                Text(
                    text = blockerState.syncStatusMessage,
                    fontSize = 11.sp,
                    color = appTheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DonutBreakdownChart(
    segments: List<MetricSegment>,
    totalBlocked: Int,
    trackColor: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 12.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(inset, inset)

            if (totalBlocked <= 0) {
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            } else {
                var startAngle = -90f
                val nonZeroSegments = segments.filter { it.count > 0 }
                val gapDegrees = if (nonZeroSegments.size > 1) 4f else 0f
                val availableDegrees = 360f - gapDegrees * nonZeroSegments.size
                nonZeroSegments.forEach { seg ->
                    val sweep = (seg.count.toFloat() / totalBlocked.toFloat()) * availableDegrees
                    drawArc(
                        color = seg.color,
                        startAngle = startAngle,
                        sweepAngle = sweep.coerceAtLeast(2f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                    startAngle += sweep + gapDegrees
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = totalBlocked.toString(),
                style = TextStyle(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = primaryTextColor,
                    fontFeatureSettings = "tnum"
                )
            )
            Text(
                text = "blocked",
                fontSize = 10.sp,
                color = secondaryTextColor
            )
        }
    }
}

@Composable
private fun CategoryMetricCard(
    title: String,
    count: Int,
    rulesCount: Int,
    enabled: Boolean,
    accentColor: Color,
    icon: ImageVector,
    cardTag: String,
    switchTag: String,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    Card(
        modifier = modifier.testTag(cardTag),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = appTheme.cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(
            1.dp,
            if (enabled) accentColor.copy(alpha = 0.35f) else appTheme.cardBorder
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accentColor.copy(alpha = if (enabled) 0.14f else 0.06f),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = if (enabled) accentColor else appTheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = accentColor
                    ),
                    modifier = Modifier.testTag(switchTag)
                )
            }

            Text(
                text = count.toString(),
                style = TextStyle(
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = appTheme.onSurface,
                    fontFeatureSettings = "tnum"
                )
            )

            Column {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = appTheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (enabled) "$rulesCount rules active" else "Module paused",
                    fontSize = 11.sp,
                    color = if (enabled) appTheme.onSurfaceVariant else ColorMalware
                )
            }
        }
    }
}

@Composable
private fun SecurityStatusBadge(
    icon: ImageVector,
    label: String,
    active: Boolean
) {
    val appTheme = LocalAppTheme.current
    val tint = if (active) ColorDns else appTheme.onSurfaceVariant
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (active) ColorDns.copy(alpha = 0.12f) else appTheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, if (active) ColorDns.copy(alpha = 0.35f) else appTheme.cardBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = if (active) appTheme.onSurface else appTheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LiveBlockedEventRow(event: PrivacyBlockEvent) {
    val appTheme = LocalAppTheme.current
    val badgeColor = when (event.category) {
        BlockerCategory.ADS -> ColorAd
        BlockerCategory.TRACKERS -> ColorTracker
        BlockerCategory.MALWARE -> ColorMalware
        BlockerCategory.POPUPS -> ColorPopup
        null -> ColorDns
    }
    val relativeTime = remember(event.timestampMs) {
        val diffSec = ((System.currentTimeMillis() - event.timestampMs) / 1000L).coerceAtLeast(0L)
        when {
            diffSec < 5 -> "Just now"
            diffSec < 60 -> "${diffSec}s ago"
            diffSec < 3600 -> "${diffSec / 60}m ago"
            else -> "${diffSec / 3600}h ago"
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("privacy_event_row_${event.id}"),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = appTheme.cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, appTheme.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = badgeColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f))
            ) {
                Text(
                    text = event.categoryLabel,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = event.host,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = appTheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val originPart = if (event.pageHost.isNotBlank()) "on ${event.pageHost} • " else ""
                Text(
                    text = "$originPart${event.matchedRule}",
                    fontSize = 11.sp,
                    color = appTheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = relativeTime,
                fontSize = 10.sp,
                color = appTheme.onSurfaceVariant
            )
        }
    }
}
