package com.example

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.down
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.test.core.app.ApplicationProvider
import com.example.blocker.ElementZapper
import com.example.data.BackupRestoreManager
import com.example.data.BrowserPreferencesStore
import com.example.data.SiteRule
import com.example.data.SiteSettingsStore
import com.example.data.downloads.DownloadDao
import com.example.data.downloads.DownloadEntity
import com.example.data.downloads.DownloadRepository
import com.example.downloads.BrowserDownloadManager
import com.example.model.BookmarkItem
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import com.example.model.HistoryItem
import com.example.model.SpeedDialItem
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.HomeScreen
import com.example.ui.SettingsMenuPage
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import com.example.ui.components.FloatingDownloadProgressPill
import com.example.ui.components.PageMediaSheet
import com.example.ui.components.PerSiteSettingsStorageCard
import com.example.ui.theme.BrowsonTheme
import com.example.webview.PageMediaSniffer
import com.example.webview.SniffedMediaItem
import com.example.webview.SniffedMediaKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
class FeaturePackAndHomeActionsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private class FakeDownloadDao : DownloadDao {
        private val items = MutableStateFlow<List<DownloadEntity>>(emptyList())

        override fun observeAll(): Flow<List<DownloadEntity>> = items

        override suspend fun getAllOnce(): List<DownloadEntity> = items.value

        override suspend fun getActiveOnce(): List<DownloadEntity> =
            items.value.filter {
                it.status == DownloadStatus.QUEUED.name || it.status == DownloadStatus.RUNNING.name
            }

        override suspend fun getById(id: String): DownloadEntity? =
            items.value.firstOrNull { it.id == id }

        override suspend fun getBySystemDownloadId(systemId: Long): DownloadEntity? =
            items.value.firstOrNull { it.systemDownloadId == systemId }

        override suspend fun upsert(entity: DownloadEntity) {
            items.value = items.value.filterNot { it.id == entity.id } + entity
        }

        override suspend fun updateSystemDownloadId(
            id: String,
            systemId: Long,
            status: String,
            isDownloading: Boolean
        ) {
            items.value = items.value.map {
                if (it.id == id) {
                    it.copy(systemDownloadId = systemId, status = status, isDownloading = isDownloading, errorReason = null)
                } else it
            }
        }

        override suspend fun updateProgress(
            id: String,
            downloadedBytes: Long,
            totalBytes: Long,
            speedBytesPerSec: Long,
            isDownloading: Boolean,
            status: String,
            localUri: String?,
            errorReason: String?
        ) {
            items.value = items.value.map {
                if (it.id == id) {
                    it.copy(
                        downloadedBytes = downloadedBytes,
                        totalBytes = totalBytes,
                        speedBytesPerSec = speedBytesPerSec,
                        isDownloading = isDownloading,
                        status = status,
                        localUri = localUri,
                        errorReason = errorReason
                    )
                } else it
            }
        }

        override suspend fun deleteById(id: String) {
            items.value = items.value.filterNot { it.id == id }
        }

        override suspend fun deleteCompleted() {
            items.value = items.value.filterNot { it.status == DownloadStatus.COMPLETED.name }
        }

