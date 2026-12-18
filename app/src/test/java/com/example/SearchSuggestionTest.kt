package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.model.BookmarkItem
import com.example.model.HistoryItem
import com.example.model.SpeedDialItem
import com.example.network.SearchSettingsStore
import com.example.network.SearchSuggestionService
import com.example.ui.BrowserScreen
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.HomeScreen
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import com.example.ui.components.HomeUrlSuggestionSource
import com.example.ui.components.buildHomeUrlIconSuggestions
import com.example.ui.theme.BrowsonTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SearchSuggestionTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        SearchSettingsStore.init(context)
        SearchSettingsStore.setSuggestionsEnabled(true)
    }

    @Test
    fun `parseGoogleSuggestions extracts deduplicated strings and handles invalid json`() {
        val validJson = """["kotlin",["kotlin coroutines","Kotlin Coroutines","kotlin flow","  ","kotlin multiplatform"]]"""
        assertEquals(
            listOf("kotlin coroutines", "kotlin flow", "kotlin multiplatform"),
            SearchSuggestionService.parseGoogleSuggestions(validJson)
        )
        assertEquals(emptyList<String>(), SearchSuggestionService.parseGoogleSuggestions(""))
        assertEquals(emptyList<String>(), SearchSuggestionService.parseGoogleSuggestions("not-json"))
        assertEquals(emptyList<String>(), SearchSuggestionService.parseGoogleSuggestions("""["only_one"]"""))
    }

    @Test
    fun `fetchSuggestions sends OkHttp request to Google suggest endpoint and parses response`() = runTest {
        var capturedRequest: Request? = null
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                capturedRequest = chain.request()
                val body = """["android",["android studio","android jetpack compose","android developers"]]"""
                    .toResponseBody("application/json".toMediaType())
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body)
                    .build()
            }
            .build()

        val service = SearchSuggestionService(client = client)
        val results = service.fetchSuggestions("android")

        assertEquals(
            listOf("android studio", "android jetpack compose", "android developers"),
            results
        )
        assertEquals("suggestqueries.google.com", capturedRequest?.url?.host)
        assertEquals("/complete/search", capturedRequest?.url?.encodedPath)
        assertEquals("firefox", capturedRequest?.url?.queryParameter("client"))
        assertEquals("android", capturedRequest?.url?.queryParameter("q"))
    }

    @Test
    fun `fetchSuggestions returns empty list on HTTP error or blank query`() = runTest {
        var called = false
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                called = true
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(503)
                    .message("Service Unavailable")
                    .body("".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
            .build()

        val service = SearchSuggestionService(client = client)
        assertEquals(emptyList<String>(), service.fetchSuggestions("   "))
        assertFalse(called)
        assertEquals(emptyList<String>(), service.fetchSuggestions("compose"))
        assertTrue(called)
    }

    @Test
    fun `viewmodel fetches suggestions when enabled and clears or suppresses when disabled`() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(testDispatcher)
        try {
            var requestCount = 0
            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    requestCount++
                    val q = chain.request().url.queryParameter("q").orEmpty()
                    val body = """["$q",["$q tutorial","$q docs"]]"""
                        .toResponseBody("application/json".toMediaType())
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(body)
                        .build()
                }
                .build()

            val viewModel = BrowserViewModel(
                suggestionService = SearchSuggestionService(client = client, ioDispatcher = testDispatcher),
                suggestionDebounceMs = 0L
            )

            viewModel.updateSearchInput("compose")
            val deadlineMs = System.currentTimeMillis() + 3000L
            while (viewModel.uiState.value.searchSuggestions.isEmpty() && System.currentTimeMillis() < deadlineMs) {
                advanceUntilIdle()
                if (viewModel.uiState.value.searchSuggestions.isEmpty()) {
                    Thread.sleep(10)
                }
            }
            advanceUntilIdle()
            assertEquals(listOf("compose tutorial", "compose docs"), viewModel.uiState.value.searchSuggestions)
            assertEquals(1, requestCount)

            // Turning suggestions Off clears active list and blocks new fetches
            viewModel.setSearchSuggestionsEnabled(false)
            assertFalse(viewModel.uiState.value.searchSuggestionsEnabled)
            assertEquals(emptyList<String>(), viewModel.uiState.value.searchSuggestions)
            assertFalse(SearchSettingsStore.isSuggestionsEnabled())

            viewModel.updateSearchInput("kotlin")
            advanceUntilIdle()
            Thread.sleep(20)
            advanceUntilIdle()
            assertEquals(emptyList<String>(), viewModel.uiState.value.searchSuggestions)
            assertEquals(1, requestCount)

            // Reloading persisted prefs preserves disabled state
            val reloadedVm = BrowserViewModel(
                suggestionService = SearchSuggestionService(client = client, ioDispatcher = testDispatcher),
                suggestionDebounceMs = 0L
            )
            reloadedVm.loadPersistedSearchSettings()
            assertFalse(reloadedVm.uiState.value.searchSuggestionsEnabled)

            // Resetting all settings re-enables search suggestions
            reloadedVm.resetAllSettings()
            assertTrue(reloadedVm.uiState.value.searchSuggestionsEnabled)
            assertTrue(SearchSettingsStore.isSuggestionsEnabled())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `home screen renders suggestions dropdown and handles tap and insert actions`() {
        var query by mutableStateOf("jetpack")
        var submitted by mutableStateOf<String?>(null)
        var enabled by mutableStateOf(true)
        val suggestions = listOf("jetpack compose", "jetpack navigation")

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                HomeScreen(
                    searchQuery = query,
                    speedDials = emptyList(),
                    bookmarks = emptyList(),
                    onSearchQueryChange = { query = it },
                    onSearchSubmit = { submitted = it },
                    onSpeedDialClick = {},
                    onEditSpeedDial = {},
                    onRemoveSpeedDial = {},
                    onBookmarkClick = {},
                    onEditBookmark = {},
                    onDeleteBookmark = {},
                    onRemoveBookmark = {},
                    searchSuggestions = suggestions,
                    searchSuggestionsEnabled = enabled
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("search_suggestions_container").assertIsDisplayed()
        composeRule.onNodeWithText("jetpack compose").assertIsDisplayed()
        composeRule.onNodeWithText("jetpack navigation").assertIsDisplayed()

        // Tapping insert arrow populates the bar without submitting
        composeRule.onNodeWithTag("search_suggestion_insert_1").performClick()
        assertEquals("jetpack navigation", query)
        assertEquals(null, submitted)

        // Tapping suggestion item submits it
        composeRule.onNodeWithTag("search_suggestion_item_0").performClick()
        assertEquals("jetpack compose", submitted)

        // Disabling suggestions hides the dropdown immediately
        enabled = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("search_suggestions_container").assertDoesNotExist()
    }

    @Test
    fun `browser screen shows suggestions while editing address bar`() {
        var queriedForSuggestions by mutableStateOf("")
        val suggestions = listOf("kotlin flow", "kotlin coroutines")

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                BrowserScreen(
                    url = "https://example.com",
                    onNavigationUpdate = { _, _, _, _, _ -> },
                    onClose = {},
                    searchSuggestionsEnabled = true,
                    searchSuggestions = suggestions,
                    onSuggestionQueryChange = { queriedForSuggestions = it }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("search_suggestions_container").assertDoesNotExist()

        composeRule.onNodeWithTag("browser_address_display").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("browser_address_input").performTextReplacement("kotlin")
        composeRule.waitForIdle()

        assertEquals("kotlin", queriedForSuggestions)
        composeRule.onNodeWithTag("search_suggestions_container").assertIsDisplayed()
        composeRule.onNodeWithText("kotlin flow").assertIsDisplayed()
    }

    @Test
    fun `search settings folder displays and toggles search suggestions switch`() {
        var suggestionsEnabled by mutableStateOf(true)

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    uiState = BrowserUiState(searchSuggestionsEnabled = suggestionsEnabled),
                    onBack = {},
                    onThemeModeChange = {},
                    onToggleMaterialDesignUi = {},
                    onToggleReduceAnimations = {},
                    onAnimationScaleChange = {},
                    onDefaultSearchEngineChange = {},
                    onToggleSearchSuggestions = { suggestionsEnabled = it },
                    onToggleSpeedDialsOnHome = {},
                    onToggleBookmarksOnHome = {},
                    onToggleRecentOnHome = {},
                    onRemoveTool = {},
                    onAddTool = {},
                    onMoveTool = { _, _ -> },
                    onResetTools = {},
                    onRemoveToolbarTool = { true },
                    onAddToolbarTool = { true },
                    onMoveToolbarTool = { _, _ -> },
                    onResetToolbar = {},
                    onOpenBookmarks = {},
                    onOpenDownloads = {},
                    onClearCompletedDownloads = {},
                    onClearAllDownloads = {},
                    onSelectUiGradient = {},
                    onSelectNormalColor = {},
                    onResetColor = {},
                    onToggleDesktopMode = {},
                    onToggleJavaScript = {},
                    onToggleBlockThirdPartyCookies = {},
                    onToggleAdBlock = {},
                    onDnsProviderChange = {},
                    onToggleSafeBrowsing = {},
                    onToggleHttpsOnly = {},
                    onToggleForceDarkWeb = {},
                    onTextZoomChange = {},
                    onToggleFullscreen = {},
                    onClearBrowsingData = {},
                    onResetAllSettings = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_menu_search"))
        composeRule.onNodeWithTag("settings_menu_search").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_search").assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_search_suggestions").assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_search_suggestions").performClick()
        assertFalse(suggestionsEnabled)
    }

    @Test
    fun `clicking addressbar at home lists all recent searches and supports click remove and clear`() {
        var submitted: String? = null
        var removed: String? = null
        var cleared = false

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                HomeScreen(
                    searchQuery = "",
                    speedDials = emptyList(),
                    bookmarks = emptyList(),
                    onSearchQueryChange = {},
                    onSearchSubmit = { submitted = it },
                    onSpeedDialClick = {},
                    onEditSpeedDial = {},
                    onRemoveSpeedDial = {},
                    onBookmarkClick = {},
                    onEditBookmark = {},
                    onDeleteBookmark = {},
                    onRemoveBookmark = {},
                    recentSearches = listOf("jetpack compose", "kotlin coroutines"),
                    onRemoveRecentSearch = { removed = it },
                    onClearRecentSearches = { cleared = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("recent_searches_container").assertDoesNotExist()

        composeRule.onNodeWithTag("address_bar_input").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("recent_searches_container").assertIsDisplayed()
        composeRule.onNodeWithText("jetpack compose").assertIsDisplayed()
        composeRule.onNodeWithText("kotlin coroutines").assertIsDisplayed()

        composeRule.onNodeWithTag("recent_search_remove_1").performClick()
        assertEquals("kotlin coroutines", removed)

        val lastItemBounds = composeRule.onNodeWithTag("recent_search_item_1").getUnclippedBoundsInRoot()
        val clearBtnBounds = composeRule.onNodeWithTag("recent_searches_clear_btn").getUnclippedBoundsInRoot()
        assertTrue(
            "Expected Clear All button (${clearBtnBounds.top}) at bottom below last search item (${lastItemBounds.bottom})",
            clearBtnBounds.top >= lastItemBounds.bottom - 1.dp
        )

        composeRule.onNodeWithTag("recent_searches_clear_btn").performClick()
        assertTrue(cleared)

        composeRule.onNodeWithTag("recent_search_item_0").performClick()
        composeRule.waitForIdle()
        assertEquals("jetpack compose", submitted)
        composeRule.onNodeWithTag("recent_searches_container").assertDoesNotExist()
    }

    @Test
    fun `home screen shows copy url below address bar and recent searches below copy url`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Copied URL", "https://kotlinlang.org/docs"))

        var query by mutableStateOf("")
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                HomeScreen(
                    searchQuery = query,
                    speedDials = emptyList(),
                    bookmarks = emptyList(),
                    onSearchQueryChange = { query = it },
                    onSearchSubmit = {},
                    onSpeedDialClick = {},
                    onEditSpeedDial = {},
                    onRemoveSpeedDial = {},
                    onBookmarkClick = {},
                    onEditBookmark = {},
                    onDeleteBookmark = {},
                    onRemoveBookmark = {},
                    recentSearches = listOf("android compose", "material 3")
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("address_bar_input").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_paste_and_go_btn").assertIsDisplayed()
        composeRule.onNodeWithText("Paste & Go").assertDoesNotExist()
        composeRule.onNodeWithText("Paste and Go").assertDoesNotExist()
        composeRule.onNodeWithTag("recent_searches_container").assertIsDisplayed()

        val addressBounds = composeRule.onNodeWithTag("home_top_address_bar").getUnclippedBoundsInRoot()
        val copyUrlBounds = composeRule.onNodeWithTag("home_paste_and_go_btn").getUnclippedBoundsInRoot()
        val recentBounds = composeRule.onNodeWithTag("recent_searches_container").getUnclippedBoundsInRoot()

        assertTrue(copyUrlBounds.top >= addressBounds.bottom)
        assertTrue(recentBounds.top >= copyUrlBounds.bottom)

        composeRule.onNodeWithTag("home_paste_insert_btn").performClick()
        composeRule.waitForIdle()
        assertEquals("https://kotlinlang.org/docs", query)
    }

    @Test
    fun `browser screen shows copy url and recent searches with bottom clear all when clicking address bar`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Copied URL", "https://developer.android.com"))

        var recent by mutableStateOf(listOf("jetpack compose", "kotlin flow"))
        var recorded: String? = null

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                BrowserScreen(
                    url = "https://example.com",
                    onNavigationUpdate = { _, _, _, _, _ -> },
                    onClose = {},
                    recentSearches = recent,
                    onRemoveRecentSearch = { q -> recent = recent.filterNot { it == q } },
                    onClearRecentSearches = { recent = emptyList() },
                    onRecordRecentSearch = { recorded = it }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("recent_searches_container").assertDoesNotExist()

        composeRule.onNodeWithTag("browser_address_display").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("browser_paste_and_go_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("recent_searches_container").assertDoesNotExist()
        composeRule.onNodeWithTag("recent_searches_clear_btn").assertDoesNotExist()
    }

    @Test
    fun `viewmodel records deduplicated recent searches and skips incognito`() {
        val vm = BrowserViewModel()
        vm.submitSearch("android compose")
        vm.submitSearch("kotlin flow")
        vm.submitSearch("Android Compose")

        assertEquals(listOf("Android Compose", "kotlin flow"), vm.uiState.value.recentSearches)

        vm.setIncognitoMode(true)
        vm.submitSearch("secret query")
        assertEquals(listOf("Android Compose", "kotlin flow"), vm.uiState.value.recentSearches)

        vm.removeRecentSearch("kotlin flow")
        assertEquals(listOf("Android Compose"), vm.uiState.value.recentSearches)

        vm.clearRecentSearches()
        assertTrue(vm.uiState.value.recentSearches.isEmpty())
    }

    @Test
    fun `buildHomeUrlIconSuggestions prioritizes speed dial then bookmark then recent and deduplicates urls`() {
        val speedDials = listOf(
            SpeedDialItem(id = "sd1", title = "GitHub", url = "https://github.com", initial = "G", colorHex = 0xFF24292EL)
        )
        val bookmarks = listOf(
            BookmarkItem(id = "bm1", title = "GitHub Dup", url = "https://www.github.com/", initial = "G", colorHex = 0xFF24292EL),
            BookmarkItem(id = "bm2", title = "GitLab", url = "https://gitlab.com/explore", initial = "L", colorHex = 0xFFFC6D26L)
        )
        val recent = listOf(
            HistoryItem(id = "rc1", title = "Git Guide", url = "https://git-scm.com/docs", timestamp = 100L),
            HistoryItem(id = "rc2", title = "GitLab Dup", url = "http://gitlab.com/explore/", timestamp = 90L),
            HistoryItem(id = "rc3", title = "Unrelated", url = "https://wikipedia.org", timestamp = 80L)
        )

        assertTrue(buildHomeUrlIconSuggestions("", speedDials, bookmarks, recent, isDark = false).isEmpty())

        val matches = buildHomeUrlIconSuggestions("git", speedDials, bookmarks, recent, isDark = false)
        assertEquals(3, matches.size)
        assertEquals(HomeUrlSuggestionSource.SPEED_DIAL, matches[0].source)
        assertEquals("GitHub", matches[0].title)
        assertEquals(HomeUrlSuggestionSource.BOOKMARK, matches[1].source)
        assertEquals("GitLab", matches[1].title)
        assertEquals(HomeUrlSuggestionSource.RECENT, matches[2].source)
        assertEquals("Git Guide", matches[2].title)
    }

    @Test
    fun `home screen renders matching speed dial bookmark and recent icons in a single row above suggestions`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Copied URL", "https://example.org/copied"))

        val sd = SpeedDialItem(id = "sd1", title = "GitHub", url = "https://github.com", initial = "G", colorHex = 0xFF24292EL)
        val bm = BookmarkItem(id = "bm1", title = "GitLab", url = "https://gitlab.com", initial = "L", colorHex = 0xFFFC6D26L)
        val rc = HistoryItem(id = "rc1", title = "Git Docs", url = "https://git-scm.com/docs", timestamp = 100L)
        var clickedBookmark: BookmarkItem? = null

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                HomeScreen(
                    searchQuery = "git",
                    speedDials = listOf(sd),
                    bookmarks = listOf(bm),
                    recentHistory = listOf(rc),
                    searchSuggestions = listOf("git clone", "git status"),
                    onSearchQueryChange = {},
                    onSearchSubmit = {},
                    onSpeedDialClick = {},
                    onEditSpeedDial = {},
                    onRemoveSpeedDial = {},
                    onBookmarkClick = { clickedBookmark = it },
                    onEditBookmark = {},
                    onDeleteBookmark = {},
                    onRemoveBookmark = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("address_bar_input").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_paste_and_go_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("home_url_icon_suggestions_row").assertIsDisplayed()
        composeRule.onNodeWithTag("search_suggestions_container").assertIsDisplayed()

        val addressBounds = composeRule.onNodeWithTag("home_top_address_bar").getUnclippedBoundsInRoot()
        val copyLinkBounds = composeRule.onNodeWithTag("home_paste_and_go_btn").getUnclippedBoundsInRoot()
        val icon0Bounds = composeRule.onNodeWithTag("home_url_icon_suggestion_0").getUnclippedBoundsInRoot()
        val icon1Bounds = composeRule.onNodeWithTag("home_url_icon_suggestion_1").getUnclippedBoundsInRoot()
        val icon2Bounds = composeRule.onNodeWithTag("home_url_icon_suggestion_2").getUnclippedBoundsInRoot()
        val rowBounds = composeRule.onNodeWithTag("home_url_icon_suggestions_row").getUnclippedBoundsInRoot()
        val suggestionsBounds = composeRule.onNodeWithTag("search_suggestions_container").getUnclippedBoundsInRoot()

        // Vertical order: address bar -> copy link -> icon row -> web search suggestions
        assertTrue(copyLinkBounds.top >= addressBounds.bottom)
        assertTrue(rowBounds.top >= copyLinkBounds.bottom)
        assertTrue(suggestionsBounds.top >= rowBounds.bottom)

        // Single horizontal row: identical top y, increasing left x
        assertEquals(icon0Bounds.top.value, icon1Bounds.top.value, 1f)
        assertEquals(icon1Bounds.top.value, icon2Bounds.top.value, 1f)
        assertTrue(icon1Bounds.left > icon0Bounds.left)
        assertTrue(icon2Bounds.left > icon1Bounds.left)

        // Clicking bookmark icon dispatches onBookmarkClick
        composeRule.onNodeWithTag("home_url_icon_suggestion_1").performClick()
        assertEquals(bm.id, clickedBookmark?.id)
    }
}
