package com.example

import android.content.Context
import android.webkit.WebView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.blocker.AdBlockerMode
import com.example.blocker.ContentBlockerEngine
import com.example.data.BackupRestoreManager
import com.example.data.BrowserPreferencesStore
import com.example.data.ReaderAppearanceSettings
import com.example.data.SessionRestoreMode
import com.example.data.SiteSettingsStore
import com.example.data.SuggestionsPrivacyMode
import com.example.data.history.BrowsonDatabase
import com.example.dns.CustomDnsServer
import com.example.model.BrowserTab
import com.example.network.DnsProvider
import com.example.network.SearchSuggestionService
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.OfflineReadingScreen
import com.example.ui.PrivacyDashboardScreen
import com.example.ui.ThemeMode
import com.example.ui.components.ReaderModeJsBuilder
import com.example.ui.components.TabsBottomSheet
import com.example.ui.components.WebPermissionKind
import com.example.ui.components.WebPermissionPromptDialog
import com.example.ui.theme.BrowsonTheme
import com.example.webview.OfflinePageItem
import com.example.webview.SystemWebViewEngine
import com.example.webview.TabWebViewPool
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BrowserUpgradesAndFeaturesTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        SiteSettingsStore.resetInMemoryForTests()
        ContentBlockerEngine.resetToDefaults()
        ContentBlockerEngine.resetBlockedCounters()
    }

    @After
    fun tearDown() {
        SiteSettingsStore.resetInMemoryForTests()
        runCatching { BrowsonDatabase.getInstance(context).clearAllTables() }
    }

    @Test
    fun `custom search engine validates template formats urls and falls back on removal`() {
        assertTrue(SiteSettingsStore.addCustomSearchEngine("", "https://example.com/?q=%s").isFailure)
        assertTrue(SiteSettingsStore.addCustomSearchEngine("Bad", "https://example.com/no-placeholder").isFailure)
        assertTrue(SiteSettingsStore.addCustomSearchEngine("BadScheme", "ftp://example.com/?q=%s").isFailure)

        val viewModel = BrowserViewModel()
        val added = viewModel.addCustomSearchEngine("Startpage", "https://www.startpage.com/do/search?q=%s").getOrThrow()
        assertEquals("Startpage", viewModel.uiState.value.defaultSearchEngine)
        assertTrue(viewModel.uiState.value.customSearchEngines.any { it.id == added.id })

        val resolved = SystemWebViewEngine.formatAddressOrSearch(
            input = "kotlin compose",
            engineName = "Startpage",
            customEngines = viewModel.uiState.value.customSearchEngines
        )
        assertEquals("https://www.startpage.com/do/search?q=kotlin+compose", resolved)

        viewModel.removeCustomSearchEngine(added.id)
        assertEquals("Google", viewModel.uiState.value.defaultSearchEngine)
        assertTrue(viewModel.uiState.value.customSearchEngines.none { it.id == added.id })
    }

    @Test
    fun `local only suggestions and search engine endpoint routing work properly`() {
        val local = SearchSuggestionService.buildLocalSuggestions(
            query = "git",
            candidates = listOf("GitHub", "github.com", "git cheat sheet", "GitHub", "Kotlin Docs")
        )
        assertEquals(listOf("GitHub", "github.com", "git cheat sheet"), local)

        assertEquals(SearchSuggestionService.DUCKDUCKGO_SUGGEST_ENDPOINT, SearchSuggestionService.endpointForEngine("DuckDuckGo"))
        assertEquals(SearchSuggestionService.BRAVE_SUGGEST_ENDPOINT, SearchSuggestionService.endpointForEngine("Brave Search"))
        assertEquals(SearchSuggestionService.BING_SUGGEST_ENDPOINT, SearchSuggestionService.endpointForEngine("Bing"))

        val ddgParsed = SearchSuggestionService.parseSuggestionsForEngine(
            """[{"phrase":"android studio"},{"phrase":"android compose"}]""",
            "DuckDuckGo"
        )
        assertEquals(listOf("android studio", "android compose"), ddgParsed)
    }

    @Test
    fun `per site shield rules normalize hosts store overrides and clear cleanly`() {
        val viewModel = BrowserViewModel()
        val versionBefore = viewModel.uiState.value.siteRulesVersion

        viewModel.updateSiteRule("https://www.Example.com/articles/123") {
            it.copy(
                adBlockEnabled = false,
                javaScriptEnabled = false,
                desktopMode = true,
                zoomPercent = 125,
                cameraAllowed = true,
                micAllowed = false,
                locationAllowed = true
            )
        }

        assertEquals(versionBefore + 1, viewModel.uiState.value.siteRulesVersion)
        val rule = SiteSettingsStore.getRule("https://example.com/other")
        assertNotNull(rule)
        assertEquals("example.com", rule?.domain)
        assertEquals(false, rule?.adBlockEnabled)
        assertEquals(false, rule?.javaScriptEnabled)
        assertEquals(true, rule?.desktopMode)
        assertEquals(125, rule?.zoomPercent)
        assertEquals(true, rule?.cameraAllowed)
        assertEquals(false, rule?.micAllowed)
        assertEquals(true, rule?.locationAllowed)

        viewModel.resetSiteRule("www.example.com")
        assertNull(SiteSettingsStore.getRule("https://example.com"))
    }

    @Test
    fun `session restore modes and clean first install history behave correctly`() {
        val spName = "browson_site_settings_prefs"
        context.getSharedPreferences(spName, Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("browson_preferences_v1", Context.MODE_PRIVATE).edit().clear().commit()

        BrowserPreferencesStore.init(context)
        BrowserPreferencesStore.saveNormalTabs(
            tabs = listOf(
                BrowserTab("tab-1", "Home", "", isHome = true),
                BrowserTab("tab-2", "Kotlin", "https://kotlinlang.org", isHome = false)
            ),
            activeTabId = "tab-2"
        )

        SiteSettingsStore.init(context)
        SiteSettingsStore.setSessionRestoreMode(SessionRestoreMode.ASK_EVERY_TIME)

        val vmAsk = BrowserViewModel()
        vmAsk.attachPersistence(context)
        runBlocking { kotlinx.coroutines.delay(150) }

        assertTrue(vmAsk.uiState.value.showRestoreSessionPrompt)
        assertEquals(1, vmAsk.uiState.value.pendingRestoreTabsCount)
        assertFalse(vmAsk.uiState.value.isViewingWeb)
        assertTrue(vmAsk.uiState.value.historyItems.isEmpty())

        vmAsk.confirmRestoreSession(true)
        assertFalse(vmAsk.uiState.value.showRestoreSessionPrompt)
        assertTrue(vmAsk.uiState.value.isViewingWeb)
        assertEquals("https://kotlinlang.org", vmAsk.uiState.value.currentUrl)

        SiteSettingsStore.setSessionRestoreMode(SessionRestoreMode.START_CLEAN_HOME)
        val vmClean = BrowserViewModel()
        vmClean.attachPersistence(context)
        assertFalse(vmClean.uiState.value.showRestoreSessionPrompt)
        assertFalse(vmClean.uiState.value.isViewingWeb)
        assertEquals(1, vmClean.uiState.value.tabs.size)
        assertTrue(vmClean.uiState.value.tabs.first().isHome)
    }

    @Test
    fun `tab webview pool enforces lru cap and destroys evicted webviews`() {
        val pool = TabWebViewPool(maxPoolSize = 3)
        pool.getOrCreate("t1") { WebView(context) }
        pool.getOrCreate("t2") { WebView(context) }
        pool.getOrCreate("t3") { WebView(context) }
        // Touch t1 so t2 becomes least recently used
        assertNotNull(pool.get("t1"))
        pool.getOrCreate("t4") { WebView(context) }

        assertEquals(3, pool.activeSessionCount)
        assertNull(pool.get("t2"))
        assertNotNull(pool.get("t1"))
        assertNotNull(pool.get("t3"))
        assertNotNull(pool.get("t4"))
        pool.destroyAll()
        assertEquals(0, pool.activeSessionCount)
    }

    @Test
    fun `backup export and import restores custom search engines site rules dns and settings`() {
        SiteSettingsStore.addCustomSearchEngine("Kagi", "https://kagi.com/search?q=%s")
        SiteSettingsStore.updateRule("news.ycombinator.com") { it.copy(adBlockEnabled = false, zoomPercent = 115) }

        val sourceVm = BrowserViewModel()
        sourceVm.setDnsProvider(DnsProvider.QUAD9)
        sourceVm.setSessionRestoreMode(SessionRestoreMode.ASK_EVERY_TIME)
        sourceVm.setSuggestionsPrivacyMode(SuggestionsPrivacyMode.LOCAL_ONLY)
        sourceVm.setReaderSettings(ReaderAppearanceSettings(theme = "sepia", fontFamily = "sans", fontSizePx = 22))
        sourceVm.addCustomDns("MyDNS", "https://dns.example.org/dns-query", forceDoh = true)

        val exportedJson = sourceVm.exportFullBackupJson()
        val parsed = BackupRestoreManager.parseBackupJson(exportedJson).getOrThrow()
        assertEquals(DnsProvider.QUAD9, parsed.dnsProvider)
        assertEquals(SessionRestoreMode.ASK_EVERY_TIME, parsed.sessionRestoreMode)
        assertEquals(SuggestionsPrivacyMode.LOCAL_ONLY, parsed.suggestionsPrivacyMode)
        assertEquals("sepia", parsed.readerSettings.theme)
        assertTrue(parsed.customSearchEngines.any { it.name == "Kagi" })
        assertTrue(parsed.siteRules.any { it.domain == "news.ycombinator.com" && it.zoomPercent == 115 })
        assertTrue(parsed.customDnsServers.any { it.name == "MyDNS" })

        SiteSettingsStore.resetInMemoryForTests()
        val targetVm = BrowserViewModel()
        val summary = targetVm.importFullBackupJson(exportedJson).getOrThrow()
        assertEquals(1, summary.searchEnginesCount)
        assertEquals(1, summary.siteRulesCount)
        assertEquals(DnsProvider.QUAD9, targetVm.uiState.value.dnsProvider)
        assertEquals("sepia", targetVm.uiState.value.readerSettings.theme)
        assertEquals(22, targetVm.uiState.value.readerSettings.fontSizePx)
    }

    @Test
    fun `reader mode js builder respects theme font and size`() {
        val js = ReaderModeJsBuilder.buildApplyReaderJs(
            ReaderAppearanceSettings(theme = "sepia", fontFamily = "sans", fontSizePx = 24)
        )
        assertTrue(js.contains("#F4ECD8"))
        assertTrue(js.contains("sans-serif"))
        assertTrue(js.contains("24px"))
    }

    @Test
    fun `tabs bottom sheet toggles between default carousel and grouped grid view`() {
        val tabs = listOf(
            BrowserTab("tab-1", "Home", "", isHome = true, groupName = "Work", groupColorHex = 0xFF6366F1),
            BrowserTab("tab-2", "Kotlin", "https://kotlinlang.org", isHome = false, groupName = "Work", groupColorHex = 0xFF6366F1),
            BrowserTab("tab-3", "Docs", "https://developer.android.com", isHome = false, groupName = "Reading", groupColorHex = 0xFF10B981)
        )

        composeTestRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                TabsBottomSheet(
                    tabs = tabs,
                    incognitoTabs = emptyList(),
                    isIncognitoMode = false,
                    activeTabId = "tab-2",
                    onSelectTab = {},
                    onCloseTab = {},
                    onNewTab = {},
                    onToggleIncognito = {},
                    onUndoCloseTab = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        // Default carousel preserves existing 9:16 posters
        composeTestRule.onNodeWithTag("tab_poster_tab-2").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_grid_container").assertDoesNotExist()

        // Toggle into Grid View and filter by Group chip
        composeTestRule.onNodeWithTag("tab_view_mode_toggle").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tab_grid_container").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_group_chip_Reading").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tab_grid_card_tab-3").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_grid_card_tab-2").assertDoesNotExist()
    }

    @Test
    fun `privacy dashboard exposes ad blocker level selector and settings shortcuts`() {
        var selectedMode: AdBlockerMode? = null
        var openedAdSettings = false
        var openedDnsSettings = false

        composeTestRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                PrivacyDashboardScreen(
                    uiState = BrowserUiState(dnsProvider = DnsProvider.CLOUDFLARE),
                    blockerState = ContentBlockerEngine.state.value,
                    onToggleAdBlocker = {},
                    onSelectAdBlockerMode = { selectedMode = it },
                    onToggleTrackerBlocker = {},
                    onToggleMalwareBlocker = {},
                    onTogglePopupBlocker = {},
                    onSyncFiltersNow = {},
                    onResetStats = {},
                    onOpenAdBlockerSettings = { openedAdSettings = true },
                    onOpenDnsSettings = { openedDnsSettings = true },
                    onClose = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("privacy_dashboard_list")
            .performScrollToNode(hasTestTag("privacy_dashboard_mode_high"))
        composeTestRule.onNodeWithTag("privacy_dashboard_mode_high").performClick()
        composeTestRule.onNodeWithTag("privacy_dashboard_list")
            .performScrollToNode(hasTestTag("privacy_dashboard_adblocker_shortcut"))
        composeTestRule.onNodeWithTag("privacy_dashboard_adblocker_shortcut").performClick()
        composeTestRule.onNodeWithTag("privacy_dashboard_dns_shortcut").performClick()
        assertEquals(AdBlockerMode.HIGH, selectedMode)
        assertTrue(openedAdSettings)
        assertTrue(openedDnsSettings)
    }

    @Test
    fun `offline reading screen and web permission dialog trigger callbacks`() {
        var openedId = ""
        var deletedId = ""
        val sample = OfflinePageItem(
            id = "off-1",
            title = "Compose Architecture",
            url = "https://developer.android.com/jetpack/compose",
            filePath = "/tmp/sample.mht",
            sizeBytes = 42_000L,
            savedAt = System.currentTimeMillis()
        )

        composeTestRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                OfflineReadingScreen(
                    pages = listOf(sample),
                    canSaveCurrentPage = true,
                    onSaveCurrentPage = {},
                    onOpenOfflinePage = { openedId = it.id },
                    onDeleteOfflinePage = { deletedId = it },
                    onClose = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("offline_item_off-1").performClick()
        composeTestRule.onNodeWithTag("offline_delete_off-1").performClick()
        assertEquals("off-1", openedId)
        assertEquals("off-1", deletedId)
    }

    @Test
    fun `web permission prompt dialog handles allow and deny decisions`() {
        var allowAlwaysCalled = false
        var allowOnceCalled = false
        var deniedCalled = false

        composeTestRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                WebPermissionPromptDialog(
                    host = "meet.example.com",
                    kind = WebPermissionKind.CAMERA_AND_MICROPHONE,
                    onAllowAlwaysForSite = { allowAlwaysCalled = true },
                    onAllowOnce = { allowOnceCalled = true },
                    onDeny = { deniedCalled = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Allow Camera & Microphone?").assertIsDisplayed()
        composeTestRule.onNodeWithText("Always").performClick()
        assertTrue(allowAlwaysCalled)
        assertFalse(allowOnceCalled)
        assertFalse(deniedCalled)
    }
}
