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
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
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

    // 1. Ad Blocker (Row 1 = Toggle, Row 2 = Ad Blocker Mode menu: Normal / High / Extreme)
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
                "Blocks pop-ups, redirects & intrusive overlays"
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
                "Protects against adware, unsafe links & URL tracking"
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
                "Blocks analytics, telemetry & tracking scripts"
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
                        text = if (blockerState.anyBlockerEnabled) "Browson Shield Active" else "Protection Paused",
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

            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF10B981).copy(alpha = 0.11f),
                border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.28f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("blocker_youtube_always_on_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.blocker_youtube_always_on_title),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryTextColor
                        )
                        Text(
                            text = "${stringResource(R.string.blocker_youtube_always_on_desc)} • ${blockerState.blockedYouTubeAdsCount} blocked",
                            fontSize = 11.sp,
                            color = secondaryTextColor
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFF10B981).copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = stringResource(R.string.blocker_youtube_always_on_badge),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF10B981),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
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
    var modeMenuExpanded by remember { mutableStateOf(false) }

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
                        text = if (enabled) "Blocks banner, video & webpage ads" else "Disabled",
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

            // Row 2: Ad Blocker Mode (Normal, High, Extreme) mode menu
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .clickable { modeMenuExpanded = true }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("blocker_ad_mode_row"),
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
                Spacer(modifier = Modifier.width(8.dp))
                Box {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accentTint.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, accentTint.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { modeMenuExpanded = true }
                            .testTag("ad_blocker_mode_menu_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = selectedMode.label,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = accentTint
                            )
                            Icon(
                                imageVector = Icons.Filled.ArrowDropDown,
                                contentDescription = "Select Ad Blocker Mode",
                                tint = accentTint,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = modeMenuExpanded,
                        onDismissRequest = { modeMenuExpanded = false },
                        modifier = Modifier.testTag("ad_blocker_mode_dropdown")
                    ) {
                        AdBlockerMode.entries.forEach { mode ->
                            val isSelected = selectedMode == mode
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(
                                            text = mode.label,
                                            fontSize = 14.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) accentTint else primaryTextColor
                                        )
                                        Text(
                                            text = mode.subtitle,
                                            fontSize = 11.sp,
                                            color = secondaryTextColor
                                        )
                                    }
                                },
                                trailingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = "Selected",
                                            tint = accentTint,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else null,
                                onClick = {
                                    modeMenuExpanded = false
                                    onSelectAdBlockerMode(mode)
                                },
                                modifier = Modifier.testTag("ad_blocker_mode_option_${mode.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }
    }
}
