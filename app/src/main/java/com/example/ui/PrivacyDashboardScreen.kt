package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.example.R
import com.example.blocker.AdBlockerMode
import com.example.blocker.BlockerSettingsState
import com.example.ui.components.AppNotificationBus
import com.example.ui.components.BouncyOutlinedButton
import com.example.ui.components.LiteTopAppBar
import com.example.ui.components.PredictiveBackSurface
import com.example.ui.components.adaptiveMaxContentWidth
import com.example.ui.components.bouncyClickable
import com.example.ui.components.bouncyScale
import com.example.ui.components.computeWindowWidthClass
import com.example.ui.components.rememberBouncyClickAnimation
import com.example.ui.theme.LocalAppTheme

private val ColorAd = Color(0xFF4F46E5)
private val ColorTracker = Color(0xFF8B5CF6)
private val ColorMalware = Color(0xFFDC2626)
private val ColorPopup = Color(0xFFF59E0B)
private val ColorDns = Color(0xFF10B981)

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
    onOpenAdBlockerSettings: () -> Unit = {},
    onOpenDnsSettings: () -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current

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

    PredictiveBackSurface(
        enabled = true,
        onBack = onClose,
        modifier = modifier.fillMaxSize()
    ) {
    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("privacy_dashboard_screen"),
        containerColor = appTheme.background,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            LiteTopAppBar(
                title = stringResource(R.string.privacy_dashboard_title),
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
                            .bouncyClickable {
                                onResetStats()
                                AppNotificationBus.show("Privacy counters reset")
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
        val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            contentAlignment = Alignment.TopCenter
        ) {
            val contentMaxWidth = adaptiveMaxContentWidth(computeWindowWidthClass(maxWidth), compactFallback = maxWidth)

            LazyColumn(
                modifier = Modifier
                    .widthIn(max = contentMaxWidth)
                    .fillMaxSize()
                    .testTag("privacy_dashboard_list"),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = 14.dp,
                    end = 16.dp,
                    bottom = 14.dp + navBottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Hero Shield & Donut Breakdown Card
                item {
                    HeroTelemetryCard(
                        totalBlocked = totalBlocked,
                        shieldActive = shieldActive,
                        blockerState = blockerState,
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

                // 3. Ad Blocking Level & Quick Settings Shortcuts
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = appTheme.cardBg),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        border = BorderStroke(1.dp, appTheme.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Ad Blocking Level",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = appTheme.onSurface
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    AdBlockerMode.LITE to "privacy_dashboard_mode_lite",
                                    AdBlockerMode.NORMAL to "privacy_dashboard_mode_normal",
                                    AdBlockerMode.HIGH to "privacy_dashboard_mode_high"
                                ).forEach { (mode, tag) ->
                                    val selected = blockerState.adBlockerMode == mode
                                    val chipBounce = rememberBouncyClickAnimation(pressedScale = 0.91f)
                                    FilterChip(
                                        selected = selected,
                                        onClick = chipBounce.wrap { onSelectAdBlockerMode(mode) },
                                        interactionSource = chipBounce.interactionSource,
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
                                            .bouncyScale(chipBounce)
                                            .testTag(tag)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                BouncyOutlinedButton(
                                    onClick = onOpenAdBlockerSettings,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("privacy_dashboard_adblocker_shortcut")
                                ) {
                                    Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Filter Lists", fontSize = 12.sp, maxLines = 1)
                                }
                                BouncyOutlinedButton(
                                    onClick = onOpenDnsSettings,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("privacy_dashboard_dns_shortcut")
                                ) {
                                    Icon(Icons.Filled.Dns, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(uiState.activeDnsLabel, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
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
                    Text(
                        text = if (shieldActive) "DIAMOND SHIELD ACTIVE" else "SHIELD PAUSED",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (shieldActive) ColorDns else ColorPopup,
                        letterSpacing = 0.6.sp
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = appTheme.primary.copy(alpha = 0.12f),
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .bouncyClickable(enabled = !blockerState.isSyncing, onClick = onSyncFiltersNow)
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
                if (!enabled) {
                    Text(
                        text = "Module paused",
                        fontSize = 11.sp,
                        color = ColorMalware
                    )
                }
            }
        }
    }
}
