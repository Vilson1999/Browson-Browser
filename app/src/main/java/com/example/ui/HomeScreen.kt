package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.model.BookmarkItem
import com.example.model.HistoryItem
import com.example.model.SpeedDialItem
import com.example.ui.components.BookmarkSection
import com.example.ui.components.FaviconImage
import com.example.ui.components.HomeSectionHeader
import com.example.ui.components.SearchSuggestionsDropdown
import com.example.ui.components.SpeedDialSection
import com.example.ui.components.TopAddressBar
import com.example.ui.components.extractDomain
import com.example.ui.components.faviconForUrl
import com.example.ui.theme.LocalAppTheme
import com.example.ui.theme.WallpaperStylePresets
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    searchQuery: String,
    speedDials: List<SpeedDialItem>,
    bookmarks: List<BookmarkItem>,
    onSearchQueryChange: (String) -> Unit,
    onSearchSubmit: (String) -> Unit,
    onSpeedDialClick: (SpeedDialItem) -> Unit,
    onEditSpeedDial: (SpeedDialItem) -> Unit,
    onRemoveSpeedDial: (String) -> Unit,
    onBookmarkClick: (BookmarkItem) -> Unit,
    onEditBookmark: (BookmarkItem) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onRemoveBookmark: (String) -> Unit,
    recentHistory: List<HistoryItem> = emptyList(),
    onHistoryItemClick: (HistoryItem) -> Unit = {},
    onOpenHistory: () -> Unit = {},
    showSpeedDials: Boolean = true,
    showBookmarks: Boolean = true,
    showRecent: Boolean = true,
    searchSuggestions: List<String> = emptyList(),
    searchSuggestionsEnabled: Boolean = true,
    onClearSuggestions: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val isSystemDark = isSystemInDarkTheme()
    val isDarkWallpaper = when (appTheme.wallpaperMode) {
        "LIGHT" -> false
        "DARK" -> true
        else -> appTheme.isDark || isSystemDark
    }
    val wallpaperPreset = WallpaperStylePresets.find { it.id == appTheme.wallpaperStyle } ?: WallpaperStylePresets.first()
    val wallpaperColors = if (isDarkWallpaper) wallpaperPreset.darkColors else wallpaperPreset.lightColors

    val isMaterialUi = appTheme.isMaterialDesignUi
    val homeBgModifier = when {
        appTheme.uiGradientBrush != null -> Modifier.background(appTheme.uiGradientBrush!!)
        !isMaterialUi -> Modifier.background(appTheme.background)
        !appTheme.isDark && !appTheme.isAmoled -> Modifier.background(Color(0xFFF8FAFC))
        else -> Modifier.background(Brush.verticalGradient(wallpaperColors))
    }

    val pages = remember(showSpeedDials, showBookmarks, showRecent) {
        buildList {
            if (showSpeedDials) add(0)
            if (showBookmarks) add(1)
            if (showRecent) add(2)
        }
    }
    val coroutineScope = rememberCoroutineScope()

    val visibleSuggestions = if (searchSuggestionsEnabled && searchQuery.isNotBlank()) searchSuggestions else emptyList()
    BackHandler(enabled = visibleSuggestions.isNotEmpty()) {
        onClearSuggestions()
    }

    Column(modifier = modifier.fillMaxSize().then(homeBgModifier)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(appTheme.searchBarBg)
        )

        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().weight(1f),
            contentAlignment = Alignment.TopCenter
        ) {
            val contentMaxWidth = if (maxWidth > 600.dp) 680.dp else maxWidth

            Column(
                modifier = Modifier
                    .widthIn(max = contentMaxWidth)
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(14.dp))

                TopAddressBar(
                    query = searchQuery,
                    onQueryChange = {
                        onSearchQueryChange(it)
                        if (it.isBlank()) onClearSuggestions()
                    },
                    onSubmit = {
                        onClearSuggestions()
                        onSearchSubmit(it)
                    },
                    modifier = Modifier.testTag("home_top_address_bar")
                )

                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    if (pages.isNotEmpty()) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Spacer(modifier = Modifier.height(14.dp))

                            key(pages) {
                                val pagerState = rememberPagerState(initialPage = 0, pageCount = { pages.size })

                                if (pages.size > 1) {
                                    HomeThreePillMenuBar(
                                        pages = pages,
                                        selectedIndex = pagerState.currentPage,
                                        onSelectIndex = { idx -> coroutineScope.launch { pagerState.animateScrollToPage(idx) } },
                                        isDark = appTheme.isDark || appTheme.isAmoled
                                    )

                                    Spacer(modifier = Modifier.height(14.dp))
                                }

                                HorizontalPager(
                                    state = pagerState,
                                    modifier = Modifier.fillMaxWidth().weight(1f),
                                    userScrollEnabled = pages.size > 1,
                                    beyondViewportPageCount = 1
                                ) { pageIdx ->
                                    val pageType = pages.getOrNull(pageIdx) ?: return@HorizontalPager
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .verticalScroll(rememberScrollState())
                                    ) {
                                        val pageTag = when (pageType) {
                                            0 -> "speed_dial_container"
                                            1 -> "bookmark_container"
                                            else -> "recent_websites_container"
                                        }
                                        val sectionContent: @Composable () -> Unit = {
                                            when (pageType) {
                                                0 -> SpeedDialSection(
                                                    items = speedDials,
                                                    onItemClick = onSpeedDialClick,
                                                    onEditClick = onEditSpeedDial,
                                                    onRemoveClick = onRemoveSpeedDial
                                                )
                                                1 -> BookmarkSection(
                                                    items = bookmarks,
                                                    onItemClick = onBookmarkClick,
                                                    onEditClick = onEditBookmark,
                                                    onDeleteClick = onDeleteBookmark,
                                                    onRemoveClick = onRemoveBookmark
                                                )
                                                else -> RecentVisitedIconsSection(
                                                    recentHistory = recentHistory,
                                                    onItemClick = onHistoryItemClick,
                                                    onOpenFullHistory = onOpenHistory
                                                )
                                            }
                                        }
                                        if (isMaterialUi) {
                                            Surface(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 4.dp)
                                                    .testTag(pageTag),
                                                shape = RoundedCornerShape(24.dp),
                                                color = appTheme.cardBg,
                                                border = androidx.compose.foundation.BorderStroke(1.dp, appTheme.cardBorder),
                                                tonalElevation = 2.dp,
                                                shadowElevation = 1.dp
                                            ) {
                                                Box(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                                                    sectionContent()
                                                }
                                            }
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 4.dp, vertical = 6.dp)
                                                    .testTag(pageTag)
                                            ) {
                                                sectionContent()
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(20.dp))
                                    }
                                }
                            }
                        }
                    }

                    SearchSuggestionsDropdown(
                        suggestions = visibleSuggestions,
                        onSuggestionClick = { suggestion ->
                            onClearSuggestions()
                            onSearchSubmit(suggestion)
                        },
                        onInsertSuggestion = { suggestion ->
                            onSearchQueryChange(suggestion)
                        },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 8.dp)
                            .zIndex(10f)
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeThreePillMenuBar(
    pages: List<Int>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    isDark: Boolean
) {
    val unselectedBg = if (isDark) Color(0xE6000000) else Color(0xFFE5E7EB)
    val unselectedText = if (isDark) Color(0xFFCBD5E1) else Color(0xFF475569)
    val unselectedBorder = if (isDark) Color(0x33FFFFFF) else Color(0xFFD1D5DB)

    Row(
        modifier = Modifier.fillMaxWidth().testTag("home_three_pill_menu_bar"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        pages.forEachIndexed { idx, pageType ->
            when (pageType) {
                0 -> NarrowPillItem(
                    title = "Speed Dial",
                    icon = Icons.Filled.Speed,
                    isSelected = selectedIndex == idx,
                    selectedTextColor = Color(0xFFDC2626),
                    selectedPillColor = if (isDark) Color(0xFF451111) else Color(0xFFFFE4E6),
                    selectedBorderColor = if (isDark) Color(0xFFEF4444).copy(alpha = 0.4f) else Color(0xFFFDA4AF),
                    unselectedBg = unselectedBg,
                    unselectedTextColor = unselectedText,
                    unselectedBorder = unselectedBorder,
                    onClick = { onSelectIndex(idx) },
                    testTag = "pill_menu_speed_dial",
                    modifier = Modifier.weight(1f)
                )
                1 -> NarrowPillItem(
                    title = "Bookmark",
                    icon = Icons.Filled.Bookmark,
                    isSelected = selectedIndex == idx,
                    selectedTextColor = Color(0xFF16A34A),
                    selectedPillColor = if (isDark) Color(0xFF0F391F) else Color(0xFFDCFCE7),
                    selectedBorderColor = if (isDark) Color(0xFF22C55E).copy(alpha = 0.4f) else Color(0xFF86EFAC),
                    unselectedBg = unselectedBg,
                    unselectedTextColor = unselectedText,
                    unselectedBorder = unselectedBorder,
                    onClick = { onSelectIndex(idx) },
                    testTag = "pill_menu_bookmark",
                    modifier = Modifier.weight(1f)
                )
                2 -> NarrowPillItem(
                    title = "Recent",
                    icon = Icons.Filled.History,
                    isSelected = selectedIndex == idx,
                    selectedTextColor = Color(0xFF2563EB),
                    selectedPillColor = if (isDark) Color(0xFF0C243B) else Color(0xFFDBEAFE),
                    selectedBorderColor = if (isDark) Color(0xFF3B82F6).copy(alpha = 0.4f) else Color(0xFF93C5FD),
                    unselectedBg = unselectedBg,
                    unselectedTextColor = unselectedText,
                    unselectedBorder = unselectedBorder,
                    onClick = { onSelectIndex(idx) },
                    testTag = "pill_menu_recent",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun NarrowPillItem(
    title: String,
    icon: ImageVector,
    isSelected: Boolean,
    selectedTextColor: Color,
    selectedPillColor: Color,
    selectedBorderColor: Color,
    unselectedBg: Color,
    unselectedTextColor: Color,
    unselectedBorder: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val animatedBg by animateColorAsState(if (isSelected) selectedPillColor else unselectedBg, tween(220), label = "pillBg")
    val animatedText by animateColorAsState(if (isSelected) selectedTextColor else unselectedTextColor, tween(220), label = "pillText")
    val animatedBorder by animateColorAsState(if (isSelected) selectedBorderColor else unselectedBorder, tween(220), label = "pillBorder")

    Surface(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .border(if (isSelected) 1.2.dp else 1.dp, animatedBorder, RoundedCornerShape(20.dp))
            .testTag(testTag),
        shape = RoundedCornerShape(20.dp),
        color = animatedBg,
        shadowElevation = if (isSelected) 2.dp else 0.dp
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = title, tint = animatedText, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = animatedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RecentVisitedIconsSection(
    recentHistory: List<HistoryItem>,
    onItemClick: (HistoryItem) -> Unit,
    onOpenFullHistory: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val isDark = appTheme.isDark || appTheme.isAmoled

    Column(modifier = Modifier.fillMaxWidth()) {
        HomeSectionHeader(
            icon = Icons.Filled.History,
            iconBg = if (appTheme.isAmoled) Color(0xFF0C243B) else if (isDark) Color(0xFF1E3A8A).copy(alpha = 0.35f) else Color(0xFFDBEAFE),
            iconTint = if (isDark) Color(0xFF60A5FA) else Color(0xFF2563EB),
            title = "Recent Visited",
            count = recentHistory.size,
            trailingActionText = if (recentHistory.isNotEmpty()) "History" else null,
            onTrailingClick = onOpenFullHistory
        )

        Spacer(modifier = Modifier.height(10.dp))

        if (recentHistory.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        shape = CircleShape,
                        color = if (isDark) Color(0xFF1E293B) else Color(0xFFF1F5F9),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.OpenInBrowser, contentDescription = null, tint = if (isDark) Color(0xFF64748B) else Color(0xFF94A3B8), modifier = Modifier.size(24.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("No recent websites visited yet", style = MaterialTheme.typography.bodyMedium, color = appTheme.onSurfaceVariant)
                    Text("Browse pages or search to see icons here", style = MaterialTheme.typography.labelSmall, color = appTheme.onSurfaceVariant.copy(alpha = 0.7f))
                }
            }
        } else {
            val uniqueHistory = recentHistory.distinctBy { it.url }.take(15)
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                uniqueHistory.chunked(5).forEach { rowItems ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        rowItems.forEach { item ->
                            RecentWebsiteIconItem(item = item, onClick = { onItemClick(item) }, modifier = Modifier.weight(1f))
                        }
                        repeat(5 - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentWebsiteIconItem(
    item: HistoryItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val host = extractDomain(item.url)
    val isDark = appTheme.isDark || appTheme.isAmoled
    val isMaterialUi = appTheme.isMaterialDesignUi

    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(if (isMaterialUi) 16.dp else 12.dp))
                .clickable(onClick = onClick)
                .then(if (isMaterialUi) Modifier.border(1.dp, appTheme.iconBorder, RoundedCornerShape(16.dp)) else Modifier)
                .testTag("recent_icon_${host.lowercase()}"),
            color = if (isMaterialUi) appTheme.iconBg else appTheme.surfaceVariant.copy(alpha = 0.5f),
            shape = RoundedCornerShape(if (isMaterialUi) 16.dp else 12.dp),
            shadowElevation = if (isMaterialUi) 2.dp else 0.dp
        ) {
            Box(modifier = Modifier.padding(8.dp), contentAlignment = Alignment.Center) {
                FaviconImage(
                    url = faviconForUrl(item.url, sizePx = 64),
                    contentDescription = "${item.title} Logo",
                    fallbackText = item.title.ifBlank { host }.take(1),
                    fallbackColor = if (isDark) Color(0xFF0F766E) else Color(0xFF14B8A6)
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = item.title.ifBlank { host },
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
