package com.example.ui.components

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BrowserTab
import com.example.ui.theme.EightyPercentWhite
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun TabsBottomSheet(
    tabs: List<BrowserTab>,
    incognitoTabs: List<BrowserTab>,
    isIncognitoMode: Boolean,
    activeTabId: String,
    showClosedTabPopup: Boolean,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: (Boolean) -> Unit,
    onToggleIncognito: (Boolean) -> Unit,
    onUndoCloseTab: () -> Unit,
    onDismissClosedTabPopup: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    isDarkTheme: Boolean = isSystemInDarkTheme(),
    tabPreviews: Map<String, Bitmap> = emptyMap(),
    showTabBarOverlay: Boolean = false,
    onToggleTabBarOverlay: () -> Unit = {},
    onCloseOtherTabs: (String) -> Unit = {},
    onCloseAllTabs: (Boolean) -> Unit = {}
) {
    BackHandler(onBack = onDismiss)

    val activeList = if (isIncognitoMode) incognitoTabs else tabs
    val listState = rememberLazyListState()
    var showTabMenu by remember { mutableStateOf(false) }

    val panelBgColor = if (isDarkTheme) Color(0xFF101411) else EightyPercentWhite
    val dragHandleColor = if (isDarkTheme) Color.White.copy(alpha = 0.35f) else Color(0xFF94A3B8)
    val pillContainerBg = if (isDarkTheme) Color(0xFF1E1E1E) else Color(0xFFE2E8F0)
    val pillContainerBorder = if (isDarkTheme) Color.White.copy(alpha = 0.18f) else Color(0xFFCBD5E1)
    val pillActiveBg = if (isDarkTheme) Color(0xFF2E2E2E) else Color(0xFFCBD5E1)
    val iconTintActive = if (isDarkTheme) Color.White else Color(0xFF0F172A)
    val iconTintInactive = if (isDarkTheme) Color(0xFF888888) else Color(0xFF64748B)
    val actionBtnTint = if (isDarkTheme) Color.White else Color(0xFF1E293B)

    LaunchedEffect(activeTabId, isIncognitoMode, activeList.size) {
        val selectedIndex = activeList.indexOfFirst { it.id == activeTabId }
        if (selectedIndex >= 0) listState.animateScrollToItem(selectedIndex)
    }

    LaunchedEffect(showClosedTabPopup) {
        if (showClosedTabPopup) {
            delay(4000)
            onDismissClosedTabPopup()
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val panelHeight = (maxHeight * 0.44f).coerceAtLeast(290.dp)
        val cardWidth = if (maxWidth > 100.dp) (maxWidth - 36.dp) / 2.25f else 140.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.28f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() }
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(panelHeight)
                .align(Alignment.BottomCenter)
                .shadow(16.dp, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .pointerInput(Unit) {
                    detectVerticalDragGestures { _, dragAmount -> if (dragAmount > 20) onDismiss() }
                }
                .testTag("tabs_menu_panel"),
            color = panelBgColor,
            tonalElevation = 6.dp
        ) {
            Box(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(top = 8.dp, bottom = 6.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp), contentAlignment = Alignment.Center) {
                        Box(modifier = Modifier.width(38.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(dragHandleColor))
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val headerText = if (isIncognitoMode) {
                            "${stringResource(R.string.tabs_incognito_title)} (${activeList.size})"
                        } else {
                            "${stringResource(R.string.tabs_sheet_title)} (${activeList.size})"
                        }
                        Text(
                            text = headerText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = iconTintActive,
                            modifier = Modifier.testTag("tabs_sheet_header_count")
                        )

                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onToggleTabBarOverlay() }
                                .testTag("tabs_sheet_overlay_toggle"),
                            color = if (showTabBarOverlay) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else pillContainerBg,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                1.dp,
                                if (showTabBarOverlay) MaterialTheme.colorScheme.primary else pillContainerBorder
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ViewAgenda,
                                    contentDescription = stringResource(R.string.tabs_tab_bar_toggle),
                                    tint = if (showTabBarOverlay) MaterialTheme.colorScheme.primary else iconTintInactive,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = stringResource(R.string.tabs_tab_bar_toggle),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (showTabBarOverlay) MaterialTheme.colorScheme.primary else iconTintActive
                                )
                            }
                        }
                    }

                    val isSingleTab = activeList.size <= 1
                    Box(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentAlignment = if (isSingleTab) Alignment.Center else Alignment.CenterStart
                    ) {
                        if (activeList.isEmpty() && isIncognitoMode) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.VisibilityOff,
                                    contentDescription = null,
                                    tint = Color(0xFFCE93D8),
                                    modifier = Modifier.size(30.dp)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "No incognito tabs open",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = iconTintActive
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = { onNewTab(true) },
                                    modifier = Modifier.testTag("tabs_empty_new_incognito_btn")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Open Incognito Tab", fontSize = 12.sp)
                                }
                            }
                        } else {
                            LazyRow(
                                state = listState,
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (isSingleTab) Arrangement.Center else Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp)
                            ) {
                                items(activeList, key = { it.id }) { tab ->
                                    TabPosterView(
                                        tab = tab,
                                        isSelected = tab.id == activeTabId,
                                        cardWidth = cardWidth,
                                        previewBitmap = tabPreviews[tab.id],
                                        onClick = { onSelectTab(tab.id) },
                                        onClose = { onCloseTab(tab.id) },
                                        modifier = Modifier.testTag("tab_poster_${tab.id}")
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .height(40.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(pillContainerBg)
                                .border(1.dp, pillContainerBorder, RoundedCornerShape(20.dp))
                                .padding(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                modifier = Modifier.size(36.dp).clip(CircleShape).clickable { onToggleIncognito(false) },
                                color = if (!isIncognitoMode) pillActiveBg else Color.Transparent,
                                shape = CircleShape
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.Tab, contentDescription = "Normal Tabs", tint = if (!isIncognitoMode) iconTintActive else iconTintInactive, modifier = Modifier.size(19.dp))
                                }
                            }
                            Spacer(modifier = Modifier.width(2.dp))
                            Surface(
                                modifier = Modifier.size(36.dp).clip(CircleShape).clickable { onToggleIncognito(true) },
                                color = if (isIncognitoMode) pillActiveBg else Color.Transparent,
                                shape = CircleShape
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.VisibilityOff, contentDescription = "Incognito Tabs", tint = if (isIncognitoMode) Color(0xFFCE93D8) else iconTintInactive, modifier = Modifier.size(19.dp))
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(Color(0xFF9C27B0), Color(0xFF673AB7))))
                                .clickable { onNewTab(isIncognitoMode) }
                                .testTag("tab_menu_add_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "New Tab", tint = Color.White, modifier = Modifier.size(28.dp))
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(pillContainerBg)
                                    .border(1.dp, pillContainerBorder, CircleShape)
                                    .clickable { onUndoCloseTab() }
                                    .testTag("tab_menu_undo_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo Closed Tab", tint = actionBtnTint, modifier = Modifier.size(19.dp))
                            }

                            Box {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(pillContainerBg)
                                        .border(1.dp, pillContainerBorder, CircleShape)
                                        .clickable { showTabMenu = true }
                                        .testTag("tab_menu_more_btn"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Filled.MoreVert, contentDescription = "Options", tint = actionBtnTint, modifier = Modifier.size(19.dp))
                                }
                                DropdownMenu(expanded = showTabMenu, onDismissRequest = { showTabMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text("New Normal Tab") },
                                        onClick = { showTabMenu = false; onNewTab(false) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("New Incognito Tab") },
                                        onClick = { showTabMenu = false; onNewTab(true) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (showTabBarOverlay) "Hide Tab Bar Overlay" else "Show Tab Bar Overlay") },
                                        onClick = { showTabMenu = false; onToggleTabBarOverlay() }
                                    )
                                    if (activeList.size > 1) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.tabs_close_others)) },
                                            onClick = { showTabMenu = false; onCloseOtherTabs(activeTabId) }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Close Current Tab") },
                                        onClick = { showTabMenu = false; onCloseTab(activeTabId) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.tabs_close_all)) },
                                        onClick = { showTabMenu = false; onCloseAllTabs(isIncognitoMode) }
                                    )
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = showClosedTabPopup,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 60.dp)
                ) {
                    Surface(
                        modifier = Modifier.shadow(8.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)),
                        color = MaterialTheme.colorScheme.inverseSurface,
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Tab closed", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.inverseOnSurface)
                            Button(
                                onClick = onUndoCloseTab,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF9C27B0), contentColor = Color.White),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text("Undo", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabPosterView(
    tab: BrowserTab,
    isSelected: Boolean,
    cardWidth: Dp,
    previewBitmap: Bitmap?,
    onClick: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    val offsetY = remember { Animatable(0f) }
    var isDismissed by remember { mutableStateOf(false) }
    if (isDismissed) return

    val faviconUrl = faviconForUrl(tab.url)
    val selectedBorderBrush = Brush.sweepGradient(listOf(Color(0xFF9C27B0), Color(0xFF3F51B5), Color(0xFF2196F3), Color(0xFF9C27B0)))

    Box(
        modifier = modifier
            .width(cardWidth)
            .fillMaxHeight()
            .offset { IntOffset(0, offsetY.value.roundToInt()) }
            .pointerInput(tab.id) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        coroutineScope.launch {
                            if (offsetY.value < -80f) {
                                offsetY.animateTo(-400f, tween(180))
                                isDismissed = true
                                onClose()
                            } else {
                                offsetY.animateTo(0f, tween(120))
                            }
                        }
                    },
                    onDragCancel = { coroutineScope.launch { offsetY.animateTo(0f) } },
                    onVerticalDrag = { _, dragAmount ->
                        if (dragAmount < 0 || offsetY.value < 0) coroutineScope.launch { offsetY.snapTo(offsetY.value + dragAmount) }
                    }
                )
            }
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(18.dp))
                .border(
                    width = if (isSelected) 2.5.dp else 1.dp,
                    brush = if (isSelected) selectedBorderBrush else Brush.linearGradient(
                        listOf(MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    ),
                    shape = RoundedCornerShape(18.dp)
                )
                .clickable(onClick = onClick),
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(18.dp),
            shadowElevation = if (isSelected) 6.dp else 2.dp
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        FaviconImage(
                            url = faviconUrl,
                            contentDescription = "${tab.title} Icon",
                            fallbackText = tab.title,
                            fallbackColor = Color.Transparent,
                            iconSize = 18.dp,
                            modifier = Modifier.clip(RoundedCornerShape(4.dp)),
                            fallback = {
                                Icon(Icons.Filled.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        val displayName = if (tab.isHome || tab.url.isBlank()) "New Tab" else extractDomain(tab.url).ifBlank { tab.title }
                        Text(displayName, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                            .clickable {
                                coroutineScope.launch {
                                    offsetY.animateTo(-400f, tween(180))
                                    isDismissed = true
                                    onClose()
                                }
                            }
                            .testTag("tab_close_${tab.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close Tab", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    if (tab.isHome || tab.url.isBlank()) {
                        HomeScreenPreview()
                    } else {
                        WebsitePreview(tab = tab, previewBitmap = previewBitmap)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeScreenPreview() {
    Column(
        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surface).padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(modifier = Modifier.fillMaxWidth().height(16.dp), shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
            Row(modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(9.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Box(modifier = Modifier.fillMaxWidth(0.55f).height(3.dp).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f), RoundedCornerShape(2.dp)))
            }
        }
        listOf(
            listOf(0xFF4285F4, 0xFFFF0000, 0xFF2D3748, 0xFF181717, 0xFFFF4500),
            listOf(0xFF3DDC84, 0xFF0A9928, 0xFFFF6600, 0xFF6366F1, 0xFF06B6D4)
        ).forEach { palette ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                palette.forEach { Box(modifier = Modifier.size(13.dp).clip(RoundedCornerShape(4.dp)).background(Color(it))) }
            }
        }
    }
}

@Composable
private fun WebsitePreview(
    tab: BrowserTab,
    previewBitmap: Bitmap? = null
) {
    val domain = extractDomain(tab.url).ifBlank { tab.title }
    if (previewBitmap != null) {
        val imageBitmap = remember(previewBitmap) { previewBitmap.asImageBitmap() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surface)
                .testTag("tab_preview_page_${tab.id}")
        ) {
            Image(
                bitmap = imageBitmap,
                contentDescription = "${tab.title.ifBlank { domain }} page preview",
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                filterQuality = FilterQuality.Medium,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("tab_preview_image_${tab.id}")
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.62f))
                        )
                    )
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Text(
                    text = tab.title.ifBlank { domain },
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(8.dp)
                .testTag("tab_preview_page_${tab.id}"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                FaviconImage(
                    url = faviconForUrl(tab.url),
                    contentDescription = null,
                    fallbackText = tab.title,
                    fallbackColor = Color.Transparent,
                    iconSize = 26.dp,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)),
                    fallback = {
                        Icon(
                            Icons.Filled.Language,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = tab.title.ifEmpty { domain },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