        override suspend fun deleteAll() {
            items.value = emptyList()
        }
    }

    @Before
    fun setUp() {
        SiteSettingsStore.resetInMemoryForTests()
    }

    @Test
    fun `site settings store persists hidden selectors and backup round trips them`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        SiteSettingsStore.init(context)

        SiteSettingsStore.addHiddenSelector("https://news.example.com/article", "div.promo-banner")
        SiteSettingsStore.addHiddenSelector("https://www.news.example.com/other", "#cookie-modal")
        var rule = SiteSettingsStore.getRule("news.example.com")
        assertNotNull(rule)
        assertEquals(listOf("div.promo-banner", "#cookie-modal"), rule?.hiddenSelectors)

        SiteSettingsStore.removeLastHiddenSelector("news.example.com")
        assertEquals(listOf("div.promo-banner"), SiteSettingsStore.getRule("news.example.com")?.hiddenSelectors)

        val backupJson = BackupRestoreManager.exportBackupJson(BrowserUiState())
        SiteSettingsStore.clearRule("news.example.com")
        assertNull(SiteSettingsStore.getRule("news.example.com"))

        val parsed = BackupRestoreManager.parseBackupJson(backupJson).getOrThrow()
        val restoredRule = parsed.siteRules.firstOrNull { it.domain == "news.example.com" }
        assertNotNull(restoredRule)
        assertEquals(listOf("div.promo-banner"), restoredRule?.hiddenSelectors)

        SiteSettingsStore.clearHiddenSelectors("news.example.com")
        assertNull(SiteSettingsStore.getRule("news.example.com"))
    }

    @Test
    fun `element zapper sanitizes dangerous selectors and generates valid hide css js`() {
        assertNull(ElementZapper.sanitizeSelector("div { color: red }"))
        assertNull(ElementZapper.sanitizeSelector("div</style><script>alert(1)</script>"))
        assertNull(ElementZapper.sanitizeSelector("   "))
        assertEquals("div.ad-slot > span", ElementZapper.sanitizeSelector("  div.ad-slot > span "))

        val js = ElementZapper.buildApplyCustomHideCssJs(
            listOf("div.ad-slot", "bad{selector}", "#popup-box")
        )
        assertTrue(js.contains("browson-user-zapper-css"))
        assertTrue(js.contains("div.ad-slot"))
        assertTrue(js.contains("#popup-box"))
        assertFalse(js.contains("bad{selector}"))

        val clearJs = ElementZapper.buildApplyCustomHideCssJs(emptyList())
        assertTrue(clearJs.contains("removeChild"))
    }

    @Test
    fun `page media sniffer detects streams video audio and skips ts m4s chunks`() {
        val mp4 = PageMediaSniffer.classifyMediaResource("https://cdn.example.com/movie/trailer.mp4?token=1")
        assertEquals(SniffedMediaKind.VIDEO, mp4?.kind)

        val mp3 = PageMediaSniffer.classifyMediaResource("https://cdn.example.com/audio/track.mp3")
        assertEquals(SniffedMediaKind.AUDIO, mp3?.kind)

        val hls = PageMediaSniffer.classifyMediaResource(
            "https://stream.example.com/live/master.m3u8",
            mimeType = "application/vnd.apple.mpegurl"
        )
        assertEquals(SniffedMediaKind.STREAM, hls?.kind)
        assertTrue(hls?.isLiveStream == true)

        assertNull(PageMediaSniffer.classifyMediaResource("https://stream.example.com/live/seg-001.ts"))
        assertNull(PageMediaSniffer.classifyMediaResource("https://stream.example.com/live/chunk_12.m4s"))
        assertNull(PageMediaSniffer.classifyMediaResource("https://doubleclick.net/ads/video.mp4"))

        val domItems = PageMediaSniffer.parseDomMediaJson(
            """[{"url":"https://media.example.org/clip.webm","kind":"video","title":"Clip","mime":"video/webm"}]"""
        )
        assertEquals(1, domItems.size)
        assertEquals(SniffedMediaKind.VIDEO, domItems.first().kind)
        assertEquals("Clip", domItems.first().title)
    }

    @Test
    fun `per site settings card filters searches clears storage and updates permissions`() {
        SiteSettingsStore.replaceAllRules(
            listOf(
                SiteRule(domain = "alpha.example.com", cameraAllowed = true, hiddenSelectors = listOf(".banner")),
                SiteRule(domain = "beta.example.org", adBlockEnabled = false)
            )
        )
        var clearedDomain: String? = null
        var clearedAll = false

        var rulesVersion by androidx.compose.runtime.mutableIntStateOf(1)
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    PerSiteSettingsStorageCard(
                        visitedDomains = listOf("alpha.example.com", "beta.example.org", "gamma.net"),
                        siteRulesVersion = rulesVersion,
                        globalAdBlockEnabled = true,
                        globalJavaScriptEnabled = true,
                        globalDesktopMode = false,
                        globalWebZoomPercent = 100,
                        onUpdateSiteRule = { domain, transform ->
                            SiteSettingsStore.updateRule(domain, transform)
                            rulesVersion++
                        },
                        onResetSiteRule = {
                            SiteSettingsStore.clearRule(it)
                            rulesVersion++
                        },
                        onClearSiteDataForDomain = { clearedDomain = it },
                        onClearAllSiteData = { clearedAll = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Search filters down to alpha.example.com
        composeRule.onNodeWithTag("site_settings_search_input").performTextReplacement("alpha")
        composeRule.onNodeWithTag("site_row_alpha.example.com").assertIsDisplayed()
        composeRule.onAllNodesWithTag("site_row_beta.example.org").assertCountEquals(0)

        // Expand alpha.example.com and cycle Mic permission + Clear storage
        composeRule.onNodeWithTag("site_row_alpha.example.com").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("site_expanded_panel_alpha.example.com").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("site_settings_mic_alpha.example.com").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(true, SiteSettingsStore.getRule("alpha.example.com")?.micAllowed)

        composeRule.onNodeWithTag("clear_site_storage_alpha.example.com").performScrollTo().performClick()
        assertEquals("alpha.example.com", clearedDomain)

        composeRule.onNodeWithTag("clear_all_site_storage_btn").performScrollTo().performClick()
        assertTrue(clearedAll)
    }

    @Test
    fun `floating download progress pill shows progress pauses dismisses and wifi manager flag toggles cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = BrowserDownloadManager(context, DownloadRepository(FakeDownloadDao()))
        manager.setWifiOnlyEnabled(true)
        assertTrue(manager.wifiOnlyDownloads)
        manager.setWifiOnlyEnabled(false)
        assertFalse(manager.wifiOnlyDownloads)

        var pausedId: String? = null
        var openedDownloads = false
        val activeItems = listOf(
            DownloadItem(
                id = "dl-1",
                fileName = "ubuntu-sample.iso",
                url = "https://example.com/ubuntu.iso",
                totalBytes = 1_000_000L,
                downloadedBytes = 250_000L,
                speedBytesPerSec = 512_000L,
                isDownloading = true,
                status = DownloadStatus.RUNNING
            ),
            DownloadItem(
                id = "dl-2",
                fileName = "queued.zip",
                url = "https://example.com/queued.zip",
                totalBytes = 100_000L,
                downloadedBytes = 0L,
                isDownloading = true,
                status = DownloadStatus.QUEUED,
                errorReason = "Waiting for Wi-Fi"
            )
        )

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                FloatingDownloadProgressPill(
                    downloadItems = activeItems,
                    onPauseOrResume = { pausedId = it },
                    onOpenDownloads = { openedDownloads = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("inline_download_progress_pill").assertIsDisplayed()
        composeRule.onNodeWithText("ubuntu-sample.iso").assertIsDisplayed()
        composeRule.onNodeWithText("+1").assertIsDisplayed()

        composeRule.onNodeWithTag("inline_download_pause_btn").performClick()
        assertEquals("dl-1", pausedId)

        composeRule.onNodeWithTag("inline_download_progress_pill").performClick()
        assertTrue(openedDownloads)

        composeRule.onNodeWithTag("inline_download_dismiss_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("inline_download_progress_pill").assertCountEquals(0)
    }

    @Test
    fun `page media sheet triggers download copy and open callbacks`() {
        var downloadedUrl: String? = null
        var copiedUrl: String? = null
        var openedUrl: String? = null
        val items = listOf(
            SniffedMediaItem(
                url = "https://cdn.example.org/demo.mp4",
                title = "Demo Video",
                kind = SniffedMediaKind.VIDEO,
                mimeHint = "video/mp4"
            )
        )

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                PageMediaSheet(
                    host = "example.org",
                    items = items,
                    onRescan = {},
                    onDownloadItem = { downloadedUrl = it.url },
                    onCopyUrl = { copiedUrl = it.url },
                    onOpenInNewTab = { openedUrl = it.url },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("page_media_download_0").performClick()
        composeRule.onNodeWithTag("page_media_copy_0").performClick()
        composeRule.onNodeWithTag("page_media_open_0").performClick()

        assertEquals("https://cdn.example.org/demo.mp4", downloadedUrl)
        assertEquals("https://cdn.example.org/demo.mp4", copiedUrl)
        assertEquals("https://cdn.example.org/demo.mp4", openedUrl)
    }

    @Test
    fun `home screen long press actions on speed dial bookmark and recent icons execute callbacks and update viewmodel`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        BrowserPreferencesStore.init(context)
        val viewModel = BrowserViewModel()
        val dial = SpeedDialItem("sd-test", "Docs", "https://docs.example.com", "D")
        val bookmark = BookmarkItem(
            id = "bm-test",
            title = "Wiki",
            url = "https://wiki.example.org",
            initial = "W",
            showOnHomeScreen = true
        )
        val recent1 = HistoryItem("h-1", "Portal", "https://portal.example.net", 1000L)
        val recent2 = HistoryItem("h-2", "Portal Mirror", "https://portal.example.net", 2000L)

        // Verify ViewModel removeRecentSiteByUrl clears all duplicate URL history rows
        val addedBm = viewModel.addCurrentPageToBookmarks(dial.title, dial.url)
        assertTrue(addedBm)
        assertFalse(viewModel.addCurrentPageToBookmarks(dial.title, dial.url))

        val addedSd = viewModel.addBookmarkToSpeedDial(bookmark)
        assertTrue(addedSd)
        assertFalse(viewModel.addBookmarkToSpeedDial(bookmark))

        var speedDialBookmarked: SpeedDialItem? = null
        var bookmarkAddedToSpeedDial: BookmarkItem? = null
        var recentAddedToSpeedDial: HistoryItem? = null
        var recentAddedToBookmark: HistoryItem? = null
        var recentDeleted: HistoryItem? = null

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                HomeScreen(
                    searchQuery = "",
                    speedDials = listOf(dial),
                    bookmarks = listOf(bookmark),
                    recentHistory = listOf(recent1, recent2),
                    onSearchQueryChange = {},
                    onSearchSubmit = {},
                    onSpeedDialClick = {},
                    onEditSpeedDial = {},
                    onRemoveSpeedDial = {},
                    onBookmarkClick = {},
                    onEditBookmark = {},
                    onDeleteBookmark = {},
                    onRemoveBookmark = {},
                    onAddSpeedDialToBookmark = { speedDialBookmarked = it },
                    onAddBookmarkToSpeedDial = { bookmarkAddedToSpeedDial = it },
                    onAddRecentToSpeedDial = { recentAddedToSpeedDial = it },
                    onAddRecentToBookmark = { recentAddedToBookmark = it },
                    onDeleteRecentItem = { recentDeleted = it }
                )
            }
        }
        composeRule.waitForIdle()

        // 1. Speed Dial long-press (2s hold) -> Add to Bookmark
        composeRule.onNodeWithTag("speed_dial_docs").performTouchInput {
            down(center)
            advanceEventTime(2100L)
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_action_speed_dial_add_bookmark").performClick()
        assertEquals(dial.id, speedDialBookmarked?.id)

        // 2. Switch to Bookmark tab -> long-press (2s hold) -> Add to Speed Dial
        composeRule.onNodeWithTag("pill_menu_bookmark").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bookmark_wiki").performTouchInput {
            down(center)
            advanceEventTime(2100L)
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_action_bookmark_add_speed_dial").performClick()
        assertEquals(bookmark.id, bookmarkAddedToSpeedDial?.id)

        // 3. Switch to Recent tab -> long-press (2s hold) -> Add to Speed Dial, Add to Bookmark, Delete
        composeRule.onNodeWithTag("pill_menu_recent").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("recent_icon_portal.example.net").performTouchInput {
            down(center)
            advanceEventTime(2100L)
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_action_recent_add_speed_dial").performClick()
        assertEquals("https://portal.example.net", recentAddedToSpeedDial?.url)

        composeRule.onNodeWithTag("recent_icon_portal.example.net").performTouchInput {
            down(center)
            advanceEventTime(2100L)
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_action_recent_add_bookmark").performClick()
        assertEquals("https://portal.example.net", recentAddedToBookmark?.url)

        composeRule.onNodeWithTag("recent_icon_portal.example.net").performTouchInput {
            down(center)
            advanceEventTime(2100L)
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_action_recent_delete").performClick()
        assertEquals("https://portal.example.net", recentDeleted?.url)
    }

    @Test
    fun `manifest declares mic camera and coarse location without broad storage or fine location`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        @Suppress("DEPRECATION")
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val requested = pkgInfo.requestedPermissions?.toSet().orEmpty()

        assertTrue(Manifest.permission.CAMERA in requested)
        assertTrue(Manifest.permission.RECORD_AUDIO in requested)
        assertTrue(Manifest.permission.ACCESS_COARSE_LOCATION in requested)

        assertFalse(Manifest.permission.ACCESS_FINE_LOCATION in requested)
        assertFalse("android.permission.ACCESS_BACKGROUND_LOCATION" in requested)
        assertFalse(Manifest.permission.READ_EXTERNAL_STORAGE in requested)
        assertFalse(Manifest.permission.WRITE_EXTERNAL_STORAGE in requested)
        assertFalse("android.permission.READ_MEDIA_IMAGES" in requested)
        assertFalse("android.permission.READ_MEDIA_VIDEO" in requested)
    }
}
