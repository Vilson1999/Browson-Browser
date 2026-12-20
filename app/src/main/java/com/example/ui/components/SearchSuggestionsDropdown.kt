package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BookmarkItem
import com.example.model.HistoryItem
import com.example.model.SpeedDialItem
import com.example.ui.theme.LocalAppTheme
import com.example.webview.SystemWebViewEngine

@Composable
fun SearchSuggestionsDropdown(
    suggestions: List<String>,
    onSuggestionClick: (String) -> Unit,
    onInsertSuggestion: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current

    AnimatedVisibility(
        visible = suggestions.isNotEmpty(),
        enter = appTheme.panelEnterTransition(140),
        exit = appTheme.panelExitTransition(100),
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("search_suggestions_container"),
            shape = RoundedCornerShape(16.dp),
            color = appTheme.cardBg,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            border = BorderStroke(1.dp, appTheme.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                suggestions.forEachIndexed { index, suggestion ->
                    val isWebsite = SystemWebViewEngine.isValidWebsite(suggestion)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .bouncyClickable(pressedScale = 0.97f) { onSuggestionClick(suggestion) }
                            .padding(start = 14.dp, end = 4.dp)
                            .testTag("search_suggestion_item_$index"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isWebsite) Icons.Filled.Public else Icons.Filled.Search,
                            contentDescription = null,
                            tint = if (isWebsite) appTheme.primary else appTheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = suggestion,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = appTheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        BouncyIconButton(
                            onClick = { onInsertSuggestion(suggestion) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("search_suggestion_insert_$index")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NorthWest,
                                contentDescription = stringResource(R.string.action_insert_suggestion),
                                tint = appTheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (index < suggestions.lastIndex) {
                        HorizontalDivider(
                            color = appTheme.cardBorder.copy(alpha = 0.6f),
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RecentSearchesDropdown(
    visible: Boolean,
    recentSearches: List<String>,
    onSearchClick: (String) -> Unit,
    onInsertSearch: (String) -> Unit,
    onRemoveSearch: (String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current

    AnimatedVisibility(
        visible = visible && recentSearches.isNotEmpty(),
        enter = appTheme.panelEnterTransition(140),
        exit = appTheme.panelExitTransition(100),
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("recent_searches_container"),
            shape = RoundedCornerShape(16.dp),
            color = appTheme.cardBg,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            border = BorderStroke(1.dp, appTheme.cardBorder)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Recent Searches (${recentSearches.size})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = appTheme.onSurfaceVariant
                    )
                }
                HorizontalDivider(color = appTheme.cardBorder.copy(alpha = 0.6f))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    recentSearches.forEachIndexed { index, query ->
                        val isWebsite = SystemWebViewEngine.isValidWebsite(query)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .bouncyClickable(pressedScale = 0.97f) { onSearchClick(query) }
                                .padding(start = 14.dp, end = 4.dp)
                                .testTag("recent_search_item_$index"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isWebsite) Icons.Filled.Public else Icons.Filled.History,
                                contentDescription = null,
                                tint = if (isWebsite) appTheme.primary else appTheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = query,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = appTheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            BouncyIconButton(
                                onClick = { onInsertSearch(query) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("recent_search_insert_$index")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.NorthWest,
                                    contentDescription = stringResource(R.string.action_insert_suggestion),
                                    tint = appTheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            BouncyIconButton(
                                onClick = { onRemoveSearch(query) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("recent_search_remove_$index")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Remove recent search",
                                    tint = appTheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                        if (index < recentSearches.lastIndex) {
                            HorizontalDivider(
                                color = appTheme.cardBorder.copy(alpha = 0.5f),
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        }
                    }
                }
                HorizontalDivider(color = appTheme.cardBorder.copy(alpha = 0.6f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .bouncyClickable(pressedScale = 0.98f) { onClearAll() }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("recent_searches_clear_btn"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteSweep,
                        contentDescription = null,
                        tint = appTheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.recent_searches_clear_all),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = appTheme.primary
                    )
                }
            }
        }
    }
}

enum class HomeUrlSuggestionSource {
    SPEED_DIAL,
    BOOKMARK,
    RECENT
}

data class HomeUrlSuggestionItem(
    val key: String,
    val url: String,
    val title: String,
    val source: HomeUrlSuggestionSource,
    val visual: HomeTileVisualData,
    val speedDial: SpeedDialItem? = null,
    val bookmark: BookmarkItem? = null,
    val historyItem: HistoryItem? = null
)

private fun normalizeUrlForSuggestionDedup(rawUrl: String): String {
    return rawUrl.trim()
        .lowercase()
        .removePrefix("https://")
        .removePrefix("http://")
        .removePrefix("www.")
        .trimEnd('/')
}

fun buildHomeUrlIconSuggestions(
    query: String,
    speedDials: List<SpeedDialItem>,
    bookmarks: List<BookmarkItem>,
    recentHistory: List<HistoryItem>,
    isDark: Boolean,
    maxItems: Int = 12
): List<HomeUrlSuggestionItem> {
    val needle = query.trim().lowercase()
    if (needle.isEmpty() || maxItems <= 0) return emptyList()

    val seen = HashSet<String>()
    val result = ArrayList<HomeUrlSuggestionItem>(maxItems)

    fun matches(title: String, url: String): Boolean {
        val domain = extractDomain(url).lowercase()
        return title.lowercase().contains(needle) ||
            url.lowercase().contains(needle) ||
            domain.contains(needle)
    }

    for (sd in speedDials) {
        if (result.size >= maxItems) break
        if (sd.url.isBlank() || !matches(sd.title, sd.url)) continue
        val norm = normalizeUrlForSuggestionDedup(sd.url)
        if (seen.add(norm)) {
            result.add(
                HomeUrlSuggestionItem(
                    key = "sd:${sd.id}",
                    url = sd.url,
                    title = sd.title.ifBlank { extractDomain(sd.url) },
                    source = HomeUrlSuggestionSource.SPEED_DIAL,
                    visual = sd.toTileVisual(),
                    speedDial = sd
                )
            )
        }
    }

    for (bm in bookmarks) {
        if (result.size >= maxItems) break
        if (bm.url.isBlank() || !matches(bm.title, bm.url)) continue
        val norm = normalizeUrlForSuggestionDedup(bm.url)
        if (seen.add(norm)) {
            result.add(
                HomeUrlSuggestionItem(
                    key = "bm:${bm.id}",
                    url = bm.url,
                    title = bm.title.ifBlank { extractDomain(bm.url) },
                    source = HomeUrlSuggestionSource.BOOKMARK,
                    visual = bm.toTileVisual(),
                    bookmark = bm
                )
            )
        }
    }

    for (item in recentHistory) {
        if (result.size >= maxItems) break
        if (item.url.isBlank() || !matches(item.title, item.url)) continue
        val norm = normalizeUrlForSuggestionDedup(item.url)
        if (seen.add(norm)) {
            val host = extractDomain(item.url)
            result.add(
                HomeUrlSuggestionItem(
                    key = "rc:${item.id}",
                    url = item.url,
                    title = item.title.ifBlank { host },
                    source = HomeUrlSuggestionSource.RECENT,
                    visual = item.toTileVisual(isDark),
                    historyItem = item
                )
            )
        }
    }

    return result
}

@Composable
fun HomeUrlIconSuggestionsRow(
    items: List<HomeUrlSuggestionItem>,
    onItemClick: (HomeUrlSuggestionItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current

    AnimatedVisibility(
        visible = items.isNotEmpty(),
        enter = appTheme.panelEnterTransition(140),
        exit = appTheme.panelExitTransition(100),
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_url_icon_suggestions_row"),
            shape = RoundedCornerShape(16.dp),
            color = appTheme.cardBg,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            border = BorderStroke(1.dp, appTheme.cardBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                items.forEachIndexed { index, item ->
                    val itemColor = Color(item.visual.colorHex)
                    val sourceLabel = when (item.source) {
                        HomeUrlSuggestionSource.SPEED_DIAL -> "Speed Dial"
                        HomeUrlSuggestionSource.BOOKMARK -> "Bookmark"
                        HomeUrlSuggestionSource.RECENT -> "Recent"
                    }
                    val tileShape = RoundedCornerShape(appTheme.iconContainerCornerRadius)
                    val tileBg = if (appTheme.usesExpressiveTiles) {
                        itemColor.copy(alpha = if (appTheme.isDark) 0.18f else 0.10f)
                    } else {
                        appTheme.surfaceVariant
                    }
                    val tileBorder = if (appTheme.usesExpressiveTiles) {
                        itemColor.copy(alpha = 0.28f)
                    } else {
                        appTheme.cardBorder
                    }

                    Column(
                        modifier = Modifier
                            .width(60.dp)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .bouncyClickable(pressedScale = 0.90f) { onItemClick(item) }
                            .padding(vertical = 2.dp, horizontal = 2.dp)
                            .semantics { contentDescription = "${item.title} ($sourceLabel)" }
                            .testTag("home_url_icon_suggestion_$index"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(tileShape)
                                .background(tileBg)
                                .border(1.dp, tileBorder, tileShape)
                                .padding(4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            FaviconImage(
                                url = item.visual.faviconUrl,
                                contentDescription = null,
                                fallbackText = item.visual.initial,
                                fallbackColor = itemColor,
                                iconSize = 32.dp
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = item.title,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = appTheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

