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
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.down
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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

        override suspend fun updateFailureMetadata(
            id: String,
            lastPhase: String?,
            failureCategory: String?,
            recoveryHint: String?
        ) {
            items.value = items.value.map {
                if (it.id == id) {
                    it.copy(
                        lastPhase = lastPhase,
                        failureCategory = failureCategory,
                        recoveryHint = recoveryHint
                    )
                } else it
            }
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
    fun `floating download progress pill auto hides after 2 seconds even when downloads screen was opened`() {
        val showPill = MutableStateFlow(true)
        var openedDownloads = false
        val activeItems = listOf(
            DownloadItem(
                id = "dl-auto-hide",
                fileName = "movie.mp4",
                url = "https://example.com/movie.mp4",
                totalBytes = 10_000_000L,
                downloadedBytes = 1_000_000L,
                speedBytesPerSec = 500_000L,
                isDownloading = true,
                status = DownloadStatus.RUNNING
            )
        )

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            val isVisible by showPill.collectAsStateWithLifecycle()
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                FloatingDownloadProgressPill(
                    downloadItems = activeItems,
                    visible = isVisible,
                    onPauseOrResume = {},
                    onOpenDownloads = {
                        openedDownloads = true
                        showPill.value = false
                    }
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.onNodeWithTag("inline_download_progress_pill").assertIsDisplayed()

        composeRule.onNodeWithTag("inline_download_progress_pill").performClick()
        assertTrue(openedDownloads)
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.onAllNodesWithTag("inline_download_progress_pill").assertCountEquals(0)

        composeRule.mainClock.advanceTimeBy(2000L)
        showPill.value = true
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.onAllNodesWithTag("inline_download_progress_pill").assertCountEquals(0)
    }

    @Test
    fun `floating download progress pill skips queued downloads and shows only once per session`() {
        val queuedOnly = listOf(
            DownloadItem(
                id = "dl-q-only",
                fileName = "queued-first.zip",
                url = "https://example.com/queued-first.zip",
                totalBytes = 5_000_000L,
                downloadedBytes = 0L,
                isDownloading = true,
                status = DownloadStatus.QUEUED
            )
        )
        val itemsFlow = MutableStateFlow(queuedOnly)

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            val items by itemsFlow.collectAsStateWithLifecycle()
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                FloatingDownloadProgressPill(
                    downloadItems = items,
                    onPauseOrResume = {},
                    onOpenDownloads = {}
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(300L)
        // Must NOT show when download is added in queue
        composeRule.onAllNodesWithTag("inline_download_progress_pill").assertCountEquals(0)

        // First active running download shows the pill once
        val running = DownloadItem(
            id = "dl-run-1",
            fileName = "movie.mp4",
            url = "https://example.com/movie.mp4",
            totalBytes = 10_000_000L,
            downloadedBytes = 1_000_000L,
            speedBytesPerSec = 500_000L,
            isDownloading = true,
            status = DownloadStatus.RUNNING
        )
        itemsFlow.value = listOf(running)
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.onNodeWithTag("inline_download_progress_pill").assertIsDisplayed()

        // Auto-hides after 2 seconds
        composeRule.mainClock.advanceTimeBy(2200L)
        composeRule.onAllNodesWithTag("inline_download_progress_pill").assertCountEquals(0)

        // Adding another download to queue must NOT show the preview pill again
        val queuedSecond = DownloadItem(
            id = "dl-q-2",
            fileName = "second.zip",
            url = "https://example.com/second.zip",
            totalBytes = 8_000_000L,
            downloadedBytes = 0L,
            isDownloading = true,
            status = DownloadStatus.QUEUED
        )
        itemsFlow.value = listOf(running, queuedSecond)
        composeRule.mainClock.advanceTimeBy(500L)
        composeRule.onAllNodesWithTag("inline_download_progress_pill").assertCountEquals(0)

        // Even when the queued download starts running during the same session, pill stays hidden
        itemsFlow.value = listOf(queuedSecond.copy(status = DownloadStatus.RUNNING))
        composeRule.mainClock.advanceTimeBy(500L)
        composeRule.onAllNodesWithTag("inline_download_progress_pill").assertCountEquals(0)

        // Once all downloads finish and a brand-new download starts later, pill shows once again
        itemsFlow.value = emptyList()
        composeRule.mainClock.advanceTimeBy(200L)
        itemsFlow.value = listOf(running.copy(id = "dl-run-new", fileName = "next.mp4"))
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.onNodeWithTag("inline_download_progress_pill").assertIsDisplayed()
    }

    @Test
    fun `page media sniffer extracts size quality and audio language from url dom and manifests`() {
        val richVideo = PageMediaSniffer.classifyMediaResource(
            url = "https://cdn.example.com/videos/episode_1080p.mp4?clen=52428800&lang=hi",
            titleHint = "Episode 1 Dual Audio"
        )
        assertNotNull(richVideo)
        assertEquals(SniffedMediaKind.VIDEO, richVideo?.kind)
        assertEquals(52_428_800L, richVideo?.sizeBytes)
        assertEquals("50.0 MB", PageMediaSniffer.formatMediaSize(richVideo?.sizeBytes))
        assertEquals("1080p", richVideo?.qualityLabel)
        assertEquals("Hindi", richVideo?.audioLanguage)

        val domItems = PageMediaSniffer.parseDomMediaJson(
            """[{"url":"https://media.example.org/movie.webm","kind":"video","title":"Movie","mime":"video/webm","quality":"1920x1080","sizeBytes":104857600,"audioLanguage":"en,ja"}]"""
        )
        assertEquals(1, domItems.size)
        assertEquals(104_857_600L, domItems.first().sizeBytes)
        assertEquals("1080p", domItems.first().qualityLabel)
        assertEquals("English, Japanese", domItems.first().audioLanguage)

        val hlsManifest = """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="English",LANGUAGE="en",DEFAULT=YES
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="Hindi",LANGUAGE="hi"
            #EXT-X-STREAM-INF:BANDWIDTH=4500000,RESOLUTION=1920x1080,AUDIO="aud"
            1080p.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=1800000,RESOLUTION=1280x720,AUDIO="aud"
            720p.m3u8
        """.trimIndent()
        val parsedHls = PageMediaSniffer.parseHlsMasterManifest(hlsManifest)
        assertEquals("1080p / 720p (4.5 Mbps)", parsedHls.qualityLabel)
        assertEquals("English, Hindi", parsedHls.audioLanguage)

        val dashManifest = """
            <MPD>
              <Period>
                <AdaptationSet contentType="video" mimeType="video/mp4">
                  <Representation width="3840" height="2160" bandwidth="8200000"/>
                  <Representation width="1920" height="1080" bandwidth="4000000"/>
                </AdaptationSet>
                <AdaptationSet contentType="audio" mimeType="audio/mp4" lang="es"/>
                <AdaptationSet contentType="audio" mimeType="audio/mp4" lang="en"/>
              </Period>
            </MPD>
        """.trimIndent()
        val parsedDash = PageMediaSniffer.parseDashManifest(dashManifest)
        assertEquals("4K / 1080p (8.2 Mbps)", parsedDash.qualityLabel)
        assertEquals("Spanish, English", parsedDash.audioLanguage)

        val merged = PageMediaSniffer.mergeMediaLists(
            existing = listOf(
                SniffedMediaItem(
                    url = "https://media.example.org/movie.webm",
                    title = "Movie",
                    kind = SniffedMediaKind.VIDEO,
                    sizeBytes = 104_857_600L,
                    qualityLabel = "1080p",
                    audioLanguage = "English"
                )
            ),
            incoming = listOf(
                SniffedMediaItem(
                    url = "https://media.example.org/movie.webm",
                    title = "Movie",
                    kind = SniffedMediaKind.VIDEO
                )
            )
        )
        assertEquals(1, merged.size)
        assertEquals(104_857_600L, merged.first().sizeBytes)
        assertEquals("1080p", merged.first().qualityLabel)
        assertEquals("English", merged.first().audioLanguage)
    }

    @Test
    fun `page media sheet shows size quality audio language and omits bottom website folders`() {
        var downloadedUrl: String? = null
        var openedUrl: String? = null
        val items = listOf(
            SniffedMediaItem(
                url = "https://cdn.example.org/demo_1080p.mp4",
                title = "Demo Video",
                kind = SniffedMediaKind.VIDEO,
                mimeHint = "video/mp4",
                sizeBytes = 25_600_000L,
                qualityLabel = "1080p",
                audioLanguage = "English, Hindi"
            ),
            SniffedMediaItem(
                url = "https://cdn.example.org/live/master.m3u8",
                title = "Live Stream",
                kind = SniffedMediaKind.STREAM,
                mimeHint = "application/vnd.apple.mpegurl",
                isLiveStream = true,
                isMetadataLoading = true
            )
        )

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                PageMediaSheet(
                    host = "example.org",
                    items = items,
                    onRescan = {},
                    onDownloadItem = { downloadedUrl = it.url },
                    onOpenInNewTab = { openedUrl = it.url },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        // URL below title and Copy button must not be shown
        composeRule.onAllNodesWithText("https://cdn.example.org/demo_1080p.mp4", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithTag("page_media_copy_0").assertCountEquals(0)

        composeRule.onNodeWithTag("page_media_quality_0").assertIsDisplayed()
        composeRule.onNodeWithText("Quality: 1080p").assertIsDisplayed()
        composeRule.onNodeWithTag("page_media_audio_lang_0").assertIsDisplayed()
        composeRule.onNodeWithText("Audio: English, Hindi").assertIsDisplayed()
        composeRule.onNodeWithTag("page_media_size_0").performScrollTo().assertIsDisplayed()

        // 3 stacked rows: (1) Playing/duration/size (no HLS/DASH/format badge), (2) Quality, (3) Audio
        composeRule.onAllNodesWithTag("page_media_tech_0").assertCountEquals(0)
        val t0 = composeRule.onNodeWithTag("page_media_type_duration_row_0").getUnclippedBoundsInRoot()
        val q0 = composeRule.onNodeWithTag("page_media_quality_0").getUnclippedBoundsInRoot()
        val a0 = composeRule.onNodeWithTag("page_media_audio_lang_0").getUnclippedBoundsInRoot()
        val s0 = composeRule.onNodeWithTag("page_media_size_0").getUnclippedBoundsInRoot()
        assertTrue("Size badge should be inside top row above Quality row", s0.bottom.value <= q0.top.value)
        assertTrue("Quality row should appear below top metadata row", q0.top.value >= t0.bottom.value)
        assertTrue("Audio row should appear below Quality row", a0.top.value >= q0.bottom.value)

        // Open pill on left, Download pill on right
        composeRule.onNodeWithTag("page_media_open_0").performScrollTo()
        val openBounds = composeRule.onNodeWithTag("page_media_open_0").getUnclippedBoundsInRoot()
        val downloadBounds = composeRule.onNodeWithTag("page_media_download_0").getUnclippedBoundsInRoot()
        assertTrue("Open button should be left of Download button", openBounds.right.value <= downloadBounds.left.value + 1f)

        composeRule.onNodeWithTag("page_media_download_0").performScrollTo().performClick()
        composeRule.onNodeWithTag("page_media_open_0").performScrollTo().performClick()

        // Switch to Stream/Live category to inspect the live stream item
        composeRule.onNodeWithTag("page_media_filter_stream").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("page_media_size_0").assertCountEquals(0)
        composeRule.onNodeWithTag("page_media_quality_0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("page_media_audio_lang_0").performScrollTo().assertIsDisplayed()

        assertEquals("https://cdn.example.org/demo_1080p.mp4", downloadedUrl)
        assertEquals("https://cdn.example.org/demo_1080p.mp4", openedUrl)
    }

    @Test
    fun `media grabber settings shows wishlist and blocklist folders on top and opens dedicated pages with floating add`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        BrowserPreferencesStore.init(context)
        val viewModel = BrowserViewModel()
        viewModel.clearMediaGrabberWishlist()
        viewModel.clearMediaGrabberBlacklist()

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                SettingsScreen(
                    uiState = state,
                    initialSubPage = SettingsMenuPage.MEDIA_VIDEOS,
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
                    onAddMediaGrabberWishlistSite = viewModel::addMediaGrabberWishlistSite,
                    onRemoveMediaGrabberWishlistSite = viewModel::removeMediaGrabberWishlistSite,
                    onClearMediaGrabberWishlist = viewModel::clearMediaGrabberWishlist,
                    onAddMediaGrabberBlacklistSite = viewModel::addMediaGrabberBlacklistSite,
                    onRemoveMediaGrabberBlacklistSite = viewModel::removeMediaGrabberBlacklistSite,
                    onClearMediaGrabberBlacklist = viewModel::clearMediaGrabberBlacklist
                )
            }
        }
        composeRule.waitForIdle()

        // Both Wish list and Blocklist folders are positioned ABOVE Media Detection
        composeRule.onNodeWithTag("settings_media_grabber_folders_top").assertIsDisplayed()
        composeRule.onNodeWithTag("media_grabber_wishlist_folder_card").assertIsDisplayed()
        composeRule.onNodeWithTag("media_grabber_blacklist_folder_card").assertIsDisplayed()
        val foldersTop = composeRule.onNodeWithTag("settings_media_grabber_folders_top").getBoundsInRoot().top
        val detectionTop = composeRule.onNodeWithTag("settings_media_videos_content").getBoundsInRoot().top
        assertTrue(foldersTop < detectionTop)

        // Tap Wish list folder -> opens dedicated Wish list page with floating + button
        composeRule.onNodeWithTag("media_grabber_wishlist_folder_card").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_media_grabber_wishlist").assertIsDisplayed()
        composeRule.onNodeWithTag("media_grabber_wishlist_empty_text").assertIsDisplayed()
        composeRule.onNodeWithTag("media_grabber_wishlist_fab_add").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("media_grabber_wishlist_manual_input").performTextReplacement("https://www.vimeo.com/123")
        composeRule.onNodeWithTag("media_grabber_wishlist_manual_confirm_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("media_grabber_wishlist_item_vimeo.com").assertIsDisplayed()

        // Back button returns to Media/Video Grabber settings page
        composeRule.onNodeWithTag("settings_subpage_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_media_videos").assertIsDisplayed()

        // Tap Blocklist folder -> opens dedicated Blocklist page with floating + button
        composeRule.onNodeWithTag("media_grabber_blacklist_folder_card").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_media_grabber_blacklist").assertIsDisplayed()
        composeRule.onNodeWithTag("media_grabber_blacklist_empty_text").assertIsDisplayed()
        composeRule.onNodeWithTag("media_grabber_blacklist_fab_add").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("media_grabber_blacklist_manual_input").performTextReplacement("ads.example.org")
        composeRule.onNodeWithTag("media_grabber_blacklist_manual_confirm_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("media_grabber_blacklist_item_ads.example.org").assertIsDisplayed()

        composeRule.onNodeWithTag("media_grabber_blacklist_remove_ads.example.org").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("media_grabber_blacklist_empty_text").assertIsDisplayed()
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

    @Test
    fun `page media sniffer classifies proxy and header-typed streams preserves referer and suppresses mse blobs and variants`() {
        val headerItem = PageMediaSniffer.classifyMediaResource(
            url = "https://cdn.vidcloud.se/v/abc123",
            titleHint = "Episode 1",
            requestHeaders = mapOf(
                "Sec-Fetch-Dest" to "video",
                "Referer" to "https://vidcloud.se/s-1/embed"
            )
        )
        assertNotNull(headerItem)
        assertEquals(SniffedMediaKind.VIDEO, headerItem?.kind)
        assertEquals("https://vidcloud.se/s-1/embed", headerItem?.refererUrl)

        val proxyStream = PageMediaSniffer.classifyMediaResource(
            url = "https://proxy.example.org/stream?url=https%3A%2F%2Fxanivsrc3.org%2Fvideo%2Fa-master.m3u8"
        )
        assertNotNull(proxyStream)
        assertEquals(SniffedMediaKind.STREAM, proxyStream?.kind)

        // Subtitles and init fragments are ignored
        assertNull(PageMediaSniffer.classifyMediaResource("https://cdn.example.org/subs/en.vtt"))
        assertNull(PageMediaSniffer.classifyMediaResource("https://cdn.example.org/init-v1.mp4"))

        // Bridge JSON preserves refererUrl and suppresses MSE blob once real HTTP stream is present,
        // and suppresses redundant variant playlist on same host as master playlist
        val bridgeItems = PageMediaSniffer.parseFrameBridgeMediaJson(
            """
            {
              "items": [
                {
                  "url": "blob:https://xanime.app/1234-5678",
                  "kind": "video",
                  "refererUrl": "https://xanime.app/title/92532/32060152-episode-16",
                  "isMseBlob": true
                },
                {
                  "url": "https://xanivsrc3.org/v1/a-index-f1-v1-a1.ico",
                  "kind": "stream",
                  "mime": "application/vnd.apple.mpegurl",
                  "refererUrl": "https://xanime.app/title/92532/32060152-episode-16",
                  "isVariantPlaylist": true
                },
                {
                  "url": "https://xanivsrc3.org/v1/a-master.m3u8?t=1",
                  "kind": "stream",
                  "mime": "application/vnd.apple.mpegurl",
                  "refererUrl": "https://xanime.app/title/92532/32060152-episode-16",
                  "isVariantPlaylist": false
                }
              ]
            }
            """.trimIndent(),
            pageTitle = "Episode 16"
        )
        val merged = PageMediaSniffer.mergeMediaLists(emptyList(), bridgeItems)
        assertEquals(1, merged.size)
        assertEquals("https://xanivsrc3.org/v1/a-master.m3u8?t=1", merged.first().url)
        assertEquals("https://xanime.app/title/92532/32060152-episode-16", merged.first().refererUrl)

        // Even an un-flagged video blob (isMseBlob == false) is hidden once a real HTTP stream exists
        val unflaggedBlob = SniffedMediaItem(
            url = "blob:https://toono.app/unflagged-video-blob",
            kind = SniffedMediaKind.VIDEO,
            title = "Episode 1",
            refererUrl = "https://toono.app/episode/1/",
            isMseBlob = false
        )
        val mergedWithUnflaggedBlob = PageMediaSniffer.mergeMediaLists(listOf(unflaggedBlob), bridgeItems)
        assertEquals(1, mergedWithUnflaggedBlob.size)
        assertEquals("https://xanivsrc3.org/v1/a-master.m3u8?t=1", mergedWithUnflaggedBlob.first().url)

        // Single-variant media playlist parses duration fallback and AVERAGE-BANDWIDTH
        val singleVariant = """
            #EXTM3U
            #EXT-X-STREAM-INF:AVERAGE-BANDWIDTH=2400000,RESOLUTION=1280x720
            720p/index.m3u8
        """.trimIndent()
        assertEquals("720p • 2.4 Mbps", PageMediaSniffer.parseHlsMasterManifest(singleVariant).qualityLabel)

        val mediaPlaylist = """
            #EXTM3U
            #EXTINF:10.0,
            seg1.ts
            #EXTINF:125.0,
            seg2.ts
        """.trimIndent()
        assertEquals("HLS • 2m 15s", PageMediaSniffer.parseHlsMasterManifest(mediaPlaylist).qualityLabel)

        // SPA episode switches clear old media while fragment-only hashes do not
        assertTrue(
            com.example.webview.WebViewSessionBinder.hasSpaRouteOrEpisodeChanged(
                "https://reanime.cz/watch/demon-slayer?ep=1&lang=sub",
                "https://reanime.cz/watch/demon-slayer?ep=2&lang=sub"
            )
        )
        assertFalse(
            com.example.webview.WebViewSessionBinder.hasSpaRouteOrEpisodeChanged(
                "https://anikage.cc/anime/watch/oui9FXBSdF?ep=1#player",
                "https://anikage.cc/anime/watch/oui9FXBSdF?ep=1#comments"
            )
        )
    }

    @Test
    fun `recent collapses subpages searches and mobile subdomains into a single home url entry`() {
        val visits = listOf(
            HistoryItem("y1", "YouTube", "https://youtube.com", 1000L),
            HistoryItem("y2", "cats - YouTube", "https://m.youtube.com/results?search_query=cats", 2000L),
            HistoryItem("y3", "Funny Video - YouTube", "https://m.youtube.com/watch?v=abc123", 3000L),
            HistoryItem("y4", "Another Video - YouTube", "http://www.youtube.com/watch?v=def456", 4000L),
            HistoryItem("w1", "Wikipedia", "https://en.wikipedia.org/wiki/Kotlin", 2500L)
        )
        val unique = com.example.model.buildUniqueRecentSiteItems(visits)
        assertEquals(2, unique.size)

        val youtube = unique[0]
        assertEquals("https://youtube.com", youtube.url)
        assertEquals("youtube.com", youtube.title)
        assertEquals(4000L, youtube.timestamp)

        val wiki = unique[1]
        assertEquals("https://en.wikipedia.org", wiki.url)
        assertEquals("en.wikipedia.org", wiki.title)

        // Removing the single home URL clears all YouTube visits from Recent
        val viewModel = BrowserViewModel()
        val stateField = viewModel::class.java.getDeclaredField("_uiState").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val stateFlow = stateField.get(viewModel) as kotlinx.coroutines.flow.MutableStateFlow<com.example.ui.BrowserUiState>
        stateFlow.value = stateFlow.value.copy(historyItems = visits)
        viewModel.removeRecentSiteByUrl("https://youtube.com")
        assertEquals(listOf("w1"), viewModel.uiState.value.historyItems.map { it.id })
    }

    @Test
    fun `mergeMediaLists keeps variant playlist from different video path on same CDN host`() {
        val video1Master = SniffedMediaItem(
            url = "https://cdn.example.com/videos/alpha/master.m3u8",
            title = "Alpha",
            kind = SniffedMediaKind.STREAM,
            isVariantPlaylist = false
        )
        val video1Variant = SniffedMediaItem(
            url = "https://cdn.example.com/videos/alpha/720p.m3u8",
            title = "Alpha 720p",
            kind = SniffedMediaKind.STREAM,
            isVariantPlaylist = true
        )
        val video2Variant = SniffedMediaItem(
            url = "https://cdn.example.com/videos/beta/720p.m3u8",
            title = "Beta 720p",
            kind = SniffedMediaKind.STREAM,
            isVariantPlaylist = true
        )

        val merged = PageMediaSniffer.mergeMediaLists(
            existing = listOf(video1Master),
            incoming = listOf(video1Variant, video2Variant)
        )
        val urls = merged.map { it.url }
        assertTrue(video1Master.url in urls)
        assertFalse("Same-directory variant should dedupe against master", video1Variant.url in urls)
        assertTrue("Different-video variant on same host must be kept", video2Variant.url in urls)
    }

    @Test
    fun `manifest parsers detect DRM live streams estimated size and available qualities`() {
        val hlsDrmLive = """
            #EXTM3U
            #EXT-X-KEY:METHOD=SAMPLE-AES,URI="skd://license.example.com",KEYFORMAT="com.apple.streamingkeydelivery"
            #EXT-X-STREAM-INF:BANDWIDTH=4000000,RESOLUTION=1920x1080
            1080p.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2000000,RESOLUTION=1280x720
            720p.m3u8
            #EXTINF:6.0,
            seg1.ts
        """.trimIndent()
        val parsedHls = PageMediaSniffer.parseHlsMasterManifest(hlsDrmLive)
        assertTrue(parsedHls.isDrmProtected)
        assertTrue(parsedHls.isLive)
        assertEquals(listOf("1080p", "720p"), parsedHls.availableQualities)
        assertEquals(null, parsedHls.sizeBytes)

        val dashVod = """
            <MPD type="static" mediaPresentationDuration="PT2M0S">
              <Period>
                <AdaptationSet contentType="video">
                  <ContentProtection schemeIdUri="urn:uuid:edef8ba9-79d6-4ace-a3c8-27dcd51d21ed"/>
                  <Representation width="1920" height="1080" bandwidth="2000000"></Representation>
                  <Representation width="854" height="480" bandwidth="800000"></Representation>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()
        val parsedDash = PageMediaSniffer.parseDashManifest(dashVod)
        assertTrue(parsedDash.isDrmProtected)
        assertFalse(parsedDash.isLive)
        assertEquals(120.0, parsedDash.durationSeconds, 0.01)
        assertEquals(30_000_000L, parsedDash.sizeBytes)
        assertEquals(listOf("1080p", "480p"), parsedDash.availableQualities)
    }

    @Test
    fun `cookie origin scoping and failed probe ttl cache behave safely`() {
        assertTrue(PageMediaSniffer.sameSiteCookieAllowed("https://cdn.example.com/v.mp4", "https://www.example.com/watch"))
        assertFalse(PageMediaSniffer.sameSiteCookieAllowed("https://thirdparty-cdn.net/v.mp4", "https://www.example.com/watch"))

        PageMediaSniffer.clearFailedProbeCache()
        val testUrl = "https://cdn.example.org/missing-403.mp4"
        assertFalse(PageMediaSniffer.isProbeRecentlyFailed(testUrl, nowMs = 1000L))
        PageMediaSniffer.recordProbeFailure(testUrl, nowMs = 1000L)
        assertTrue(PageMediaSniffer.isProbeRecentlyFailed(testUrl, nowMs = 30_000L))
        assertFalse(PageMediaSniffer.isProbeRecentlyFailed(testUrl, nowMs = 62_000L))
    }

    @Test
    fun `page media sheet supports filters clear button DRM badge and hides unknown metadata`() {
        var cleared = false
        val items = listOf(
            SniffedMediaItem(
                url = "https://cdn.example.org/drm_movie.mpd",
                title = "DRM Movie",
                kind = SniffedMediaKind.STREAM,
                isLiveStream = false,
                isDrmProtected = true,
                estimatedSizeBytes = 120_000_000L,
                availableQualities = listOf("1080p", "720p")
            ),
            SniffedMediaItem(
                url = "https://cdn.example.org/song.mp3",
                title = "Theme Song",
                kind = SniffedMediaKind.AUDIO
            )
        )

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                PageMediaSheet(
                    host = "example.org",
                    items = items,
                    onRescan = {},
                    onDownloadItem = {},
                    onOpenInNewTab = {},
                    onClearItems = { cleared = true },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Scanned Media").assertIsDisplayed()
        composeRule.onAllNodesWithTag("page_media_clear_btn").assertCountEquals(0)
        composeRule.onAllNodesWithTag("page_media_count_badge").assertCountEquals(0)
        val rescanBounds = composeRule.onNodeWithTag("page_media_rescan_btn").getUnclippedBoundsInRoot()
        val titleBounds = composeRule.onNodeWithTag("page_media_title").getUnclippedBoundsInRoot()
        assertTrue("Refresh icon should be right of Scanned Media title", titleBounds.right.value <= rescanBounds.left.value + 1f)
        composeRule.onAllNodesWithTag("page_media_filter_all").assertCountEquals(0)
        composeRule.onNodeWithTag("page_media_filter_video").assertIsDisplayed()
        composeRule.onNodeWithTag("page_media_filter_stream").assertIsDisplayed()
        composeRule.onNodeWithTag("page_media_filter_audio").assertIsDisplayed()
        composeRule.onNodeWithText("Video (0)").assertIsDisplayed()
        composeRule.onNodeWithText("Stream (1)").assertIsDisplayed()
        composeRule.onNodeWithText("Music (1)").assertIsDisplayed()
        val videoBounds = composeRule.onNodeWithTag("page_media_filter_video").getUnclippedBoundsInRoot()
        val streamBounds = composeRule.onNodeWithTag("page_media_filter_stream").getUnclippedBoundsInRoot()
        val musicBounds = composeRule.onNodeWithTag("page_media_filter_audio").getUnclippedBoundsInRoot()
        assertTrue("Video should be left of Stream", videoBounds.right.value <= streamBounds.left.value + 1f)
        assertTrue("Stream should be left of Music", streamBounds.right.value <= musicBounds.left.value + 1f)
        assertTrue("All 3 pills should sit on a single row", kotlin.math.abs(videoBounds.top.value - musicBounds.top.value) < 2f)
        composeRule.onNodeWithTag("page_media_drm_0").assertIsDisplayed()
        composeRule.onNodeWithTag("page_media_download_0").assertIsNotEnabled()
        composeRule.onAllNodesWithText("Unknown", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("Copy", substring = true).assertCountEquals(0)

        composeRule.onNodeWithTag("page_media_filter_audio").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Theme Song").assertIsDisplayed()
        composeRule.onAllNodesWithText("DRM Movie").assertCountEquals(0)
        assertFalse(cleared)
    }

    @Test
    fun `page media sheet categorizes main videos above other media and omits live stream badge`() {
        val otherVideo = SniffedMediaItem(
            url = "https://cdn.example.org/idle.mp4",
            title = "Idle Video",
            kind = SniffedMediaKind.VIDEO,
            qualityLabel = "1080p",
            audioLanguage = "English",
            sizeBytes = 50_000_000L,
            isLiveStream = true,
            detectedAtMs = 9000L
        )
        val otherAudio = SniffedMediaItem(
            url = "https://cdn.example.org/track.mp3",
            title = "Bg Audio",
            kind = SniffedMediaKind.AUDIO,
            detectedAtMs = 8000L
        )
        val otherPlayingNoQuality = SniffedMediaItem(
            url = "https://cdn.example.org/playing_no_q.mp4",
            title = "Playing Plain",
            kind = SniffedMediaKind.VIDEO,
            isPlaying = true,
            sizeBytes = 10_000_000L,
            detectedAtMs = 7000L
        )
        val playingQS = SniffedMediaItem(
            url = "https://cdn.example.org/playing_qs.mp4",
            title = "Playing Quality Size",
            kind = SniffedMediaKind.VIDEO,
            qualityLabel = "720p",
            sizeBytes = 25_000_000L,
            isPlaying = true,
            detectedAtMs = 3000L
        )
        val playingQA = SniffedMediaItem(
            url = "https://cdn.example.org/playing_qa.m3u8",
            title = "Playing Quality Audio",
            kind = SniffedMediaKind.STREAM,
            qualityLabel = "1080p",
            audioLanguage = "English",
            isLiveStream = true,
            isPlaying = true,
            detectedAtMs = 2000L
        )
        val playingFull = SniffedMediaItem(
            url = "https://cdn.example.org/playing_full.m3u8",
            title = "Playing Full HD",
            kind = SniffedMediaKind.STREAM,
            qualityLabel = "2160p",
            audioLanguage = "Hindi, English",
            sizeBytes = 120_000_000L,
            isPlaying = true,
            detectedAtMs = 500L
        )

        val merged = PageMediaSniffer.mergeMediaLists(
            existing = emptyList(),
            incoming = listOf(otherVideo, otherAudio, otherPlayingNoQuality, playingQS, playingQA, playingFull)
        )
        assertEquals(
            listOf(
                playingFull.url,
                playingQA.url,
                playingQS.url,
                otherVideo.url,
                otherPlayingNoQuality.url,
                otherAudio.url
            ),
            merged.map { it.url }
        )

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                PageMediaSheet(
                    host = "example.org",
                    items = listOf(otherVideo, otherAudio, otherPlayingNoQuality, playingQS, playingQA, playingFull),
                    onRescan = {},
                    onDownloadItem = {},
                    onOpenInNewTab = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("Live stream").assertCountEquals(0)
        composeRule.onNodeWithTag("page_media_section_main").assertIsDisplayed()
        composeRule.onAllNodesWithTag("page_media_section_other").assertCountEquals(0)
    }

    @Test
    fun `classifyMediaResource extracts all qualities and languages without English or 720p title poisoning`() {
        val pageTitle = "Download Avengers: Doomsday 2026 Hindi-Tamil-Telugu-English Line Multi Audio V4 HQ-HDTC 720p - 480p - 1080p"
        val item = PageMediaSniffer.classifyMediaResource(
            url = "https://stream.example.org/embed/master.m3u8",
            mimeType = "application/vnd.apple.mpegurl",
            titleHint = pageTitle
        )
        assertNotNull(item)
        assertEquals(listOf("1080p", "720p", "480p"), item!!.availableQualities)
        assertEquals("1080p / 720p / 480p", item.qualityLabel)
        assertEquals("Hindi, Tamil, Telugu, English", item.audioLanguage)

        // URL-specific quality and language take precedence over multi-value page title
        val urlSpecific = PageMediaSniffer.classifyMediaResource(
            url = "https://stream.example.org/video/bengali/1080p/index.m3u8",
            mimeType = "application/vnd.apple.mpegurl",
            titleHint = pageTitle
        )
        assertNotNull(urlSpecific)
        assertEquals("1080p", urlSpecific!!.qualityLabel)
        assertEquals("Bengali", urlSpecific.audioLanguage)
    }

    @Test
    fun `mergeMediaLists lets manifest metadata overwrite weak title guesses and dedupes language aliases`() {
        val titleGuess = SniffedMediaItem(
            url = "https://cdn.example.org/movie/master.m3u8",
            title = "Download Movie Hindi-Tamil-English 720p - 1080p",
            kind = SniffedMediaKind.STREAM,
            qualityLabel = "720p",
            audioLanguage = "English",
            availableQualities = listOf("720p"),
            hasManifestMetadata = false
        )
        val manifestResult = SniffedMediaItem(
            url = "https://cdn.example.org/movie/master.m3u8",
            title = "Download Movie Hindi-Tamil-English 720p - 1080p",
            kind = SniffedMediaKind.STREAM,
            qualityLabel = "1080p / 720p / 480p / 360p (4.5 Mbps)",
            audioLanguage = "Hindi, English, Bengali, Tamil, Telugu, hi, hin",
            availableQualities = listOf("1080p", "720p", "480p", "360p"),
            hasManifestMetadata = true
        )
        val merged = PageMediaSniffer.mergeMediaLists(
            existing = listOf(titleGuess),
            incoming = listOf(manifestResult)
        )
        assertEquals(1, merged.size)
        val item = merged.first()
        assertTrue(item.hasManifestMetadata)
        assertEquals("1080p / 720p / 480p / 360p (4.5 Mbps)", item.qualityLabel)
        assertEquals(listOf("1080p", "720p", "480p", "360p"), item.availableQualities)
        assertEquals("Hindi, English, Bengali, Tamil, Telugu", item.audioLanguage)

        // PageMediaSheet renders all qualities and languages for the upgraded item
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                PageMediaSheet(
                    host = "vegamovies34.co.in",
                    items = listOf(item),
                    onRescan = {},
                    onDownloadItem = {},
                    onOpenInNewTab = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Quality: 1080p / 720p / 480p / 360p (4.5 Mbps)").assertIsDisplayed()
        composeRule.onNodeWithText("Audio: Hindi, English, Bengali, Tamil, Telugu").assertIsDisplayed()
    }

    @Test
    fun `stream download popup shows audio language chips and updates selected audio across qualities`() {
        val audioOptions = listOf(
            com.example.model.StreamAudioOption("aud_hi", "Hindi", "hi", "https://cdn.example.org/a_hi.m3u8", isDefault = true),
            com.example.model.StreamAudioOption("aud_en", "English", "en", "https://cdn.example.org/a_en.m3u8"),
            com.example.model.StreamAudioOption("aud_bn", "Bengali", "bn", "https://cdn.example.org/a_bn.m3u8")
        )
        val qualityOptions = listOf(
            com.example.model.StreamQualityOption(
                id = "q_1080",
                label = "1080p",
                subtitle = "4.5 Mbps",
                height = 1080,
                bandwidth = 4_500_000L,
                variantUrl = "https://cdn.example.org/1080.m3u8",
                audioLabel = "Hindi",
                audioOptions = audioOptions,
                selectedAudioOption = audioOptions.first()
            ),
            com.example.model.StreamQualityOption(
                id = "q_720",
                label = "720p",
                subtitle = "2.2 Mbps",
                height = 720,
                bandwidth = 2_200_000L,
                variantUrl = "https://cdn.example.org/720.m3u8",
                audioLabel = "Hindi",
                audioOptions = audioOptions,
                selectedAudioOption = audioOptions.first()
            )
        )
        var pickedAudioId: String? = null
        val req = com.example.model.PendingDownloadRequest(
            id = "stream-multi-lang",
            url = "https://cdn.example.org/master.m3u8",
            fileName = "movie.mp4",
            mimeType = "video/mp4",
            isStreamConversion = true,
            streamQualityOptions = qualityOptions,
            selectedStreamOptionId = "q_1080",
            selectedAudioOptionId = "aud_hi"
        )
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                com.example.ui.components.AskForDownloadSheet(
                    request = req,
                    selectedLocationLabel = "Downloads",
                    selectedDirectoryType = android.os.Environment.DIRECTORY_DOWNLOADS,
                    isCustomTreeSelected = false,
                    onSelectPresetLocation = {},
                    onChooseCustomFolder = {},
                    onCancel = {},
                    onDownload = {},
                    onSelectStreamAudio = { pickedAudioId = it }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ask_download_audio_row").assertIsDisplayed()
        composeRule.onNodeWithTag("ask_download_audio_aud_bn").performClick()
        composeRule.waitForIdle()
        assertEquals("aud_bn", pickedAudioId)
        composeRule.onAllNodesWithText("Bengali").assertCountEquals(3) // chip + 2 quality rows
    }

    @Test
    fun `anikototv megaplay preserves multi quality list and dedupes variant playlists`() {
        val domItems = PageMediaSniffer.parseDomMediaJson(
            """
            [
              {
                "url": "https://megaplay.example/videos/197257/master.m3u8",
                "kind": "stream",
                "title": "File 197257 - MegaPlay",
                "mime": "application/vnd.apple.mpegurl",
                "refererUrl": "https://megaplay.example/embed/197257",
                "quality": "1080p / 720p / 360p",
                "availableQualities": ["1080p", "720p", "360p"],
                "hasManifestMetadata": true,
                "durationSeconds": 1420.5,
                "isVariantPlaylist": false
              }
            ]
            """.trimIndent()
        )
        assertEquals(1, domItems.size)
        assertEquals("1080p / 720p / 360p", domItems.first().qualityLabel)
        assertEquals(listOf("1080p", "720p", "360p"), domItems.first().availableQualities)
        assertTrue(domItems.first().hasManifestMetadata)
        assertEquals(1420.5, domItems.first().durationSeconds, 0.01)

        // Vague "720p (HD)" must be replaced by real resolutions like "1080p" or multi-quality manifest labels
        val vagueItem = SniffedMediaItem(
            url = "https://megaplay.example/videos/197257/master.m3u8",
            title = "File 197257 - MegaPlay",
            kind = SniffedMediaKind.STREAM,
            refererUrl = "https://megaplay.example/embed/197257",
            qualityLabel = "720p (HD)",
            isVariantPlaylist = false
        )
        val realSingle = SniffedMediaItem(
            url = "https://megaplay.example/videos/197257/master.m3u8",
            title = "File 197257 - MegaPlay",
            kind = SniffedMediaKind.STREAM,
            refererUrl = "https://megaplay.example/embed/197257",
            qualityLabel = "1080p",
            isVariantPlaylist = false
        )
        val upgradedSingle = PageMediaSniffer.mergeMediaLists(listOf(vagueItem), listOf(realSingle))
        assertEquals("1080p", upgradedSingle.first().qualityLabel)

        val masterWithManifest = domItems.first()
        val subDirVariant = SniffedMediaItem(
            url = "https://megaplay.example/videos/197257/720p/index.m3u8",
            title = "File 197257 - MegaPlay",
            kind = SniffedMediaKind.STREAM,
            refererUrl = "https://megaplay.example/embed/197257",
            qualityLabel = "720p (HD)",
            isVariantPlaylist = true
        )
        val differentHostSameEmbedVariant = SniffedMediaItem(
            url = "https://mirror-cdn.example/edge/720/playlist.m3u8",
            title = "File 197257 - MegaPlay",
            kind = SniffedMediaKind.STREAM,
            refererUrl = "https://megaplay.example/embed/197257",
            qualityLabel = "720p (HD)",
            isVariantPlaylist = true
        )
        val differentVideoSameHostVariant = SniffedMediaItem(
            url = "https://megaplay.example/videos/197258/720p/index.m3u8",
            title = "File 197258 - MegaPlay",
            kind = SniffedMediaKind.STREAM,
            refererUrl = "https://megaplay.example/embed/197258",
            qualityLabel = "720p",
            isVariantPlaylist = true
        )

        val deduped = PageMediaSniffer.mergeMediaLists(
            existing = listOf(vagueItem),
            incoming = listOf(masterWithManifest, subDirVariant, differentHostSameEmbedVariant, differentVideoSameHostVariant)
        )
        val urls = deduped.map { it.url }
        assertTrue(masterWithManifest.url in urls)
        assertFalse("Subdirectory variant must dedupe against master", subDirVariant.url in urls)
        assertFalse("Same-embed variant sharing referer and title must dedupe against master", differentHostSameEmbedVariant.url in urls)
        assertTrue("Different episode/title variant must be kept", differentVideoSameHostVariant.url in urls)
        assertEquals("1080p / 720p / 360p", deduped.first { it.url == masterWithManifest.url }.qualityLabel)

        val mediaOnlyPlaylist = """
            #EXTM3U
            #EXT-X-TARGETDURATION:6
            #EXTINF:6.0,
            seg_001.ts
            #EXTINF:6.0,
            seg_002.ts
            #EXT-X-ENDLIST
        """.trimIndent()
        assertTrue(PageMediaSniffer.parseHlsMasterManifest(mediaOnlyPlaylist).isMediaPlaylistOnly)

        val masterPlaylist = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=3200000,RESOLUTION=1920x1080
            1080p/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=1500000,RESOLUTION=1280x720
            720p/index.m3u8
        """.trimIndent()
        assertFalse(PageMediaSniffer.parseHlsMasterManifest(masterPlaylist).isMediaPlaylistOnly)
    }

    @Test
    fun `toono blue box menu regex parses FHD SD Auto and mergeMediaLists collapses 3 duplicate embed streams`() {
        val js = PageMediaSniffer.buildDomMediaExtractJs()
        // Verify the JS quality menu regex matches FHD, HD, SD, and "• Auto 360P SD"
        val regexMatch = Regex("""var qualRe = /(.+?)/i;""").find(js)
        assertNotNull("Expected qualRe inside buildDomMediaExtractJs()", regexMatch)
        val qualRegex = Regex(regexMatch!!.groupValues[1], RegexOption.IGNORE_CASE)
        listOf("• Auto 360P SD", "1080P FHD", "720P HD", "360P SD").forEach { label ->
            val m = qualRegex.find(label)
            assertNotNull("qualRe must match player menu label '$label'", m)
        }

        // Case 1: 3 HLS playlists from same embed where isVariantPlaylist=false and hasManifestMetadata=false
        val master = SniffedMediaItem(
            url = "https://stream.rareanimes.example/ep/blue-box-2x1/master.m3u8",
            title = "Embed Blue Box S02E01 [RareToonsIndia] | RareAnimes",
            kind = SniffedMediaKind.STREAM,
            refererUrl = "https://toono.app/episode/blue-box-2x1/",
            qualityLabel = "1080p / 720p / 360p",
            availableQualities = listOf("1080p", "720p", "360p"),
            isLiveStream = true,
            isVariantPlaylist = false,
            hasManifestMetadata = false
        )
        val variantIndex = SniffedMediaItem(
            url = "https://stream.rareanimes.example/ep/blue-box-2x1/index-v1-a1.m3u8",
            title = "Embed Blue Box S02E01 [RareToonsIndia] | RareAnimes",
            kind = SniffedMediaKind.STREAM,
            refererUrl = "https://toono.app/episode/blue-box-2x1/",
            isLiveStream = true,
            isVariantPlaylist = false,
            hasManifestMetadata = false
        )
        val variant360 = SniffedMediaItem(
            url = "https://stream.rareanimes.example/ep/blue-box-2x1/360p/index.m3u8",
            title = "Embed Blue Box S02E01 [RareToonsIndia] | RareAnimes",
            kind = SniffedMediaKind.STREAM,
            refererUrl = "https://toono.app/episode/blue-box-2x1/",
            isLiveStream = true,
            isVariantPlaylist = false,
            hasManifestMetadata = false
        )
        val otherEpisode = SniffedMediaItem(
            url = "https://stream.rareanimes.example/ep/blue-box-2x2/master.m3u8",
            title = "Embed Blue Box S02E02 [RareToonsIndia] | RareAnimes",
            kind = SniffedMediaKind.STREAM,
            refererUrl = "https://toono.app/episode/blue-box-2x2/",
            isLiveStream = true,
            isVariantPlaylist = false,
            hasManifestMetadata = false
        )
        val collapsed = PageMediaSniffer.mergeMediaLists(
            existing = emptyList(),
            incoming = listOf(master, variantIndex, variant360, otherEpisode)
        )
        assertEquals(2, collapsed.size)
        assertEquals(master.url, collapsed.first().url)
        assertEquals("1080p / 720p / 360p", collapsed.first().qualityLabel)
        assertTrue(collapsed.any { it.url == otherEpisode.url })

        // Case 2: 3 unverified streams in the exact same embed folder with blank/Auto quality collapse to 1
        val dup1 = SniffedMediaItem(
            url = "https://cdn.toono.example/s2e1/a.m3u8",
            title = "Embed Blue Box S02E01 [RareToonsIndia] | RareAnimes",
            kind = SniffedMediaKind.STREAM,
            refererUrl = "https://toono.app/episode/blue-box-2x1/",
            isLiveStream = true,
            detectedAtMs = 100L
        )
        val dup2 = dup1.copy(url = "https://cdn.toono.example/s2e1/b.m3u8", detectedAtMs = 200L)
        val dup3 = dup1.copy(url = "https://cdn.toono.example/s2e1/c.m3u8", detectedAtMs = 300L)
        val dedupedAuto = PageMediaSniffer.mergeMediaLists(emptyList(), listOf(dup1, dup2, dup3))
        assertEquals(1, dedupedAuto.size)
        assertEquals(dup3.url, dedupedAuto.first().url)
    }

    @Test
    fun `media grabber hides media smaller than 1 MB and keeps 1 MB or larger and unknown size items`() {
        val under1MbDirect = SniffedMediaItem(
            url = "https://cdn.example.com/tiny.mp4",
            title = "Tiny Clip",
            kind = SniffedMediaKind.VIDEO,
            sizeBytes = PageMediaSniffer.MIN_VISIBLE_MEDIA_SIZE_BYTES - 1L
        )
        val under1MbEstimated = SniffedMediaItem(
            url = "https://cdn.example.com/small-stream/master.m3u8",
            title = "Small Stream",
            kind = SniffedMediaKind.STREAM,
            estimatedSizeBytes = 750_000L
        )
        val exact1Mb = SniffedMediaItem(
            url = "https://cdn.example.com/exact.mp4",
            title = "Exact One MB",
            kind = SniffedMediaKind.VIDEO,
            sizeBytes = PageMediaSniffer.MIN_VISIBLE_MEDIA_SIZE_BYTES
        )
        val unknownSize = SniffedMediaItem(
            url = "https://cdn.example.com/pending.mp4",
            title = "Pending Size",
            kind = SniffedMediaKind.VIDEO,
            sizeBytes = null
        )

        val merged = PageMediaSniffer.mergeMediaLists(
            existing = emptyList(),
            incoming = listOf(under1MbDirect, under1MbEstimated, exact1Mb, unknownSize)
        )
        assertEquals(2, merged.size)
        assertTrue(merged.any { it.url == exact1Mb.url })
        assertTrue(merged.any { it.url == unknownSize.url })
        assertFalse(merged.any { it.url == under1MbDirect.url })
        assertFalse(merged.any { it.url == under1MbEstimated.url })

        // When a later probe reveals unknownSize is < 1 MB, it is removed from the merged list
        val afterProbe = PageMediaSniffer.mergeMediaLists(
            existing = merged,
            incoming = listOf(unknownSize.copy(sizeBytes = 512_000L))
        )
        assertEquals(listOf(exact1Mb.url), afterProbe.map { it.url })

        // PageMediaSheet also hides < 1 MB items directly from counts and cards
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                PageMediaSheet(
                    host = "cdn.example.com",
                    items = listOf(under1MbDirect, exact1Mb),
                    onRescan = {},
                    onDownloadItem = {},
                    onOpenInNewTab = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Video (1)").assertIsDisplayed()
        composeRule.onNodeWithText("Exact One MB").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Tiny Clip").fetchSemanticsNodes().size)
    }
}


