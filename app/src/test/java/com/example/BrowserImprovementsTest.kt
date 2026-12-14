package com.example

import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.webkit.WebView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.BackupRestoreManager
import com.example.data.BrowserPreferencesStore
import com.example.data.SavedLoginStore
import com.example.downloads.DownloadForegroundService
import com.example.model.BrowserTab
import com.example.ui.BrowserViewModel
import com.example.ui.PreviewBitmapCache
import com.example.ui.SettingsMenuPage
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import com.example.ui.components.BrowserWindowWidthClass
import com.example.ui.components.TabsBottomSheet
import com.example.ui.components.adaptiveHomeGridColumns
import com.example.ui.components.adaptiveMaxContentWidth
import com.example.ui.components.computeWindowWidthClass
import com.example.ui.theme.BrowsonTheme
import com.example.webview.SmartCacheManager
import com.example.webview.TabWebViewPool
import com.example.webview.WebViewTabStateStore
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BrowserImprovementsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("browson_app_preferences", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        BrowserPreferencesStore.init(context)
        WebViewTabStateStore.clearAllStates(context)
        SavedLoginStore.clearInMemoryCacheForTest()
    }

    @Test
    fun downloadForegroundService_shouldRunOnlyWhenActiveDownloadsExist() {
        assertFalse(DownloadForegroundService.shouldRunForegroundService(0))
        assertFalse(DownloadForegroundService.shouldRunForegroundService(-1))
        assertTrue(DownloadForegroundService.shouldRunForegroundService(1))
        assertTrue(DownloadForegroundService.shouldRunForegroundService(4))
    }

    @Test
    fun adaptiveLayout_widthClassGridColumnsAndMaxWidthMatchBreakpoints() {
        assertEquals(BrowserWindowWidthClass.COMPACT, computeWindowWidthClass(360.dp))
        assertEquals(BrowserWindowWidthClass.COMPACT, computeWindowWidthClass(599.dp))
        assertEquals(BrowserWindowWidthClass.MEDIUM, computeWindowWidthClass(600.dp))
        assertEquals(BrowserWindowWidthClass.MEDIUM, computeWindowWidthClass(839.dp))
        assertEquals(BrowserWindowWidthClass.EXPANDED, computeWindowWidthClass(840.dp))
        assertEquals(BrowserWindowWidthClass.EXPANDED, computeWindowWidthClass(1280.dp))

        assertEquals(5, adaptiveHomeGridColumns(BrowserWindowWidthClass.COMPACT))
        assertEquals(7, adaptiveHomeGridColumns(BrowserWindowWidthClass.MEDIUM))
        assertEquals(8, adaptiveHomeGridColumns(BrowserWindowWidthClass.EXPANDED))

        assertEquals(Dp.Unspecified, adaptiveMaxContentWidth(BrowserWindowWidthClass.COMPACT))
        assertEquals(680.dp, adaptiveMaxContentWidth(BrowserWindowWidthClass.MEDIUM))
        assertEquals(860.dp, adaptiveMaxContentWidth(BrowserWindowWidthClass.EXPANDED))
    }

    @Test
    fun webViewTabStateStore_filtersIncognitoAndErrorUrlsCorrectly() {
        assertEquals("tab_1-normal_host", WebViewTabStateStore.sanitizeTabId(" tab/1-normal:host "))

        assertFalse(WebViewTabStateStore.isSaveEligible("tab-1", isIncognito = true, pageUrl = "https://example.com"))
        assertFalse(WebViewTabStateStore.isSaveEligible("incog-42", isIncognito = false, pageUrl = "https://example.com"))
        assertFalse(WebViewTabStateStore.isSaveEligible("tab-1", isIncognito = false, pageUrl = ""))
        assertFalse(WebViewTabStateStore.isSaveEligible("tab-1", isIncognito = false, pageUrl = "about:blank"))
        assertFalse(WebViewTabStateStore.isSaveEligible("tab-1", isIncognito = false, pageUrl = "chrome-error://chromewebdata/"))
        assertTrue(WebViewTabStateStore.isSaveEligible("tab-1", isIncognito = false, pageUrl = "https://developer.android.com/compose"))

        assertTrue(
            WebViewTabStateStore.urlsCompatibleForRestore(
                "https://example.com/path?a=1#top",
                "http://example.com/path?a=1#bottom"
            )
        )
        assertFalse(
            WebViewTabStateStore.urlsCompatibleForRestore(
                "https://example.com/one",
                "https://example.com/two"
            )
        )
    }

    @Test
    fun webViewTabStateStore_retainDeleteAndPruneManageFilesCleanly() {
        val dir = WebViewTabStateStore.stateDir(context).apply { mkdirs() }
        val f1 = File(dir, "tab-a.state").apply { writeText("a"); setLastModified(1000L) }
        val f2 = File(dir, "tab-b.state").apply { writeText("b"); setLastModified(2000L) }
        val f3 = File(dir, "tab-c.state").apply { writeText("c"); setLastModified(3000L) }

        WebViewTabStateStore.pruneOldStateFiles(dir, maxFiles = 2)
        assertFalse(f1.exists())
        assertTrue(f2.exists())
        assertTrue(f3.exists())

        WebViewTabStateStore.retainOnlyTabs(context, setOf("tab-c", "incog-1"))
        assertFalse(f2.exists())
        assertTrue(f3.exists())

        WebViewTabStateStore.deleteTabState(context, "tab-c")
        assertFalse(f3.exists())

        val wv = WebView(context)
        assertFalse(WebViewTabStateStore.saveWebViewState(context, "incog-9", isIncognito = true, webView = wv, fallbackUrl = "https://example.com"))
        assertFalse(WebViewTabStateStore.restoreWebViewState(context, "incog-9", isIncognito = true, webView = wv))
        wv.destroy()
    }

    @Test
    fun previewBitmapCache_evictsOldEntriesWhenByteBudgetExceededAndRetainsTabs() {
        val bmp1 = Bitmap.createBitmap(100, 100, Bitmap.Config.RGB_565) // 20,000 bytes
        val bmp2 = Bitmap.createBitmap(100, 100, Bitmap.Config.RGB_565) // 20,000 bytes
        val bmp3 = Bitmap.createBitmap(100, 100, Bitmap.Config.RGB_565) // 20,000 bytes
        val singleSize = bmp1.allocationByteCount
        val cache = PreviewBitmapCache(maxBytes = singleSize * 2)

        cache.put("tab-1", "https://a.com", bmp1)
        cache.put("tab-1", "https://b.com", bmp2)
        assertEquals(singleSize * 2, cache.currentByteCount())

        // Adding 3rd bitmap evicts eldest (bmp1)
        cache.put("tab-2", "https://c.com", bmp3)
        assertNull(cache.get("tab-1", "https://a.com"))
        assertNotNull(cache.get("tab-1", "https://b.com"))
        assertNotNull(cache.get("tab-2", "https://c.com"))

        // Retain only tab-2 drops tab-1 entry
        cache.retainTabs(setOf("tab-2"))
        assertNull(cache.get("tab-1", "https://b.com"))
        assertNotNull(cache.get("tab-2", "https://c.com"))

        cache.clear()
        assertEquals(0, cache.currentByteCount())
    }

    @Test
    @Suppress("DEPRECATION")
    fun browserViewModel_trimMemoryKeepsActivePreviewUnderLowMemoryPressure() {
        val viewModel = BrowserViewModel()
        val activeTabId = viewModel.uiState.value.activeTabId
        val otherTabId = "tab-other"

        val activeBmp = Bitmap.createBitmap(80, 80, Bitmap.Config.RGB_565)
        val otherBmp = Bitmap.createBitmap(80, 80, Bitmap.Config.RGB_565)
        viewModel.updateTabPreview(activeTabId, activeBmp, "https://active.example")
        viewModel.updateTabPreview(otherTabId, otherBmp, "https://other.example")

        assertTrue(viewModel.uiState.value.tabPreviews.containsKey(otherTabId))

        viewModel.trimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)

        assertTrue(viewModel.uiState.value.tabPreviews.containsKey(activeTabId))
        assertFalse(viewModel.uiState.value.tabPreviews.containsKey(otherTabId))
        assertFalse(viewModel.restoreTabPreviewIfCached(otherTabId, "https://other.example"))
    }

    @Test
    fun tabWebViewPool_trimMemoryEvictsFrozenAndBackgroundSessionsSafely() {
        val pool = TabWebViewPool()
        val wv1 = WebView(context)
        val wv2 = WebView(context)
        val wv3 = WebView(context)

        val s1 = pool.getOrCreate("tab-active") { wv1 }
        val s2 = pool.getOrCreate("tab-frozen") { wv2 }
        val s3 = pool.getOrCreate("tab-bg") { wv3 }
        s2.isFrozen = true

        assertEquals(3, pool.activeSessionCount)

        // UI hidden trims only frozen sessions
        pool.trimMemory(
            level = ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN,
            context = context,
            activeTabId = "tab-active"
        )
        assertTrue(s2.isDestroyed)
        assertFalse(s1.isDestroyed)
        assertFalse(s3.isDestroyed)
        assertEquals(2, pool.activeSessionCount)

        // Running low trims remaining background sessions while keeping active tab alive
        pool.trimMemory(
            level = ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW,
            context = context,
            activeTabId = "tab-active"
        )
        assertTrue(s3.isDestroyed)
        assertFalse(s1.isDestroyed)
        assertEquals(1, pool.activeSessionCount)

        pool.destroyAll()
    }

    @Test
    fun smartCacheManager_skipsOversizedHtmlSnapshotsOver2Mb() {
        val oversizedHtml = "<html><body>" + "x".repeat(2 * 1024 * 1024 + 64) + "</body></html>"
        val entry = SmartCacheManager.savePageSnapshot(
            context = context,
            tabId = "tab-1",
            rawUrl = "https://example.com/huge",
            title = "Huge",
            html = oversizedHtml
        )
        assertNull(entry)
    }

    @Test
    fun savedLoginStore_encryptsNeverSaveDomainsAndMigratesLegacyPlaintext() {
        val prefs = context.getSharedPreferences("browson_saved_logins", Context.MODE_PRIVATE)
        prefs.edit()
            .clear()
            .putString("never_save_domains_json", """["legacy.example.com"]""")
            .commit()

        SavedLoginStore.init(context)
        val domains = SavedLoginStore.getNeverSaveDomains()
        assertTrue("legacy.example.com" in domains)

        val storedAfterMigration = prefs.getString("never_save_domains_json", "").orEmpty()
        assertTrue(storedAfterMigration.startsWith("v1:"))
        assertFalse(storedAfterMigration.contains("legacy.example.com"))

        SavedLoginStore.addNeverSaveSite("https://accounts.newsite.org/login", sync = true)
        SavedLoginStore.clearInMemoryCacheForTest()
        assertTrue(SavedLoginStore.isNeverSaveSite("https://accounts.newsite.org"))
    }

    @Test
    fun tabFreeze_autoFreezesInactiveTabsAfterConfiguredLimitAndResumesOnOpen() {
        var nowMs = 1_000_000L
        val vm = BrowserViewModel()
        vm.clockMsProvider = { nowMs }
        vm.setSmartTabControlEnabled(false)

        vm.navigateToUrl("https://one.example.com", "One")
        val firstTabId = vm.uiState.value.activeTabId
        nowMs += 10_000L
        vm.openUrlInNewTab("https://two.example.com", isIncognito = false)
        val secondTabId = vm.uiState.value.activeTabId

        vm.setTabFreezeTimeoutMinutes(3)
        vm.setTabFreezeEnabled(true)

        // Before 3 minutes pass, neither tab should be frozen
        nowMs += 120_000L
        vm.evaluateTimedTabFreeze(nowMs)
        assertFalse(firstTabId in vm.uiState.value.frozenTabIds)
        assertFalse(secondTabId in vm.uiState.value.frozenTabIds)

        // After 3 minutes pass since leaving tab 1, tab 1 auto-freezes while active tab 2 stays running
        nowMs += 60_000L
        vm.evaluateTimedTabFreeze(nowMs)
        assertTrue(firstTabId in vm.uiState.value.frozenTabIds)
        assertFalse(secondTabId in vm.uiState.value.frozenTabIds)

        // Opening the frozen tab immediately resumes it and freezes tab 2 later once its timer expires
        vm.selectTab(firstTabId)
        assertFalse(firstTabId in vm.uiState.value.frozenTabIds)
        nowMs += 180_000L
        vm.evaluateTimedTabFreeze(nowMs)
        assertTrue(secondTabId in vm.uiState.value.frozenTabIds)
        assertFalse(firstTabId in vm.uiState.value.frozenTabIds)

        // Disabling tab freeze unfreezes timed tabs immediately
        vm.setTabFreezeEnabled(false)
        assertFalse(secondTabId in vm.uiState.value.frozenTabIds)
    }

    @Test
    fun tabFreeze_manualFreezeFreezesTabsOnDemandAndUnfreezesOnSelect() {
        val vm = BrowserViewModel()
        vm.setSmartTabControlEnabled(false)
        vm.navigateToUrl("https://alpha.example.com", "Alpha")
        val tab1 = vm.uiState.value.activeTabId
        vm.openUrlInNewTab("https://beta.example.com", isIncognito = false)
        val tab2 = vm.uiState.value.activeTabId

        // Open tabs switcher sheet and trigger manual freeze menu action -> freezes background tab1 first
        vm.openTabsSheet()
        val frozenCount = vm.freezeWebTabsManually()
        assertEquals(1, frozenCount)
        assertTrue(tab1 in vm.uiState.value.frozenTabIds)
        assertFalse(tab2 in vm.uiState.value.frozenTabIds)

        // Calling manual freeze again with sheet open freezes remaining active tab2 as well
        val secondCount = vm.freezeWebTabsManually()
        assertEquals(1, secondCount)
        assertTrue(tab2 in vm.uiState.value.frozenTabIds)

        // Selecting frozen tab1 opens & unfreezes it
        vm.selectTab(tab1)
        assertFalse(tab1 in vm.uiState.value.frozenTabIds)
    }

    @Test
    fun tabFreeze_settingsClampPersistAndRoundTripViaBackup() {
        val vm = BrowserViewModel()
        vm.attachPersistence(context)
        vm.setTabFreezeEnabled(true)
        vm.setTabFreezeTimeoutMinutes(25) // Clamps to 10
        assertEquals(10, vm.uiState.value.tabFreezeTimeoutMinutes)

        vm.setTabFreezeTimeoutMinutes(0) // Clamps to 1
        assertEquals(1, vm.uiState.value.tabFreezeTimeoutMinutes)

        vm.setTabFreezeTimeoutMinutes(4)
        val restarted = BrowserViewModel()
        restarted.attachPersistence(context)
        assertTrue(restarted.uiState.value.tabFreezeEnabled)
        assertEquals(4, restarted.uiState.value.tabFreezeTimeoutMinutes)

        val backupJson = restarted.exportFullBackupJson()
        val parsed = BackupRestoreManager.parseBackupJson(backupJson).getOrThrow()
        assertTrue(parsed.tabFreezeEnabled)
        assertEquals(4, parsed.tabFreezeTimeoutMinutes)
    }

    @Test
    fun tabFreeze_uiControlsRenderInTabSettingsAndTabsThreeDotMenu() {
        val vm = BrowserViewModel()
        vm.navigateToUrl("https://example.org", "Example")
        val tabId = vm.uiState.value.activeTabId

        var freezeAllClicks = 0
        var freezeCardClicks = 0
        composeTestRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                TabsBottomSheet(
                    tabs = vm.uiState.value.tabs,
                    incognitoTabs = emptyList(),
                    isIncognitoMode = false,
                    activeTabId = tabId,
                    onSelectTab = {},
                    onCloseTab = {},
                    onNewTab = {},
                    onToggleIncognito = {},
                    onUndoCloseTab = {},
                    onDismiss = {},
                    onFreezeTab = { freezeCardClicks++ },
                    onFreezeTabsMenuAction = { freezeAllClicks++ }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tab_menu_options_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tab_menu_freeze_tab").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, freezeAllClicks)

        composeTestRule.onNodeWithTag("tab_poster_menu_$tabId").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tab_poster_menu_freeze_$tabId").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, freezeCardClicks)
    }

    @Test
    fun tabFreeze_settingsSubPageDisplaysToggleAndTimeLimitSlider() {
        val vm = BrowserViewModel()
        composeTestRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    uiState = vm.uiState.value.copy(tabFreezeEnabled = true, tabFreezeTimeoutMinutes = 6),
                    initialSubPage = SettingsMenuPage.TABS,
                    onBack = {},
                    onThemeModeChange = {},
                    onToggleMaterialDesignUi = {},
                    onAnimationScaleChange = {},
                    onDefaultSearchEngineChange = {},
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
                    onSelectNormalColor = {},
                    onSelectDualColor = { _, _ -> },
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
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("toggle_tab_freeze").assertIsDisplayed()
        composeTestRule.onNodeWithTag("slider_tab_freeze_timeout").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_freeze_timeout_badge").assertIsDisplayed()
    }
}
