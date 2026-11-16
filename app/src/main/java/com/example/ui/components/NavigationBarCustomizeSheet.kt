package com.example.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BrowserToolCatalog
import com.example.ui.theme.LocalAppTheme

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NavigationBarCustomizeSheet(
    activeToolIds: List<String>,
    availableToolIds: List<String>,
    showLabels: Boolean,
    showContextualRefresh: Boolean,
    showTabCounterBadge: Boolean,
    alwaysShowForward: Boolean,
    toolbarPosition: String,
    onMoveTool: (Int, Int) -> Unit,
    onRemoveTool: (String) -> Boolean,
    onAddTool: (String) -> Boolean,
    onToggleLabels: (Boolean) -> Unit,
    onToggleContextualRefresh: (Boolean) -> Unit,
    onToggleTabCounterBadge: (Boolean) -> Unit,
    onToggleAlwaysShowForward: (Boolean) -> Unit,
    onSelectPosition: (String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = appTheme.surface,
        modifier = Modifier.testTag("nav_bar_customize_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        tint = appTheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = stringResource(R.string.customize_nav_bar),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = appTheme.onSurface
                    )
                }

                TextButton(
                    onClick = onReset,
                    modifier = Modifier.testTag("nav_bar_reset_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Text(
                text = "Active buttons (${activeToolIds.size}/6, min 4). Reorder or remove buttons below.",
                fontSize = 12.sp,
                color = appTheme.onSurfaceVariant
            )

            // Active Buttons List with Move Left/Right & Remove
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                activeToolIds.forEachIndexed { index, toolId ->
                    val tool = BrowserToolCatalog.getTool(toolId)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = appTheme.cardBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, appTheme.cardBorder, RoundedCornerShape(14.dp))
                            .testTag("customize_active_$toolId")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = tool.icon,
                                contentDescription = tool.label,
                                tint = appTheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = tool.label,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = appTheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )

                            IconButton(
                                onClick = { if (index > 0) onMoveTool(index, index - 1) },
                                enabled = index > 0,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("customize_move_left_$toolId")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "Move Left",
                                    tint = if (index > 0) appTheme.onSurface else appTheme.onSurfaceVariant.copy(alpha = 0.35f)
                                )
                            }

                            IconButton(
                                onClick = { if (index < activeToolIds.lastIndex) onMoveTool(index, index + 1) },
                                enabled = index < activeToolIds.lastIndex,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("customize_move_right_$toolId")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Move Right",
                                    tint = if (index < activeToolIds.lastIndex) appTheme.onSurface else appTheme.onSurfaceVariant.copy(alpha = 0.35f)
                                )
                            }

                            IconButton(
                                onClick = { onRemoveTool(toolId) },
                                enabled = activeToolIds.size > 4,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("customize_remove_$toolId")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Remove ${tool.label}",
                                    tint = if (activeToolIds.size > 4) MaterialTheme.colorScheme.error else appTheme.onSurfaceVariant.copy(alpha = 0.35f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (availableToolIds.isNotEmpty()) {
                Text(
                    text = "Add buttons (${if (activeToolIds.size >= 6) "max 6 reached" else "tap to add"})",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = appTheme.onSurface
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    availableToolIds.forEach { toolId ->
                        val tool = BrowserToolCatalog.getTool(toolId)
                        val canAdd = activeToolIds.size < 6
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = appTheme.cardBg,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, appTheme.cardBorder, RoundedCornerShape(12.dp))
                                .clickable(enabled = canAdd) { onAddTool(toolId) }
                                .testTag("customize_add_$toolId")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = tool.icon,
                                    contentDescription = null,
                                    tint = if (canAdd) appTheme.primary else appTheme.onSurfaceVariant.copy(alpha = 0.4f),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = tool.label,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (canAdd) appTheme.onSurface else appTheme.onSurfaceVariant.copy(alpha = 0.4f)
                                )
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "Add ${tool.label}",
                                    tint = if (canAdd) appTheme.primary else appTheme.onSurfaceVariant.copy(alpha = 0.4f),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = appTheme.cardBorder)

            Text(
                text = "Display & Placement",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = appTheme.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Bottom", "Top").forEach { pos ->
                    FilterChip(
                        selected = toolbarPosition == pos,
                        onClick = { onSelectPosition(pos) },
                        label = { Text("$pos Bar", fontSize = 12.sp) },
                        modifier = Modifier.testTag("customize_pos_${pos.lowercase()}")
                    )
                }
            }

            CustomizeSwitchRow(
                title = "Show Button Labels",
                subtitle = "Display concise labels under navigation icons",
                checked = showLabels,
                onCheckedChange = onToggleLabels,
                testTag = "customize_toggle_labels"
            )
            CustomizeSwitchRow(
                title = "Auto-Show Refresh on Webpages",
                subtitle = "Show Refresh / Stop control automatically while browsing",
                checked = showContextualRefresh,
                onCheckedChange = onToggleContextualRefresh,
                testTag = "customize_toggle_refresh"
            )
            CustomizeSwitchRow(
                title = "Always Show Forward Button",
                subtitle = "Keep Forward visible even when forward history is empty",
                checked = alwaysShowForward,
                onCheckedChange = onToggleAlwaysShowForward,
                testTag = "customize_toggle_forward"
            )
            CustomizeSwitchRow(
                title = "Show Tab Counter Badge",
                subtitle = "Display open tab count inside the Tabs button",
                checked = showTabCounterBadge,
                onCheckedChange = onToggleTabCounterBadge,
                testTag = "customize_toggle_tab_badge"
            )

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun CustomizeSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val appTheme = LocalAppTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = appTheme.onSurface
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = appTheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
