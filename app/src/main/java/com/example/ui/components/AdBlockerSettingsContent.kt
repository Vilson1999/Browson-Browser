package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.blocker.AdBlockerMode
import com.example.blocker.BlockerCategory
import com.example.blocker.BlockerSettingsState

fun LazyListScope.adBlockerSettingsItems(
    blockerState: BlockerSettingsState,
    onToggleAdBlocker: (Boolean) -> Unit,
    onSelectAdBlockerMode: (AdBlockerMode) -> Unit,
    onToggleTrackerBlocker: (Boolean) -> Unit,
    onToggleMalwareBlocker: (Boolean) -> Unit,
    onTogglePopupBlocker: (Boolean) -> Unit,
    @Suppress("UNUSED_PARAMETER") onToggleAutoUpdate: (Boolean) -> Unit,
    @Suppress("UNUSED_PARAMETER") onSyncFiltersNow: () -> Unit,
    onResetCounters: () -> Unit,
    cardBgColor: Color,
    cardBorderColor: Color,
    badgeBgColor: Color,
    accentTint: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    @Suppress("UNUSED_PARAMETER") onToggleUseAllFilterLists: (Boolean) -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onImportCustomFilterList: (Uri, BlockerCategory) -> Unit = { _, _ -> },
    @Suppress("UNUSED_PARAMETER") onToggleCustomFilterList: (String, Boolean) -> Unit = { _, _ -> },
    @Suppress("UNUSED_PARAMETER") onRemoveCustomFilterList: (String) -> Unit = {}
) {
    // 0. Shield Overview Card
    item {
        ShieldOverviewCard(
            blockerState = blockerState,
            onResetCounters = onResetCounters,
            cardBgColor = cardBgColor,
            cardBorderColor = cardBorderColor,
            badgeBgColor = badgeBgColor,
            accentTint = accentTint,
            primaryTextColor = primaryTextColor,
            secondaryTextColor = secondaryTextColor
        )
    }

    // 1. Ad Blocker (Row 1 = Toggle, Row 2 = Ad Blocker Mode menu: Lite / Normal / High)
    item {
        AdBlockerPrimaryCard(
            enabled = blockerState.adBlockerEnabled,
            selectedMode = blockerState.adBlockerMode,
            onToggleAdBlocker = onToggleAdBlocker,
            onSelectAdBlockerMode = onSelectAdBlockerMode,
            cardBgColor = cardBgColor,
            cardBorderColor = cardBorderColor,
            badgeBgColor = badgeBgColor,
            accentTint = accentTint,
            primaryTextColor = primaryTextColor,
            secondaryTextColor = secondaryTextColor
        )
    }

    // 2. Pop-up Blocker
    item {
        BlockerOptionCard(
            title = "Pop-up Blocker",
            description = if (blockerState.popupBlockerEnabled) {
                "Diamond Pop-up Filter • Blocks pop-ups, redirects & overlays"
            } else {
                "Disabled"
            },
            icon = Icons.AutoMirrored.Filled.OpenInNew,
            enabled = blockerState.popupBlockerEnabled,
            cardTestTag = "blocker_card_popup",
            toggleTestTag = "blocker_toggle_popup",
            onToggle = onTogglePopupBlocker,
            cardBgColor = cardBgColor,
            cardBorderColor = cardBorderColor,
            badgeBgColor = badgeBgColor,
            accentTint = accentTint,
            primaryTextColor = primaryTextColor,
            secondaryTextColor = secondaryTextColor
        )
    }

    // 3. Privacy Protection
    item {
        BlockerOptionCard(
            title = "Privacy Protection",
            description = if (blockerState.malwareBlockerEnabled) {
                "Diamond Privacy Filter • Blocks unsafe links, miners & URL tracking"
            } else {
                "Disabled"
            },
            icon = Icons.Filled.Security,
            enabled = blockerState.malwareBlockerEnabled,
            cardTestTag = "blocker_card_privacy",
            toggleTestTag = "blocker_toggle_malware",
            onToggle = onToggleMalwareBlocker,
            cardBgColor = cardBgColor,
            cardBorderColor = cardBorderColor,
            badgeBgColor = badgeBgColor,
            accentTint = Color(0xFFDC2626),
            primaryTextColor = primaryTextColor,
            secondaryTextColor = secondaryTextColor
        )
    }

    // 4. Tracker Blocker
    item {
        BlockerOptionCard(
            title = "Tracker Blocker",
            description = if (blockerState.trackerBlockerEnabled) {
                "Diamond Tracker Filter • Blocks analytics, telemetry & beacons"
            } else {
                "Disabled"
            },
            icon = Icons.Filled.VisibilityOff,
            enabled = blockerState.trackerBlockerEnabled,
            cardTestTag = "blocker_card_tracker",
            toggleTestTag = "blocker_toggle_tracker",
            onToggle = onToggleTrackerBlocker,
            cardBgColor = cardBgColor,
            cardBorderColor = cardBorderColor,
            badgeBgColor = badgeBgColor,
            accentTint = accentTint,
            primaryTextColor = primaryTextColor,
            secondaryTextColor = secondaryTextColor
        )
    }
}

