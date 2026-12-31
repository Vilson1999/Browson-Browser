package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.example.webview.SystemWebViewEngine
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.HistoryItem
import com.example.ui.components.AppNotificationBus
import com.example.ui.components.BouncyButton
import com.example.ui.components.BouncyDropdownMenuItem
import com.example.ui.components.BouncyIconButton
import com.example.ui.components.BouncyTextButton
import com.example.ui.components.FaviconImage
import com.example.ui.components.PredictiveBackSurface
import com.example.ui.components.SquareIconButton
import com.example.ui.components.adaptiveMaxContentWidth
import com.example.ui.components.bouncyClickable
import com.example.ui.components.bouncyCombinedClickable
import com.example.ui.components.bouncyScale
import com.example.ui.components.computeWindowWidthClass
import com.example.ui.components.faviconForUrl
import com.example.ui.components.rememberBouncyClickAnimation
import com.example.ui.theme.LocalAppTheme
import com.example.ui.theme.frostedSurface
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class HistoryTimeGroup(val title: String, val filterLabelRes: Int) {
    TODAY("Today", R.string.history_today),
    YESTERDAY("Yesterday", R.string.history_yesterday),
    THIS_WEEK("This Week", R.string.history_this_week),
    OLDER("Older", R.string.history_older)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryScreen(
    historyItems: List<HistoryItem>,
    onNavigateToUrl: (String, String?) -> Unit,
    onDeleteHistory: (Set<String>?) -> Unit,
    onClose: () -> Unit,
    onAddToBookmarks: ((String, String) -> Unit)? = null,
    onAddToSpeedDial: ((String, String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isSelectionMode by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateListOf<String>() }
    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var selectedGroupFilter by remember { mutableStateOf<HistoryTimeGroup?>(null) }
    var showClearRangeDialog by remember { mutableStateOf(false) }

    val sortedItems = remember(historyItems) { historyItems.distinctBy { it.id }.sortedByDescending { it.timestamp } }
    val filteredItems = remember(sortedItems, searchQuery, selectedGroupFilter) {
        sortedItems.filter { item ->
            val matchesSearch = searchQuery.isBlank() ||
                item.title.contains(searchQuery, ignoreCase = true) ||
                item.url.contains(searchQuery, ignoreCase = true)
            val matchesTime = selectedGroupFilter == null || getHistoryTimeGroup(item.timestamp) == selectedGroupFilter
            matchesSearch && matchesTime
        }
    }

    val appTheme = LocalAppTheme.current
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    PredictiveBackSurface(
        enabled = true,
        onBack = {
            when {
                isSelectionMode -> { isSelectionMode = false; selectedIds.clear() }
                isSearching -> { isSearching = false; searchQuery = "" }
                else -> onClose()
            }
        },
        modifier = modifier.fillMaxSize()
    ) {
    Surface(modifier = Modifier.fillMaxSize().testTag("history_screen"), color = appTheme.background, tonalElevation = 0.dp) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            Column(modifier = Modifier.fillMaxWidth().background(appTheme.topBarBg)) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        BouncyIconButton(
                            onClick = {
                                when {
                                    isSelectionMode -> { isSelectionMode = false; selectedIds.clear() }
                                    isSearching -> { isSearching = false; searchQuery = "" }
                                    else -> onClose()
                                }
                            },
                            modifier = Modifier.size(48.dp).testTag("history_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = if (isSelectionMode) "Cancel selection" else "Back", tint = appTheme.onSurface, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        when {
                            isSelectionMode -> Column {
                                Text("${selectedIds.size} selected", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Text("Tap cards to select", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            isSearching -> OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text(stringResource(R.string.history_search_hint), fontSize = 13.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f).padding(end = 8.dp).testTag("history_search_input"),
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        BouncyIconButton(onClick = { searchQuery = "" }) {
                                            Icon(Icons.Filled.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            )
                            else -> Column {
                                Text(stringResource(R.string.history_title), fontSize = 19.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                Text("${filteredItems.size} visited pages", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (isSelectionMode) {
                            SquareIconButton(
                                icon = Icons.Filled.SelectAll,
                                contentDescription = "Select or deselect all",
                                onClick = {
                                    if (selectedIds.size == filteredItems.size) selectedIds.clear()
                                    else {
                                        selectedIds.clear()
                                        selectedIds.addAll(filteredItems.map { it.id })
                                    }
                                },
                                testTag = "history_select_all_button"
                            )
                            SquareIconButton(
                                icon = Icons.Filled.Delete,
                                contentDescription = "Delete selected history",
                                bgColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                                iconTint = MaterialTheme.colorScheme.error,
                                onClick = {
                                    if (selectedIds.isNotEmpty()) {
                                        onDeleteHistory(selectedIds.toSet())
                                        selectedIds.clear()
                                        isSelectionMode = false
                                        AppNotificationBus.show("Deleted selected items")
                                    }
                                },
                                testTag = "history_delete_button"
                            )
                        } else if (!isSearching) {
                            SquareIconButton(icon = Icons.Filled.Search, contentDescription = "Search history", onClick = { isSearching = true }, testTag = "history_search_toggle")
                            SquareIconButton(
                                icon = Icons.Filled.DeleteSweep,
                                contentDescription = stringResource(R.string.history_clear_all),
                                bgColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                                iconTint = MaterialTheme.colorScheme.error,
                                onClick = { if (sortedItems.isNotEmpty()) showClearRangeDialog = true },
                                testTag = "history_delete_button"
                            )
                        }
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = appTheme.topBarBorder)
            }

            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.TopCenter
            ) {
                val contentMaxWidth = adaptiveMaxContentWidth(computeWindowWidthClass(maxWidth), compactFallback = maxWidth)
                Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(modifier = Modifier.fillMaxWidth().background(appTheme.topBarBg), contentAlignment = Alignment.Center) {
                        Row(
                            modifier = Modifier
                                .widthIn(max = contentMaxWidth)
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val allSelected = selectedGroupFilter == null
                            HistoryFilterChip(stringResource(R.string.history_filter_all), sortedItems.size, allSelected) { selectedGroupFilter = null }
                            HistoryTimeGroup.values().forEach { group ->
                                val count = sortedItems.count { getHistoryTimeGroup(it.timestamp) == group }
                                HistoryFilterChip(stringResource(group.filterLabelRes), count, selectedGroupFilter == group) { selectedGroupFilter = group }
                            }
                        }
                    }

            if (filteredItems.isEmpty()) {
                Box(modifier = Modifier.widthIn(max = contentMaxWidth).fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f), modifier = Modifier.size(76.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(38.dp))
                            }
                        }
                        Text(
                            text = if (searchQuery.isNotBlank()) "No matching history" else stringResource(R.string.history_empty),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (searchQuery.isNotBlank()) "No visited pages match '$searchQuery'" else "Pages you visit while browsing will be listed here chronologically.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (searchQuery.isNotBlank() || selectedGroupFilter != null) {
                            BouncyButton(onClick = { searchQuery = ""; selectedGroupFilter = null }, shape = RoundedCornerShape(20.dp)) {
                                Text("Reset Filters")
                            }
                        }
                    }
                }
            } else {
                val grouped = remember(filteredItems) { filteredItems.groupBy { getHistoryTimeGroup(it.timestamp) } }
                LazyColumn(
                    modifier = Modifier.widthIn(max = contentMaxWidth).fillMaxSize().testTag("history_list"),
                    contentPadding = PaddingValues(start = 12.dp, top = 4.dp, end = 12.dp, bottom = 8.dp + navBottomPadding),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    grouped.forEach { (timeGroup, itemsInGroup) ->
                        item(key = "header_${timeGroup.name}") {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(timeGroup.title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f), modifier = Modifier.size(18.dp)) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("${itemsInGroup.size}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).bouncyClickable {
                                        onDeleteHistory(itemsInGroup.map { it.id }.toSet())
                                        AppNotificationBus.show("Cleared ${timeGroup.title} history")
                                    }
                                ) {
                                    Row(modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(12.dp))
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("Clear", fontSize = 11.sp, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }

                        items(itemsInGroup, key = { it.id }) { item ->
                            HistoryItemRow(
                                item = item,
                                isSelectionMode = isSelectionMode,
                                isSelected = item.id in selectedIds,
                                onClick = {
                                    if (isSelectionMode) {
                                        if (item.id in selectedIds) selectedIds.remove(item.id) else selectedIds.add(item.id)
                                    } else {
                                        onNavigateToUrl(item.url, item.title)
                                        onClose()
                                    }
                                },
                                onLongClick = {
                                    isSelectionMode = true
                                    if (item.id !in selectedIds) selectedIds.add(item.id)
                                },
                                onDeleteClick = {
                                    onDeleteHistory(setOf(item.id))
                                    AppNotificationBus.show("Removed from history")
                                },
                                onShareClick = { shareHistoryUrl(context, item.title, item.url) },
                                onBookmarkClick = {
                                    onAddToBookmarks?.invoke(item.title, item.url)
                                    AppNotificationBus.show("Saved to Bookmarks")
                                },
                                onSpeedDialClick = {
                                    onAddToSpeedDial?.invoke(item.title, item.url)
                                    AppNotificationBus.show("Added to Speed Dials")
                                }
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

    if (showClearRangeDialog) {
        var selectedClearOption by remember { mutableStateOf("ALL") }
        AlertDialog(
            onDismissRequest = { showClearRangeDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.history_clear_range), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Choose the time range of browsing history to remove:", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    listOf(
                        "TODAY" to "Last 24 Hours (Today)",
                        "WEEK" to "Last 7 Days",
                        "ALL" to "All Time"
                    ).forEach { (key, label) ->
                        val selected = selectedClearOption == key
                        Surface(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).bouncyClickable { selectedClearOption = key },
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ) {
                            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = selected, onClick = { selectedClearOption = key })
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = label,
                                    fontSize = 13.sp,
                                    fontWeight = if (key == "ALL") FontWeight.Bold else FontWeight.Medium,
                                    color = if (key == "ALL") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                BouncyTextButton(
                    onClick = {
                        when (selectedClearOption) {
                            "ALL" -> onDeleteHistory(null)
                            "TODAY" -> {
                                val cutoff = System.currentTimeMillis() - 24 * 3600_000L
                                onDeleteHistory(sortedItems.filter { it.timestamp >= cutoff }.map { it.id }.toSet())
                            }
                            "WEEK" -> {
                                val cutoff = System.currentTimeMillis() - 7 * 24 * 3600_000L
                                onDeleteHistory(sortedItems.filter { it.timestamp >= cutoff }.map { it.id }.toSet())
                            }
                        }
                        showClearRangeDialog = false
                        AppNotificationBus.show("History cleared")
                    },
                    modifier = Modifier.testTag("confirm_clear_all_history")
                ) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                BouncyTextButton(onClick = { showClearRangeDialog = false }, modifier = Modifier.testTag("cancel_clear_all_history")) {
                    Text(stringResource(R.string.dialog_cancel))
                }
            }
        )
    }
}

@Composable
private fun HistoryFilterChip(label: String, count: Int, isSelected: Boolean, onClick: () -> Unit) {
    val bounce = rememberBouncyClickAnimation(pressedScale = 0.91f)
    FilterChip(
        selected = isSelected,
        onClick = bounce.wrap(onClick),
        interactionSource = bounce.interactionSource,
        modifier = Modifier.bouncyScale(bounce),
        label = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, fontSize = 12.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium)
                if (count > 0) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Surface(shape = CircleShape, color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.size(16.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("$count", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        shape = RoundedCornerShape(16.dp),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
            selectedLabelColor = MaterialTheme.colorScheme.primary
        )
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryItemRow(
    item: HistoryItem,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onShareClick: () -> Unit,
    onBookmarkClick: () -> Unit,
    onSpeedDialClick: () -> Unit
) {
    val context = LocalContext.current
    val appTheme = LocalAppTheme.current
    val formattedTime = remember(item.timestamp) { formatHistoryTime(item.timestamp) }
    val hasDistinctTitle = remember(item.title, item.url) {
        item.title.isNotBlank() && !item.title.equals(item.url, ignoreCase = true)
    }
    var showRowMenu by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .bouncyCombinedClickable(pressedScale = 0.97f, onClick = onClick, onLongClick = onLongClick)
            .testTag("history_item_${item.id}"),
        color = if (isSelected) appTheme.primary.copy(alpha = 0.08f) else appTheme.cardBg,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) appTheme.primary else appTheme.cardBorder),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSelectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onClick() },
                    colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.padding(end = 6.dp)
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        FaviconImage(
                            url = faviconForUrl(item.url),
                            contentDescription = "${item.title.ifBlank { item.url }} icon",
                            fallbackText = item.title.ifBlank { item.url },
                            fallbackColor = MaterialTheme.colorScheme.primaryContainer,
                            fallbackContentColor = MaterialTheme.colorScheme.primary,
                            iconSize = 18.dp,
                            fallbackCornerRadius = 5.dp
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
            }

            Column(modifier = Modifier.weight(1f).padding(vertical = 4.dp, horizontal = 2.dp)) {
                if (hasDistinctTitle) {
                    Text(
                        text = item.title,
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(1.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = item.url,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .testTag("history_item_url_${item.id}")
                        )
                        Text(
                            text = " • $formattedTime",
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                } else {
                    Text(
                        text = item.url,
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("history_item_url_${item.id}")
                    )
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(
                        text = formattedTime,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            if (!isSelectionMode) {
                Box {
                    BouncyIconButton(
                        onClick = { showRowMenu = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("history_item_menu_${item.id}")
                    ) {
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = "History item options",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                    DropdownMenu(
                        expanded = showRowMenu,
                        onDismissRequest = { showRowMenu = false },
                        containerColor = appTheme.surface.frostedSurface(appTheme.allowBlur, 0.86f),
                        border = if (appTheme.allowBlur) BorderStroke(1.dp, appTheme.cardBorder) else null
                    ) {
                        BouncyDropdownMenuItem(
                            text = { Text(stringResource(R.string.history_copy_link)) },
                            leadingIcon = { Icon(Icons.Filled.ContentCopy, null, Modifier.size(18.dp)) },
                            onClick = {
                                showRowMenu = false
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("History URL", item.url))
                                AppNotificationBus.show(context.getString(R.string.history_link_copied))
                            },
                            modifier = Modifier.testTag("history_menu_copy_${item.id}")
                        )
                        BouncyDropdownMenuItem(
                            text = { Text(stringResource(R.string.history_add_speed_dial)) },
                            leadingIcon = { Icon(Icons.Filled.Speed, null, Modifier.size(18.dp)) },
                            onClick = { showRowMenu = false; onSpeedDialClick() },
                            modifier = Modifier.testTag("history_menu_speed_dial_${item.id}")
                        )
                        BouncyDropdownMenuItem(
                            text = { Text(stringResource(R.string.history_share)) },
                            leadingIcon = { Icon(Icons.Filled.Share, null, Modifier.size(18.dp)) },
                            onClick = { showRowMenu = false; onShareClick() },
                            modifier = Modifier.testTag("history_menu_share_${item.id}")
                        )
                        BouncyDropdownMenuItem(
                            text = { Text(stringResource(R.string.history_add_bookmark)) },
                            leadingIcon = { Icon(Icons.Filled.BookmarkAdd, null, Modifier.size(18.dp)) },
                            onClick = { showRowMenu = false; onBookmarkClick() },
                            modifier = Modifier.testTag("history_menu_bookmark_${item.id}")
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                        BouncyDropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.action_delete),
                                    color = MaterialTheme.colorScheme.error
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                showRowMenu = false
                                onDeleteClick()
                            },
                            modifier = Modifier.testTag("history_menu_delete_${item.id}")
                        )
                    }
                }
            }
        }
    }
}

private fun getHistoryTimeGroup(timestamp: Long): HistoryTimeGroup {
    val calNow = Calendar.getInstance()
    val calItem = Calendar.getInstance().apply { timeInMillis = timestamp }
    val diffYear = calNow.get(Calendar.YEAR) - calItem.get(Calendar.YEAR)
    val diffDays = calNow.get(Calendar.DAY_OF_YEAR) - calItem.get(Calendar.DAY_OF_YEAR)
    return when {
        diffYear == 0 && diffDays == 0 -> HistoryTimeGroup.TODAY
        diffYear == 0 && diffDays == 1 -> HistoryTimeGroup.YESTERDAY
        diffYear == 0 && diffDays in 2..7 -> HistoryTimeGroup.THIS_WEEK
        else -> HistoryTimeGroup.OLDER
    }
}

private fun formatHistoryTime(timestamp: Long): String {
    val diff = System.currentTimeMillis() - timestamp
    return when {
        diff < 60_000 -> "Just now"
        diff < 3_600_000 -> "${diff / 60_000}m ago"
        diff < 86_400_000 -> SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(timestamp))
        else -> SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(timestamp))
    }
}

private fun shareHistoryUrl(context: Context, title: String, url: String) {
    SystemWebViewEngine.sharePageUrl(context, title, url)
}
