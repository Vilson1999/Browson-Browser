package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.ui.BrowserUiState
import com.example.ui.SettingsMenuPage
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import com.example.ui.theme.BrowsonTheme
import com.example.webview.SmartCacheManager
import com.example.webview.SmartCacheSlot
import com.example.webview.SmartCacheStats
import org.json.JSONObject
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SmartCacheManagerTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        SmartCacheManager.clearAllSmartCache(context)
    }

    @After
    fun tearDown() {
        SmartCacheManager.clearAllSmartCache(context)
    }

    private fun saveFakeJsPage(
        tabId: String,
        url: String,
        title: String,
        scrollY: Int,
        historyUrls: List<String>,
        currentIndex: Int,
        isIncognito: Boolean = false,
        enabled: Boolean = true,
        noStoreHint: Boolean = false
    ) {
        val json = JSONObject()
            .put("url", url)
            .put("title", title)
            .put("scrollY", scrollY)
            .put("noStoreHint", noStoreHint)
            .put("html", "<html><head><title>$title</title></head><body><h1>$title</h1></body></html>")
            .toString()
        val quoted = JSONObject.quote(json)
        SmartCacheManager.saveSnapshotFromJsResult(
            context = context,
            tabId = tabId,
            jsResult = quoted,
            historyUrls = historyUrls,
            currentIndex = currentIndex,
            isIncognito = isIncognito,
            smartCacheEnabled = enabled
        )
    }

    @Test
    fun `rolling window caches Current plus 2 Previous and auto-prunes 3rd oldest page`() {
        val tabId = "tab-rolling"
        val p1 = "https://example.com/page1"
        val p2 = "https://example.com/page2"
        val p3 = "https://example.com/page3"
        val p4 = "https://example.com/page4"

        saveFakeJsPage(tabId, p1, "Page 1", 100, listOf(p1), 0)
        saveFakeJsPage(tabId, p2, "Page 2", 200, listOf(p1, p2), 1)
        saveFakeJsPage(tabId, p3, "Page 3", 300, listOf(p1, p2, p3), 2)

        assertEquals(3, SmartCacheManager.getTabEntries(context, tabId).size)
        assertNotNull(SmartCacheManager.getEntryForUrl(context, tabId, p1))

        // Navigate to 4th page -> P1 is now outside [Current=P4, Prev1=P3, Prev2=P2] and must be pruned
        saveFakeJsPage(tabId, p4, "Page 4", 400, listOf(p1, p2, p3, p4), 3)

        val entriesAfterP4 = SmartCacheManager.getTabEntries(context, tabId)
        assertEquals(3, entriesAfterP4.size)
        assertNull("Oldest page beyond 2 previous must be cleaned", SmartCacheManager.getEntryForUrl(context, tabId, p1))
        assertNotNull(SmartCacheManager.getEntryForUrl(context, tabId, p2))
        assertNotNull(SmartCacheManager.getEntryForUrl(context, tabId, p3))
        assertNotNull(SmartCacheManager.getEntryForUrl(context, tabId, p4))
    }

    @Test
    fun `back navigation keeps 1 forward page and prunes stale forward pages cleanly`() {
        val tabId = "tab-bf"
        val p1 = "https://news.example/1"
        val p2 = "https://news.example/2"
        val p3 = "https://news.example/3"
        val p4 = "https://news.example/4"
        val history = listOf(p1, p2, p3, p4)

        saveFakeJsPage(tabId, p2, "Story 2", 180, history.take(2), 1)
        saveFakeJsPage(tabId, p3, "Story 3", 420, history.take(3), 2)
        saveFakeJsPage(tabId, p4, "Story 4", 50, history, 3)

        // Go back once: current = P3 (idx 2) -> Forward1 = P4 must remain cached!
        val backOnceWindow = SmartCacheManager.computeSmartWindow(history, 2)
        assertEquals(SmartCacheSlot.FORWARD_1, backOnceWindow.slotFor(p4))
        assertEquals(SmartCacheSlot.CURRENT, backOnceWindow.slotFor(p3))
        assertEquals(SmartCacheSlot.PREVIOUS_1, backOnceWindow.slotFor(p2))
        SmartCacheManager.pruneTabWindow(context, tabId, backOnceWindow)

        val respP3 = SmartCacheManager.openCachedWebResourceResponse(context, tabId, p3)
        val respP4 = SmartCacheManager.openCachedWebResourceResponse(context, tabId, p4)
        assertNotNull(respP3)
        assertEquals(200, respP3!!.statusCode)
        assertTrue(respP3.data.bufferedReader().readText().contains("Story 3"))
        assertNotNull("Forward1 page must be retained for forward nav without reload", respP4)
        assertEquals(420, SmartCacheManager.getEntryForUrl(context, tabId, p3)?.scrollY)

        // Go back a second time: current = P2 (idx 1) -> Forward1 becomes P3, so P4 is now pruned
        val backTwiceWindow = SmartCacheManager.computeSmartWindow(history, 1)
        assertEquals(SmartCacheSlot.FORWARD_1, backTwiceWindow.slotFor(p3))
        assertNull(backTwiceWindow.slotFor(p4))
        SmartCacheManager.pruneTabWindow(context, tabId, backTwiceWindow)

        assertNotNull(SmartCacheManager.getEntryForUrl(context, tabId, p3))
        assertNull("2nd forward page must be pruned", SmartCacheManager.getEntryForUrl(context, tabId, p4))
    }

    @Test
    fun `navigating to a new branch drops previous forward cache immediately`() {
        val tabId = "tab-branch"
        val p1 = "https://shop.example/a"
        val p2 = "https://shop.example/b"
        val p3 = "https://shop.example/c"
        val p4 = "https://shop.example/d"

        saveFakeJsPage(tabId, p1, "A", 0, listOf(p1), 0)
        saveFakeJsPage(tabId, p2, "B", 0, listOf(p1, p2), 1)
        saveFakeJsPage(tabId, p3, "C", 0, listOf(p1, p2, p3), 2)

        // User went back from P3 to P2, then opened P4 directly
        saveFakeJsPage(tabId, p4, "D", 0, listOf(p1, p2, p4), 2)

        assertNull(SmartCacheManager.getEntryForUrl(context, tabId, p3))
        assertNotNull(SmartCacheManager.getEntryForUrl(context, tabId, p1))
        assertNotNull(SmartCacheManager.getEntryForUrl(context, tabId, p2))
        assertNotNull(SmartCacheManager.getEntryForUrl(context, tabId, p4))
    }

    @Test
    fun `incognito never stores snapshots and disabled smart cache keeps only 1 previous page`() {
        val p1 = "https://example.com/one"
        val p2 = "https://example.com/two"
        val p3 = "https://example.com/three"

        saveFakeJsPage("incog-1", p1, "Secret", 0, listOf(p1), 0, isIncognito = true, enabled = true)
        assertTrue(SmartCacheManager.getTabEntries(context, "incog-1").isEmpty())

        // Smart cache OFF: keeps Current + 1 Previous only, drops Previous 2 and Forward 1
        saveFakeJsPage("tab-off", p1, "One", 10, listOf(p1), 0, isIncognito = false, enabled = false)
        saveFakeJsPage("tab-off", p2, "Two", 20, listOf(p1, p2), 1, isIncognito = false, enabled = false)
        saveFakeJsPage("tab-off", p3, "Three", 30, listOf(p1, p2, p3), 2, isIncognito = false, enabled = false)

        assertEquals(2, SmartCacheManager.getTabEntries(context, "tab-off").size)
        assertNull("Previous 2 must not be kept when smart cache is off", SmartCacheManager.getEntryForUrl(context, "tab-off", p1))
        assertNotNull("Previous 1 must be kept when smart cache is off", SmartCacheManager.getEntryForUrl(context, "tab-off", p2))
        assertNotNull("Current page must be kept to become Previous 1 on next navigation", SmartCacheManager.getEntryForUrl(context, "tab-off", p3))

        val backWindow = SmartCacheManager.computeSmartWindow(listOf(p1, p2, p3), 1, smartCacheEnabled = false)
        assertEquals(SmartCacheSlot.CURRENT, backWindow.slotFor(p2))
        assertEquals(SmartCacheSlot.PREVIOUS_1, backWindow.slotFor(p1))
        assertNull("Forward page must not be cached when smart cache is off", backWindow.slotFor(p3))
        SmartCacheManager.pruneTabWindow(context, "tab-off", backWindow)
        assertNull(SmartCacheManager.getEntryForUrl(context, "tab-off", p3))
    }

    @Test
    fun `trimAllTabsToMinimalPreviousCache drops previous 2 and forward 1 entries`() {
        val tabId = "tab-trim"
        val p1 = "https://example.com/a"
        val p2 = "https://example.com/b"
        val p3 = "https://example.com/c"
        val p4 = "https://example.com/d"
        val history = listOf(p1, p2, p3, p4)

        saveFakeJsPage(tabId, p1, "A", 0, history.take(1), 0, enabled = true)
        saveFakeJsPage(tabId, p2, "B", 0, history.take(2), 1, enabled = true)
        saveFakeJsPage(tabId, p3, "C", 0, history.take(3), 2, enabled = true)
        saveFakeJsPage(tabId, p4, "D", 0, history, 3, enabled = true)
        val fullWindow = SmartCacheManager.computeSmartWindow(history, 2, smartCacheEnabled = true)
        SmartCacheManager.savePageSnapshot(context, tabId, p1, "A", "<html><body>A</body></html>", window = fullWindow)
        SmartCacheManager.pruneTabWindow(context, tabId, fullWindow)
        assertEquals(4, SmartCacheManager.getTabEntries(context, tabId).size)

        SmartCacheManager.trimAllTabsToMinimalPreviousCache(context)

        val remaining = SmartCacheManager.getTabEntries(context, tabId)
        assertEquals(2, remaining.size)
        assertNull(SmartCacheManager.getEntryForUrl(context, tabId, p1))
        assertNotNull(SmartCacheManager.getEntryForUrl(context, tabId, p2))
        assertNotNull(SmartCacheManager.getEntryForUrl(context, tabId, p3))
        assertNull(SmartCacheManager.getEntryForUrl(context, tabId, p4))
    }

    @Test
    fun `cleanUnnecessaryCacheOnExit removes closed tabs and bloat while keeping logins offline pages and active window`() {
        val activeTab = "tab-open-1"
        val closedTab = "tab-closed-99"
        val activeUrl = "https://docs.example/guide"
        val closedUrl = "https://old.example/page"

        saveFakeJsPage(activeTab, activeUrl, "Guide", 90, listOf(activeUrl), 0)
        saveFakeJsPage(closedTab, closedUrl, "Old", 0, listOf(closedUrl), 0)

        // Create unnecessary cache artifacts
        val nowMs = System.currentTimeMillis()
        val tempScreenshots = File(context.cacheDir, "screenshots").apply { mkdirs() }
        val shotFile = File(tempScreenshots, "share_preview.png").apply { writeText("png-temp") }
        val tmpCache = File(context.cacheDir, "stale_download.tmp").apply {
            writeText("stale")
            setLastModified(nowMs - SmartCacheManager.TEMP_FILE_MIN_AGE_MS - 60_000L)
        }
        val freshPart = File(context.cacheDir, "recent.part").apply {
            writeText("in-flight")
            setLastModified(nowMs - 60_000L)
        }
        val previewsDir = File(context.cacheDir, "tab_previews").apply { mkdirs() }
        val activePreview = File(previewsDir, "$activeTab.png").apply { writeText("active-preview") }
        val orphanPreview = File(previewsDir, "$closedTab.png").apply { writeText("orphan-preview") }

        val webViewDataDir = File(context.dataDir, "app_webview/Default").apply { mkdirs() }
        val blobStorageFile = File(webViewDataDir, "blob_storage/session-blob").apply {
            parentFile?.mkdirs()
            writeText("temp-blob")
        }
        val metricsFile = File(context.dataDir, "app_webview/BrowserMetrics-123.pma").apply {
            parentFile?.mkdirs()
            writeText("telemetry-dump")
        }
        val blobDownloadsDir = File(context.cacheDir, "blob_downloads").apply { mkdirs() }
        val staleBlobDownload = File(blobDownloadsDir, "old.bin").apply {
            writeText("stale-blob-dl")
            setLastModified(nowMs - SmartCacheManager.TEMP_FILE_MIN_AGE_MS - 60_000L)
        }
        val freshBlobDownload = File(blobDownloadsDir, "new.bin").apply {
            writeText("fresh-blob-dl")
            setLastModified(nowMs - 60_000L)
        }
        val gpuCacheFile = File(webViewDataDir, "GPUCache/shader.bin").apply {
            parentFile?.mkdirs()
            writeText("shader-blob")
        }
        val cacheStorageFile = File(webViewDataDir, "Service Worker/CacheStorage/data.bin").apply {
            parentFile?.mkdirs()
            writeText("pwa-cache")
        }
        val sharedDictFile = File(webViewDataDir, "Shared Dictionary/dict.bin").apply {
            parentFile?.mkdirs()
            writeText("shared-dict")
        }
        val cookiesFile = File(webViewDataDir, "Cookies").apply { writeText("session=keep-me") }
        val offlinePageFile = File(context.filesDir, "offline_pages/saved.mhtml").apply {
            parentFile?.mkdirs()
            writeText("saved-offline-page")
        }

        val statsBefore = SmartCacheManager.inspectStats(context, setOf(activeTab), nowMs = nowMs)
        assertEquals(1, statsBefore.cachedTabsCount)
        assertTrue(statsBefore.unnecessaryCacheBytes > 0L)
        assertTrue(statsBefore.deepCleanableBytes > 0L)
        assertTrue(statsBefore.cleanList.any { it.id == "blob_temp" && it.sizeBytes > 0L && !it.isDeepCleanOnly })
        assertTrue(statsBefore.cleanList.any { it.id == "crash_metrics" && it.sizeBytes > 0L && !it.isDeepCleanOnly })
        assertTrue(statsBefore.cleanList.any { it.id == "sw_shared_dict" && it.isDeepCleanOnly })

        // Smart Clean (gentle default): removes closed tab cache, screenshots, stale tmp, orphan preview, blob_storage, BrowserMetrics, stale blob_downloads; spares small shaders, CacheStorage, Shared Dictionary, fresh files
        val smartReport = SmartCacheManager.cleanUnnecessaryCacheOnExit(
            context = context,
            activeNormalTabIds = setOf(activeTab),
            retainActiveSmartCache = true,
            clearUnnecessarySystemCache = true,
            deepClean = false,
            nowMs = nowMs
        )

        assertTrue(smartReport.deletedFiles >= 7)
        assertFalse(smartReport.isDeepClean)
        assertEquals(1, smartReport.retainedPages)
        assertNotNull("Active tab smart cache must survive exit", SmartCacheManager.getEntryForUrl(context, activeTab, activeUrl))
        assertNull("Closed tab smart cache must be cleaned", SmartCacheManager.getEntryForUrl(context, closedTab, closedUrl))
        assertFalse(shotFile.exists())
        assertFalse(tmpCache.exists())
        assertFalse(orphanPreview.exists())
        assertFalse("Session-only blob_storage must be cleared on exit", blobStorageFile.exists())
        assertFalse("BrowserMetrics telemetry must be cleared on exit", metricsFile.exists())
        assertFalse("Stale blob download temp file must be cleared on exit", staleBlobDownload.exists())
        assertTrue("Fresh blob download (< 24h) must survive", freshBlobDownload.exists())
        assertTrue("Active tab preview must survive", activePreview.exists())
        assertTrue("Fresh temp file (< 24h) must survive", freshPart.exists())
        assertTrue("Small GPUCache must survive routine Smart Clean", gpuCacheFile.exists())
        assertTrue("Service Worker CacheStorage must survive routine Smart Clean", cacheStorageFile.exists())
        assertTrue("Shared Dictionary must survive routine Smart Clean", sharedDictFile.exists())
        assertTrue("Cookies / saved logins must NOT be deleted", cookiesFile.exists())
        assertTrue("Saved offline pages must NOT be deleted", offlinePageFile.exists())

        // Deep Clean (manual): also deletes GPUCache, CacheStorage, Shared Dictionary; still never touches Cookies or offline pages
        val deepReport = SmartCacheManager.cleanUnnecessaryCacheOnExit(
            context = context,
            activeNormalTabIds = setOf(activeTab),
            retainActiveSmartCache = true,
            clearUnnecessarySystemCache = true,
            deepClean = true,
            nowMs = nowMs
        )
        assertTrue(deepReport.isDeepClean)
        assertFalse(gpuCacheFile.exists())
        assertFalse(cacheStorageFile.exists())
        assertFalse(sharedDictFile.exists())
        assertTrue("Cookies / saved logins must NOT be deleted by Deep Clean", cookiesFile.exists())
        assertTrue("Saved offline pages must NOT be deleted by Deep Clean", offlinePageFile.exists())

        // Verify retainActiveSmartCache = false clears active smart cache as well (e.g. START_CLEAN_HOME)
        SmartCacheManager.cleanUnnecessaryCacheOnExit(
            context = context,
            activeNormalTabIds = setOf(activeTab),
            retainActiveSmartCache = false,
            clearUnnecessarySystemCache = true,
            nowMs = nowMs
        )
        assertNull(SmartCacheManager.getEntryForUrl(context, activeTab, activeUrl))
    }

    @Test
    fun `noStoreHint skips disk capture and removes stale cached snapshot for same url`() {
        val tabId = "tab-bank"
        val url = "https://bank.example/account"
        SmartCacheManager.savePageSnapshot(context, tabId, url, "Account", "<html><body>Public shell</body></html>", noStoreHint = false)
        assertNotNull(SmartCacheManager.getEntryForUrl(context, tabId, url))

        val skipped = SmartCacheManager.savePageSnapshot(context, tabId, url, "Account", "<html><body>Sensitive</body></html>", noStoreHint = true)
        assertNull(skipped)
        assertNull("Stale snapshot must be removed when page switches to no-store", SmartCacheManager.getEntryForUrl(context, tabId, url))
    }

    @Test
    fun `smart cache enforces 7 day TTL and global LRU cap`() {
        val tabA = "tab-a"
        val tabB = "tab-b"
        val nowMs = System.currentTimeMillis()
        val u1 = "https://site.example/one"
        val u2 = "https://site.example/two"
        val largeHtml = "<html><body>" + "x".repeat(4096) + "</body></html>"

        SmartCacheManager.savePageSnapshot(context, tabA, u1, "One", largeHtml, noStoreHint = false)
        SmartCacheManager.savePageSnapshot(context, tabB, u2, "Two", largeHtml, noStoreHint = false)

        // Advance past 7-day TTL -> both expired entries are removed
        val futureMs = nowMs + SmartCacheManager.MAX_SNAPSHOT_AGE_MS + 10_000L
        val ttlReport = SmartCacheManager.cleanUnnecessaryCacheOnExit(
            context = context,
            activeNormalTabIds = setOf(tabA, tabB),
            retainActiveSmartCache = true,
            clearUnnecessarySystemCache = false,
            nowMs = futureMs
        )
        assertEquals(0, ttlReport.retainedPages)
        assertNull(SmartCacheManager.getEntryForUrl(context, tabA, u1))
        assertNull(SmartCacheManager.getEntryForUrl(context, tabB, u2))

        // Global cap test: save two snapshots and set cap to 1 byte so oldest is evicted
        SmartCacheManager.savePageSnapshot(context, tabA, u1, "One", largeHtml, noStoreHint = false)
        Thread.sleep(10)
        SmartCacheManager.savePageSnapshot(context, tabB, u2, "Two", largeHtml, noStoreHint = false)
        val capReport = SmartCacheManager.cleanUnnecessaryCacheOnExit(
            context = context,
            activeNormalTabIds = setOf(tabA, tabB),
            retainActiveSmartCache = true,
            clearUnnecessarySystemCache = false,
            maxTotalSmartCacheBytes = 10L
        )
        assertEquals(0, capReport.retainedPages)
    }

    @Test
    fun `privacy settings exposes Smart Cache Builder and Cleaner controls`() {
        var smartToggleValue: Boolean? = null
        var exitCleanValue: Boolean? = null
        var auto24hValue: Boolean? = null
        var auto7dValue: Boolean? = null
        var auto14dValue: Boolean? = null
        var cleanNowClicks = 0
        var deepCleanClicks = 0

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    uiState = BrowserUiState(
                        smartCacheEnabled = true,
                        clearUnnecessaryCacheOnExit = true,
                        smartCacheStats = SmartCacheStats(
                            cachedTabsCount = 2,
                            cachedPagesCount = 5,
                            smartCacheBytes = 42_000L,
                            unnecessaryCacheBytes = 128_000L,
                            deepCleanableBytes = 256_000L
                        )
                    ),
                    initialSubPage = SettingsMenuPage.SMART_FEATURES,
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
                    onResetAllSettings = {},
                    onToggleSmartCache = { smartToggleValue = it },
                    onToggleClearUnnecessaryCacheOnExit = { exitCleanValue = it },
                    onToggleAutoClean24h = { auto24hValue = it },
                    onToggleAutoClean7d = { auto7dValue = it },
                    onToggleAutoClean14d = { auto14dValue = it },
                    onCleanUnnecessaryCacheNow = { cleanNowClicks++ },
                    onDeepCleanCacheNow = { deepCleanClicks++ }
                )
            }
        }

        val listNode = composeRule.onNodeWithTag("settings_subpage_list")
        listNode.performScrollToNode(hasTestTag("toggle_smart_cache"))
        composeRule.onNodeWithTag("toggle_smart_cache").assertIsDisplayed().performClick()
        listNode.performScrollToNode(hasTestTag("toggle_clear_cache_on_exit"))
        composeRule.onNodeWithTag("toggle_clear_cache_on_exit").assertIsDisplayed().performClick()
        listNode.performScrollToNode(hasTestTag("clean_unnecessary_cache_now_btn"))
        composeRule.onNodeWithTag("smart_cache_stats_text").assertDoesNotExist()
        composeRule.onNodeWithTag("unnecessary_cache_stats_text").assertDoesNotExist()
        composeRule.onNodeWithTag("deep_clean_stats_text").assertDoesNotExist()
        composeRule.onNodeWithTag("smart_cache_cleanup_status").assertDoesNotExist()

        composeRule.onNodeWithTag("clean_unnecessary_cache_now_btn").assertIsDisplayed().performClick()
        assertEquals(0, cleanNowClicks)
        composeRule.onNodeWithTag("smart_clean_confirm_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("cache_clean_dialog_items_list").assertIsDisplayed()
        composeRule.onNodeWithTag("smart_clean_confirm_btn").assertIsDisplayed().performClick()

        listNode.performScrollToNode(hasTestTag("deep_clean_cache_btn"))
        composeRule.onNodeWithTag("deep_clean_cache_btn").assertIsDisplayed().performClick()
        assertEquals(0, deepCleanClicks)
        composeRule.onNodeWithTag("deep_clean_confirm_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("cache_clean_dialog_items_list").assertIsDisplayed()
        composeRule.onNodeWithTag("deep_clean_confirm_btn").assertIsDisplayed().performClick()

        listNode.performScrollToNode(hasTestTag("toggle_auto_clean_24h"))
        composeRule.onNodeWithTag("toggle_auto_clean_24h").assertIsDisplayed().performClick()
        listNode.performScrollToNode(hasTestTag("toggle_auto_clean_7d"))
        composeRule.onNodeWithTag("toggle_auto_clean_7d").assertIsDisplayed().performClick()
        listNode.performScrollToNode(hasTestTag("toggle_auto_clean_14d"))
        composeRule.onNodeWithTag("toggle_auto_clean_14d").assertIsDisplayed().performClick()

        assertEquals(false, smartToggleValue)
        assertEquals(false, exitCleanValue)
        assertEquals(false, auto24hValue)
        assertEquals(false, auto7dValue)
        assertEquals(true, auto14dValue)
        assertEquals(1, cleanNowClicks)
        assertEquals(1, deepCleanClicks)
    }

    @Test
    fun `scheduled cleanup runs daily at 24h and removes cache older than 3 days every 7 days`() {
        val baseTime = 1_800_000_000_000L
        val d0 = SmartCacheManager.evaluateScheduledCleanup(lastDailyMs = 0L, lastWeeklyMs = 0L, nowMs = baseTime)
        assertTrue(d0.dailyDue)
        assertFalse(d0.weeklyDue)
        assertTrue(d0.initializeWeeklyTimestamp)

        val dSoon = SmartCacheManager.evaluateScheduledCleanup(
            lastDailyMs = baseTime,
            lastWeeklyMs = baseTime,
            nowMs = baseTime + 12L * 60L * 60L * 1000L
        )
        assertFalse(dSoon.dailyDue)
        assertFalse(dSoon.weeklyDue)

        val dDaily = SmartCacheManager.evaluateScheduledCleanup(
            lastDailyMs = baseTime,
            lastWeeklyMs = baseTime,
            nowMs = baseTime + SmartCacheManager.DAILY_CLEAN_INTERVAL_MS
        )
        assertTrue(dDaily.dailyDue)
        assertFalse(dDaily.weeklyDue)

        val dWeekly = SmartCacheManager.evaluateScheduledCleanup(
            lastDailyMs = baseTime + SmartCacheManager.DAILY_CLEAN_INTERVAL_MS * 6,
            lastWeeklyMs = baseTime,
            nowMs = baseTime + SmartCacheManager.WEEKLY_CLEAN_INTERVAL_MS
        )
        assertTrue(dWeekly.dailyDue)
        assertTrue(dWeekly.weeklyDue)

        // Create image_cache files: journal (protected), fresh (2 days old), stale (4 days old)
        val imageCacheDir = File(context.cacheDir, "image_cache").apply { mkdirs() }
        val journalFile = File(imageCacheDir, "journal").apply {
            writeText("journal")
            setLastModified(baseTime - 10L * 24L * 60L * 60L * 1000L)
        }
        val freshImg = File(imageCacheDir, "fresh.0").apply {
            writeText("fresh")
            setLastModified(baseTime - 2L * 24L * 60L * 60L * 1000L)
        }
        val staleImg = File(imageCacheDir, "stale.0").apply {
            writeText("stale")
            setLastModified(baseTime - 4L * 24L * 60L * 60L * 1000L)
        }
        val blobDir = File(context.cacheDir, "blob_downloads").apply { mkdirs() }
        val staleBlob = File(blobDir, "old.tmp").apply {
            writeText("old")
            setLastModified(baseTime - 4L * 24L * 60L * 60L * 1000L)
        }
        val freshBlob = File(blobDir, "new.tmp").apply {
            writeText("new")
            setLastModified(baseTime - 1L * 24L * 60L * 60L * 1000L)
        }

        val (deletedCount, _) = SmartCacheManager.cleanStaleCacheFilesOlderThan(
            context = context,
            maxAgeMs = SmartCacheManager.WEEKLY_STALE_CACHE_AGE_MS,
            nowMs = baseTime
        )
        assertEquals(1, deletedCount)
        assertTrue("Coil journal must be kept", journalFile.exists())
        assertTrue("2-day-old image cache must be kept", freshImg.exists())
        assertTrue("4-day-old image cache must be preserved for UI fast startup", staleImg.exists())
        assertTrue("1-day-old blob temp must be kept", freshBlob.exists())
        assertFalse("4-day-old blob temp must be deleted", staleBlob.exists())
    }

    @Test
    fun `evaluateTieredScheduledCleanup initializes first run and respects individual intervals`() {
        val base = 1_900_000_000_000L
        val init = SmartCacheManager.evaluateTieredScheduledCleanup(
            enable24h = true,
            enable7d = true,
            enable14d = false,
            last24hMs = 0L,
            last7dMs = 0L,
            last14dMs = 0L,
            nowMs = base
        )
        assertTrue(init.init24h)
        assertTrue(init.init7d)
        assertFalse(init.init14d)
        assertFalse(init.clean24hDue)
        assertFalse(init.clean7dDue)
        assertFalse(init.clean14dDue)

        val day1 = SmartCacheManager.evaluateTieredScheduledCleanup(
            enable24h = true,
            enable7d = true,
            enable14d = true,
            last24hMs = base,
            last7dMs = base,
            last14dMs = base,
            nowMs = base + SmartCacheManager.DAILY_CLEAN_INTERVAL_MS
        )
        assertTrue(day1.clean24hDue)
        assertFalse(day1.clean7dDue)
        assertFalse(day1.clean14dDue)

        val day7 = SmartCacheManager.evaluateTieredScheduledCleanup(
            enable24h = false,
            enable7d = true,
            enable14d = true,
            last24hMs = base,
            last7dMs = base,
            last14dMs = base,
            nowMs = base + SmartCacheManager.WEEKLY_CLEAN_INTERVAL_MS
        )
        assertFalse(day7.clean24hDue)
        assertTrue(day7.clean7dDue)
        assertFalse(day7.clean14dDue)

        val day14 = SmartCacheManager.evaluateTieredScheduledCleanup(
            enable24h = true,
            enable7d = true,
            enable14d = true,
            last24hMs = base + SmartCacheManager.DAILY_CLEAN_INTERVAL_MS * 14,
            last7dMs = base + SmartCacheManager.WEEKLY_CLEAN_INTERVAL_MS * 2,
            last14dMs = base,
            nowMs = base + SmartCacheManager.FORTNIGHTLY_CLEAN_INTERVAL_MS
        )
        assertFalse(day14.clean24hDue)
        assertFalse(day14.clean7dDue)
        assertTrue(day14.clean14dDue)
    }

    @Test
    fun `runForegroundTieredCleanupIfDue cleans only the due tier buckets`() {
        val prefs = context.getSharedPreferences("browson_cache_schedule", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val now = 2_000_000_000_000L

        val screenshotsDir = File(context.cacheDir, "screenshots").apply { mkdirs() }
        val shotFile = File(screenshotsDir, "tmp_shot.png").apply { writeText("png") }
        val httpTempDir = File(context.cacheDir, "WebView/Default/Cache/Cache_Data/temp").apply { mkdirs() }
        val httpTempFile = File(httpTempDir, "stage.tmp").apply { writeText("http") }
        val swDir = File(context.dataDir, "app_webview/Default/Service Worker/CacheStorage").apply { mkdirs() }
        val swFile = File(swDir, "asset.bin").apply { writeText("sw") }

        // First run only initializes timestamps without wiping files.
        val first = SmartCacheManager.runForegroundTieredCleanupIfDue(
            context = context,
            activeNormalTabIds = emptySet(),
            retainActiveSmartCache = true,
            smartCacheEnabled = true,
            enable24h = true,
            enable7d = true,
            enable14d = true,
            nowMs = now,
            onPruneUnsavedSites = { error("Should not prune on init") }
        )
        assertNull(first)
        assertTrue(shotFile.exists())
        assertTrue(httpTempFile.exists())
        assertTrue(swFile.exists())

        // 24h elapsed -> only 24h targets deleted; 7d and 14d untouched.
        var prunedCount = 0
        val after24h = SmartCacheManager.runForegroundTieredCleanupIfDue(
            context = context,
            activeNormalTabIds = emptySet(),
            retainActiveSmartCache = true,
            smartCacheEnabled = true,
            enable24h = true,
            enable7d = true,
            enable14d = true,
            nowMs = now + SmartCacheManager.DAILY_CLEAN_INTERVAL_MS,
            onPruneUnsavedSites = {
                prunedCount++
                1
            }
        )
        assertNotNull(after24h)
        assertFalse(shotFile.exists())
        assertTrue(httpTempFile.exists())
        assertTrue(swFile.exists())
        assertEquals(0, prunedCount)

        // 7d elapsed -> HTTP temp cleaned and unsaved-sites callback invoked; 14d untouched.
        val after7d = SmartCacheManager.runForegroundTieredCleanupIfDue(
            context = context,
            activeNormalTabIds = emptySet(),
            retainActiveSmartCache = true,
            smartCacheEnabled = true,
            enable24h = true,
            enable7d = true,
            enable14d = true,
            nowMs = now + SmartCacheManager.WEEKLY_CLEAN_INTERVAL_MS,
            onPruneUnsavedSites = {
                prunedCount++
                1
            }
        )
        assertNotNull(after7d)
        assertFalse(httpTempFile.exists())
        assertTrue(swFile.exists())
        assertEquals(1, prunedCount)

        // 14d elapsed -> shader/code & Service Worker CacheStorage cleaned.
        val after14d = SmartCacheManager.runForegroundTieredCleanupIfDue(
            context = context,
            activeNormalTabIds = emptySet(),
            retainActiveSmartCache = true,
            smartCacheEnabled = true,
            enable24h = true,
            enable7d = true,
            enable14d = true,
            nowMs = now + SmartCacheManager.FORTNIGHTLY_CLEAN_INTERVAL_MS
        )
        assertNotNull(after14d)
        assertFalse(swFile.exists())
    }
}