@Composable
private fun ShieldOverviewCard(
    blockerState: BlockerSettingsState,
    onResetCounters: () -> Unit,
    cardBgColor: Color,
    cardBorderColor: Color,
    badgeBgColor: Color,
    accentTint: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("blocker_overview_card"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = cardBgColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, cardBorderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(accentTint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.GppGood,
                        contentDescription = "Browson Shield Status",
                        tint = if (blockerState.anyBlockerEnabled) accentTint else secondaryTextColor,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (blockerState.anyBlockerEnabled) "Diamond Shield Active" else "Protection Paused",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = primaryTextColor
                    )
                    Text(
                        text = "${blockerState.totalBlockedCount} blocked across ads, trackers, privacy & pop-ups",
                        fontSize = 12.sp,
                        color = secondaryTextColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatChip(
                    label = "Ads",
                    value = blockerState.blockedAdsCount.toString(),
                    bgColor = badgeBgColor,
                    accentColor = accentTint,
                    secondaryColor = secondaryTextColor,
                    modifier = Modifier.weight(1f)
                )
                StatChip(
                    label = "Pop-ups",
                    value = blockerState.blockedPopupsCount.toString(),
                    bgColor = badgeBgColor,
                    accentColor = accentTint,
                    secondaryColor = secondaryTextColor,
                    modifier = Modifier.weight(1f)
                )
                StatChip(
                    label = "Privacy",
                    value = blockerState.blockedMalwareCount.toString(),
                    bgColor = badgeBgColor,
                    accentColor = Color(0xFFDC2626),
                    secondaryColor = secondaryTextColor,
                    modifier = Modifier.weight(1f)
                )
                StatChip(
                    label = "Trackers",
                    value = blockerState.blockedTrackersCount.toString(),
                    bgColor = badgeBgColor,
                    accentColor = accentTint,
                    secondaryColor = secondaryTextColor,
                    modifier = Modifier.weight(1f)
                )
            }

            if (blockerState.totalBlockedCount > 0) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = badgeBgColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onResetCounters)
                        .testTag("blocker_reset_counters_button")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Reset Stats",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accentTint
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatChip(
    label: String,
    value: String,
    bgColor: Color,
    accentColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = bgColor
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Text(
                text = label,
                fontSize = 11.sp,
                color = secondaryColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BlockerOptionCard(
    title: String,
    description: String,
    icon: ImageVector,
    enabled: Boolean,
    cardTestTag: String,
    toggleTestTag: String,
    onToggle: (Boolean) -> Unit,
    cardBgColor: Color,
    cardBorderColor: Color,
    badgeBgColor: Color,
    accentTint: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(cardTestTag),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = cardBgColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, cardBorderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clickable { onToggle(!enabled) }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(badgeBgColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = primaryTextColor
                )
                Text(
                    text = description,
                    fontSize = 12.sp,
                    color = secondaryTextColor
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                modifier = Modifier.testTag(toggleTestTag),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = accentTint
                )
            )
        }
    }
}

@Composable
private fun AdBlockerPrimaryCard(
    enabled: Boolean,
    selectedMode: AdBlockerMode,
    onToggleAdBlocker: (Boolean) -> Unit,
    onSelectAdBlockerMode: (AdBlockerMode) -> Unit,
    cardBgColor: Color,
    cardBorderColor: Color,
    badgeBgColor: Color,
    accentTint: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("blocker_card_ads"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = cardBgColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, cardBorderColor)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Row 1: Ad Blocker Enable/Disable
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .clickable { onToggleAdBlocker(!enabled) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(badgeBgColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Block,
                        contentDescription = null,
                        tint = accentTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ad Blocker",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = primaryTextColor
                    )
                    Text(
                        text = if (enabled) "Diamond Ads Filter • Blocks banner, video & webpage ads" else "Disabled",
                        fontSize = 12.sp,
                        color = secondaryTextColor
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleAdBlocker,
                    modifier = Modifier.testTag("blocker_toggle_ads"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = accentTint
                    )
                )
            }

            HorizontalDivider(color = cardBorderColor)

            // Row 2: Ad Blocker Mode (Lite, Normal, High) as one-row pill
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("blocker_ad_mode_row")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(badgeBgColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = null,
                            tint = accentTint,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Ad Blocker Mode",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryTextColor
                        )
                        Text(
                            text = selectedMode.subtitle,
                            fontSize = 12.sp,
                            color = secondaryTextColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Surface(
                    shape = RoundedCornerShape(50),
                    color = badgeBgColor,
                    border = BorderStroke(1.dp, cardBorderColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ad_blocker_mode_pill_row")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AdBlockerMode.entries.forEach { mode ->
                            val isSelected = selectedMode == mode
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (isSelected) accentTint else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(50))
                                    .semantics { selected = isSelected }
                                    .clickable(role = Role.RadioButton) {
                                        onSelectAdBlockerMode(mode)
                                    }
                                    .testTag("ad_blocker_mode_option_${mode.name.lowercase()}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = mode.label,
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.White else primaryTextColor,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
