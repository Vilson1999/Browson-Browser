package com.example.ui.components

import android.net.Uri
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import com.example.blocker.BlockerFilterCatalog
import com.example.blocker.BlockerSettingsState
import com.example.blocker.CustomFilterList
import com.example.blocker.FilterListSource
import com.example.blocker.FilterSourceStatus
import java.util.Date

fun LazyListScope.adBlockerSettingsItems(
    blockerState: BlockerSettingsState,
    onToggleAdBlocker: (Boolean) -> Unit,
    onSelectAdBlockerMode: (AdBlockerMode) -> Unit,
    onToggleTrackerBlocker: (Boolean) -> Unit,
    onToggleMalwareBlocker: (Boolean) -> Unit,
    onTogglePopupBlocker: (Boolean) -> Unit,
    onToggleAutoUpdate: (Boolean) -> Unit,
    onSyncFiltersNow: () -> Unit,
    onResetCounters: () -> Unit,
    cardBgColor: Color,
    cardBorderColor: Color,
    badgeBgColor: Color,
    accentTint: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    onToggleUseAllFilterLists: (Boolean) -> Unit = {},
    onImportCustomFilterList: (Uri, BlockerCategory) -> Unit = { _, _ -> },
    onToggleCustomFilterList: (String, Boolean) -> Unit = { _, _ -> },
    onRemoveCustomFilterList: (String) -> Unit = {},
    onAddCustomFilterRules: ((name: String, content: String, category: BlockerCategory) -> Unit)? = null
) {
    // 0. Shield Overview & Live Filter Sync Card
    item {
        ShieldOverviewCard(
            blockerState = blockerState,
            onSyncFiltersNow = onSyncFiltersNow,
            onResetCounters = onResetCounters,
            cardBgColor = cardBgColor,
            cardBorderColor = cardBorderColor,
            badgeBgColor = badgeBgColor,
            accentTint = accentTint,
            primaryTextColor = primaryTextColor,
            secondaryTextColor = secondaryTextColor
        )
    }

    // 1. Ad Blocker (Normal / High / Extreme modes)
    item {
        AdBlockerModuleCard(
            enabled = blockerState.adBlockerEnabled,
            mode = blockerState.adBlockerMode,
            useAllFilterLists = blockerState.useAllFilterLists,
            rulesCount = blockerState.adsRulesCount,
            sourceStatuses = blockerState.sourceStatuses,
            onToggle = onToggleAdBlocker,
            onSelectMode = onSelectAdBlockerMode,
            cardBgColor = cardBgColor,
            cardBorderColor = cardBorderColor,
            badgeBgColor = badgeBgColor,
            accentTint = accentTint,
            primaryTextColor = primaryTextColor,
            secondaryTextColor = secondaryTextColor
        )
    }

    // 2. Tracker Blocker
    item {
        BlockerCategoryCard(
            title = "2. Tracker Blocker",
            subtitle = "Blocks analytics, telemetry & cross-site behavioral tracking scripts",
            icon = Icons.Filled.VisibilityOff,
            enabled = blockerState.trackerBlockerEnabled,
            rulesCount = blockerState.trackerRulesCount,
            sources = BlockerFilterCatalog.TRACKER_SOURCES,
            sourceStatuses = blockerState.sourceStatuses,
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

    // 3. Malware & Security Blocker
    item {
        BlockerCategoryCard(
            title = "3. Malware & Security",
            subtitle = "Blocks malicious hosts, phishing domains & cryptojacking scripts",
            icon = Icons.Filled.Security,
            enabled = blockerState.malwareBlockerEnabled,
            rulesCount = blockerState.malwareRulesCount,
            sources = BlockerFilterCatalog.MALWARE_SOURCES,
            sourceStatuses = blockerState.sourceStatuses,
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

    // 4. Pop-ups Blocker
    item {
        BlockerCategoryCard(
            title = "4. Pop-ups Blocker",
            subtitle = "Suppresses deceptive pop-ups, tab-unders & forced ad redirects",
            icon = Icons.AutoMirrored.Filled.OpenInNew,
            enabled = blockerState.popupBlockerEnabled,
            rulesCount = blockerState.popupRulesCount,
            sources = BlockerFilterCatalog.POPUP_SOURCES,
            sourceStatuses = blockerState.sourceStatuses,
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

    // 5. Filter Updates & Use All Lists Preferences
    item {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cardBgColor),
            border = BorderStroke(1.dp, cardBorderColor)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Text(
                    text = "Filter List Updates",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = primaryTextColor
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { onToggleUseAllFilterLists(!blockerState.useAllFilterLists) }
                        .padding(vertical = 6.dp)
                        .testTag("blocker_toggle_use_all_lists"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.blocker_use_all_lists),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = primaryTextColor
                        )
                        Text(
                            text = stringResource(R.string.blocker_use_all_lists_desc),
                            fontSize = 11.sp,
                            color = secondaryTextColor
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = blockerState.useAllFilterLists,
                        onCheckedChange = onToggleUseAllFilterLists,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = accentTint
                        )
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
                HorizontalDivider(color = cardBorderColor)
                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { onToggleAutoUpdate(!blockerState.autoUpdateFilters) }
                        .padding(vertical = 6.dp)
                        .testTag("blocker_toggle_auto_update"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-Update Filter Lists",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = primaryTextColor
                        )
                        Text(
                            text = "Refresh community blocklists automatically every 24 hours",
                            fontSize = 11.sp,
                            color = secondaryTextColor
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = blockerState.autoUpdateFilters,
                        onCheckedChange = onToggleAutoUpdate,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = accentTint
                        )
                    )
                }
            }
        }
    }

    // 6. Uploaded Custom Filter Lists
    item {
        UploadedFilterListsCard(
            customLists = blockerState.customFilterLists,
            onImportCustomFilterList = onImportCustomFilterList,
            onToggleCustomFilterList = onToggleCustomFilterList,
            onRemoveCustomFilterList = onRemoveCustomFilterList,
            onAddCustomFilterRules = onAddCustomFilterRules,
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
    onSyncFiltersNow: () -> Unit,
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
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = cardBgColor),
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
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    accentTint.copy(alpha = 0.22f),
                                    accentTint.copy(alpha = 0.08f)
                                )
                            )
                        ),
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
                        text = blockerState.syncStatusMessage,
                        fontSize = 12.sp,
                        color = secondaryTextColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Blocked Counters Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatChip(
                    label = "Ads",
                    value = blockerState.blockedAdsCount.toString(),
                    bgColor = badgeBgColor,
                    accentColor = accentTint,
                    textColor = primaryTextColor,
                    secondaryColor = secondaryTextColor,
                    modifier = Modifier.weight(1f)
                )
                StatChip(
                    label = "Trackers",
                    value = blockerState.blockedTrackersCount.toString(),
                    bgColor = badgeBgColor,
                    accentColor = accentTint,
                    textColor = primaryTextColor,
                    secondaryColor = secondaryTextColor,
                    modifier = Modifier.weight(1f)
                )
                StatChip(
                    label = "Malware",
                    value = blockerState.blockedMalwareCount.toString(),
                    bgColor = badgeBgColor,
                    accentColor = Color(0xFFDC2626),
                    textColor = primaryTextColor,
                    secondaryColor = secondaryTextColor,
                    modifier = Modifier.weight(1f)
                )
                StatChip(
                    label = "Pop-ups",
                    value = blockerState.blockedPopupsCount.toString(),
                    bgColor = badgeBgColor,
                    accentColor = accentTint,
                    textColor = primaryTextColor,
                    secondaryColor = secondaryTextColor,
                    modifier = Modifier.weight(1f)
                )
            }

            if (blockerState.lastSyncMillis > 0L) {
                Spacer(modifier = Modifier.height(10.dp))
                val formatted = remember(blockerState.lastSyncMillis) {
                    DateFormat.format("MMM dd, hh:mm a", Date(blockerState.lastSyncMillis)).toString()
                }
                Text(
                    text = "Last filter sync: $formatted • ${blockerState.totalRulesLoaded} rules active",
                    fontSize = 11.sp,
                    color = secondaryTextColor
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSyncFiltersNow,
                    enabled = !blockerState.isSyncing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentTint,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("blocker_sync_now_button")
                ) {
                    if (blockerState.isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Syncing Lists...", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Update Filter Lists",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Update Filter Lists", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                if (blockerState.totalBlockedCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = badgeBgColor,
                        modifier = Modifier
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
}

@Composable
private fun StatChip(
    label: String,
    value: String,
    bgColor: Color,
    accentColor: Color,
    textColor: Color,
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
private fun AdBlockerModuleCard(
    enabled: Boolean,
    mode: AdBlockerMode,
    useAllFilterLists: Boolean,
    rulesCount: Int,
    sourceStatuses: List<FilterSourceStatus>,
    onToggle: (Boolean) -> Unit,
    onSelectMode: (AdBlockerMode) -> Unit,
    cardBgColor: Color,
    cardBorderColor: Color,
    badgeBgColor: Color,
    accentTint: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color
) {
    var modeMenuExpanded by remember { mutableStateOf(false) }
    val activeSources = remember(mode, useAllFilterLists) {
        if (useAllFilterLists) {
            (BlockerFilterCatalog.AD_NORMAL_SOURCES +
                BlockerFilterCatalog.AD_HIGH_SOURCES +
                BlockerFilterCatalog.AD_EXTREME_SOURCES).distinctBy { it.url }
        } else {
            BlockerFilterCatalog.sourcesForAdMode(mode)
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("blocker_card_ads"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBgColor),
        border = BorderStroke(1.dp, cardBorderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { onToggle(!enabled) },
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
                        text = "1. Ad Blocker",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = primaryTextColor
                    )
                    Text(
                        text = if (enabled) {
                            "${mode.label} mode • $rulesCount active rules"
                        } else {
                            "Disabled"
                        },
                        fontSize = 12.sp,
                        color = secondaryTextColor
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag("blocker_toggle_ads"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = accentTint
                    )
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = cardBorderColor)
            Spacer(modifier = Modifier.height(10.dp))

            // Mode Selection Dropdown Menu (Normal vs Extreme)
            Text(
                text = "Blocking Strength Menu",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = secondaryTextColor
            )
            Spacer(modifier = Modifier.height(6.dp))

            Box(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accentTint.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, accentTint.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { modeMenuExpanded = true }
                        .testTag("ad_blocker_mode_menu_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Mode: ${mode.label}",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryTextColor
                            )
                            Text(
                                text = mode.subtitle,
                                fontSize = 11.sp,
                                color = secondaryTextColor
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.ArrowDropDown,
                            contentDescription = "Select Ad Blocker Mode",
                            tint = accentTint,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                DropdownMenu(
                    expanded = modeMenuExpanded,
                    onDismissRequest = { modeMenuExpanded = false },
                    modifier = Modifier.testTag("ad_blocker_mode_dropdown")
                ) {
                    AdBlockerMode.entries.forEach { option ->
                        val isSelected = option == mode
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = option.label,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        text = option.subtitle,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            trailingIcon = {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Selected",
                                        tint = accentTint
                                    )
                                }
                            },
                            onClick = {
                                modeMenuExpanded = false
                                onSelectMode(option)
                            },
                            modifier = Modifier.testTag("ad_blocker_mode_option_${option.name.lowercase()}")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Quick Mode Pills + Active Filter URLs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AdBlockerMode.entries.forEach { option ->
                    val isSelected = option == mode
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) accentTint else badgeBgColor,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectMode(option) }
                            .testTag("ad_blocker_pill_${option.name.lowercase()}")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = option.label,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color.White else primaryTextColor
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            FilterSourcesList(
                sources = activeSources,
                sourceStatuses = sourceStatuses,
                badgeBgColor = badgeBgColor,
                accentTint = accentTint,
                primaryTextColor = primaryTextColor,
                secondaryTextColor = secondaryTextColor
            )
        }
    }
}

@Composable
private fun BlockerCategoryCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    enabled: Boolean,
    rulesCount: Int,
    sources: List<FilterListSource>,
    sourceStatuses: List<FilterSourceStatus>,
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
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBgColor),
        border = BorderStroke(1.dp, cardBorderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { onToggle(!enabled) },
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
                        text = if (enabled) "$subtitle • $rulesCount rules" else "Disabled",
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

            AnimatedVisibility(visible = enabled) {
                Column {
                    Spacer(modifier = Modifier.height(10.dp))
                    FilterSourcesList(
                        sources = sources,
                        sourceStatuses = sourceStatuses,
                        badgeBgColor = badgeBgColor,
                        accentTint = accentTint,
                        primaryTextColor = primaryTextColor,
                        secondaryTextColor = secondaryTextColor
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterSourcesList(
    sources: List<FilterListSource>,
    sourceStatuses: List<FilterSourceStatus>,
    badgeBgColor: Color,
    accentTint: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        sources.forEach { src ->
            val status = sourceStatuses.firstOrNull { it.source.url == src.url }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = badgeBgColor.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = accentTint,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = src.name,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = primaryTextColor
                        )
                        Text(
                            text = src.url,
                            fontSize = 10.sp,
                            color = secondaryTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    when {
                        status?.isUpdating == true -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = accentTint
                            )
                        }
                        status?.isCached == true -> {
                            Text(
                                text = "${status.ruleCount}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = accentTint
                            )
                        }
                        status?.errorMessage != null -> {
                            Text(
                                text = "Baseline",
                                fontSize = 10.sp,
                                color = secondaryTextColor
                            )
                        }
                        else -> {
                            Text(
                                text = "Ready",
                                fontSize = 10.sp,
                                color = secondaryTextColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UploadedFilterListsCard(
    customLists: List<CustomFilterList>,
    onImportCustomFilterList: (Uri, BlockerCategory) -> Unit,
    onToggleCustomFilterList: (String, Boolean) -> Unit,
    onRemoveCustomFilterList: (String) -> Unit,
    onAddCustomFilterRules: ((name: String, content: String, category: BlockerCategory) -> Unit)?,
    cardBgColor: Color,
    cardBorderColor: Color,
    badgeBgColor: Color,
    accentTint: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color
) {
    var selectedCategory by remember { mutableStateOf(BlockerCategory.ADS) }
    var showAddRulesDialog by remember { mutableStateOf(false) }
    var customListName by remember { mutableStateOf("") }
    var customRulesText by remember { mutableStateOf("") }
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportCustomFilterList(uri, selectedCategory)
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("blocker_uploaded_lists_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBgColor),
        border = BorderStroke(1.dp, cardBorderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = stringResource(R.string.blocker_uploaded_lists_title),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = primaryTextColor
            )
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BlockerCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(text = cat.label, fontSize = 12.sp) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("blocker_upload_category_${cat.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = { filePickerLauncher.launch(arrayOf("text/plain", "text/*", "*/*")) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentTint,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("blocker_upload_filter_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.UploadFile,
                    contentDescription = stringResource(R.string.blocker_upload_filter_list),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.blocker_upload_filter_list),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (onAddCustomFilterRules != null) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showAddRulesDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("blocker_add_rules_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Paste Custom Filter Rules",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Paste Filter Rules / Domains",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (customLists.isEmpty()) {
                Text(
                    text = stringResource(R.string.blocker_uploaded_lists_empty),
                    fontSize = 12.sp,
                    color = secondaryTextColor
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    customLists.forEach { item ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = badgeBgColor.copy(alpha = 0.7f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("blocker_custom_item_${item.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Description,
                                    contentDescription = null,
                                    tint = accentTint,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = primaryTextColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.category.label} • ${item.ruleCount} rules",
                                        fontSize = 11.sp,
                                        color = secondaryTextColor
                                    )
                                }
                                Switch(
                                    checked = item.enabled,
                                    onCheckedChange = { onToggleCustomFilterList(item.id, it) },
                                    modifier = Modifier.testTag("blocker_custom_toggle_${item.id}"),
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = accentTint
                                    )
                                )
                                IconButton(
                                    onClick = { onRemoveCustomFilterList(item.id) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("blocker_custom_delete_${item.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = stringResource(R.string.blocker_delete_list),
                                        tint = Color(0xFFDC2626),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddRulesDialog && onAddCustomFilterRules != null) {
        AlertDialog(
            onDismissRequest = { showAddRulesDialog = false },
            title = {
                Text(
                    text = "Add Custom Filter Rules",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = customListName,
                        onValueChange = { customListName = it },
                        label = { Text("List Name") },
                        placeholder = { Text("My AdBlock Rules") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("blocker_custom_name_input")
                    )
                    OutlinedTextField(
                        value = customRulesText,
                        onValueChange = { customRulesText = it },
                        label = { Text("Filter Rules or Domains") },
                        placeholder = { Text("||ads.example.com^\n0.0.0.0 tracker.example.net") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("blocker_custom_rules_input")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (customRulesText.isNotBlank()) {
                            onAddCustomFilterRules(
                                customListName.ifBlank { "Custom ${selectedCategory.label}" },
                                customRulesText,
                                selectedCategory
                            )
                            customListName = ""
                            customRulesText = ""
                            showAddRulesDialog = false
                        }
                    },
                    modifier = Modifier.testTag("blocker_custom_save_button")
                ) {
                    Text(stringResource(R.string.dialog_save), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddRulesDialog = false }) {
                    Text(stringResource(R.string.dialog_cancel))
                }
            }
        )
    }
}
