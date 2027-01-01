package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.BackupRestoreManager
import com.example.data.BrowserPreferencesStore
import com.example.model.StreamQualityOption
import com.example.ui.BrowserUiState
import com.example.ui.SettingsMenuPage
import com.example.ui.SettingsScreen
import com.example.ui.components.PageMediaSheet
import com.example.ui.theme.BrowsonTheme
import com.example.webview.MediaFilterConfig
import com.example.webview.PageMediaSniffer
import com.example.webview.SniffedMediaItem
import com.example.webview.SniffedMediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MediaFilterTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun optionListsAndLabelsMatchSpecification() {
        assertEquals(
            listOf(15, 30, 45, 60, 120, 180, 300, 600, 900, 1200),
            PageMediaSniffer.TIME_FILTER_OPTIONS_SECONDS
        )
        assertEquals(
            listOf(
                "15 sec", "30 sec", "45 sec", "1 min", "2 min",
                "3 min", "5 min", "10 min", "15 min", "20 min"
            ),
            PageMediaSniffer.TIME_FILTER_OPTIONS_SECONDS.map { PageMediaSniffer.formatTimeFilterLabel(it) }
        )

        val mb = 1024L * 1024L
        assertEquals(
            listOf(
                500L * 1024L, 1L * mb, 2L * mb, 3L * mb, 5L * mb,
                10L * mb, 15L * mb, 20L * mb, 30L * mb, 40L * mb
            ),
            PageMediaSniffer.SIZE_FILTER_OPTIONS_BYTES
        )
        assertEquals(
            listOf(
                "500 KB", "1 MB", "2 MB", "3 MB", "5 MB",
                "10 MB", "15 MB", "20 MB", "30 MB", "40 MB"
            ),
            PageMediaSniffer.SIZE_FILTER_OPTIONS_BYTES.map { PageMediaSniffer.formatSizeFilterLabel(it) }
        )

        assertEquals(listOf(240, 360, 480, 560, 720, 1080), PageMediaSniffer.QUALITY_LIMIT_OPTIONS)
        assertEquals(
            listOf("240p", "360p", "480p", "560p", "720p", "1080p"),
            PageMediaSniffer.QUALITY_LIMIT_OPTIONS.map { PageMediaSniffer.formatQualityLimitLabel(it) }
        )
    }

    @Test
    fun timeFilterExcludesBelowLimitAndKeepsUnknownAndLive() {
        val filter = MediaFilterConfig(enabled = true, minDurationSeconds = 120, minSizeBytes = 500L * 1024L, maxQualityHeight = 1080)
        val tooShort = SniffedMediaItem(
            url = "https://cdn.example.com/short.mp4",
            title = "Short",
            kind = SniffedMediaKind.VIDEO,
            durationSeconds = 119.5,
            sizeBytes = 5L * 1024L * 1024L
        )
        val exact = tooShort.copy(url = "https://cdn.example.com/exact.mp4", durationSeconds = 120.0)
        val longer = tooShort.copy(url = "https://cdn.example.com/long.mp4", durationSeconds = 300.0)
        val unknownDuration = tooShort.copy(url = "https://cdn.example.com/unknown.mp4", durationSeconds = 0.0)
        val liveStream = tooShort.copy(
            url = "https://cdn.example.com/live.m3u8",
            kind = SniffedMediaKind.STREAM,
            durationSeconds = 10.0,
            isLiveStream = true,
            hasManifestMetadata = true
        )

        assertFalse(PageMediaSniffer.matchesMediaFilter(tooShort, filter))
        assertTrue(PageMediaSniffer.matchesMediaFilter(exact, filter))
        assertTrue(PageMediaSniffer.matchesMediaFilter(longer, filter))
        assertTrue(PageMediaSniffer.matchesMediaFilter(unknownDuration, filter))
        assertTrue(PageMediaSniffer.matchesMediaFilter(liveStream, filter))
    }

    @Test
    fun sizeFilterExcludesBelowLimitAndHonors500Kb() {
        val mb = 1024L * 1024L
        val filter500Kb = MediaFilterConfig(enabled = true, minDurationSeconds = 15, minSizeBytes = 500L * 1024L, maxQualityHeight = 1080)
        val filter10Mb = MediaFilterConfig(enabled = true, minDurationSeconds = 15, minSizeBytes = 10L * mb, maxQualityHeight = 1080)

        val item400Kb = SniffedMediaItem("https://cdn.example.com/400k.mp4", "400KB", SniffedMediaKind.VIDEO, sizeBytes = 400L * 1024L)
        val item600Kb = item400Kb.copy(url = "https://cdn.example.com/600k.mp4", sizeBytes = 600L * 1024L)
        val item9Mb = item400Kb.copy(url = "https://cdn.example.com/9m.mp4", sizeBytes = 9L * mb)
        val item10Mb = item400Kb.copy(url = "https://cdn.example.com/10m.mp4", sizeBytes = 10L * mb)
        val itemUnknown = item400Kb.copy(url = "https://cdn.example.com/u.mp4", sizeBytes = null, estimatedSizeBytes = null)

        assertFalse(PageMediaSniffer.matchesMediaFilter(item400Kb, filter500Kb))
        assertTrue(PageMediaSniffer.matchesMediaFilter(item600Kb, filter500Kb))
        assertTrue(PageMediaSniffer.matchesMediaFilter(itemUnknown, filter500Kb))

        assertFalse(PageMediaSniffer.matchesMediaFilter(item9Mb, filter10Mb))
        assertTrue(PageMediaSniffer.matchesMediaFilter(item10Mb, filter10Mb))
        assertTrue(PageMediaSniffer.matchesMediaFilter(itemUnknown, filter10Mb))

        // mergeMediaLists should keep 600 KB items when minVisibleBytesForFilter is 500 KB
        val merged = PageMediaSniffer.mergeMediaLists(
            existing = emptyList(),
            incoming = listOf(item400Kb, item600Kb),
            minVisibleSizeBytes = PageMediaSniffer.minVisibleBytesForFilter(filter500Kb)
        )
        assertEquals(listOf(item600Kb.url), merged.map { it.url })
    }

    @Test
    fun qualityLimitFiltersMediaAndStreamOptionsAndSupports560p() {
        assertEquals(560, PageMediaSniffer.parseQualityHeight("560p"))
        assertEquals(2160, PageMediaSniffer.parseQualityHeight("4K UHD"))
        assertEquals(4320, PageMediaSniffer.parseQualityHeight("8K"))
        assertEquals(720, PageMediaSniffer.parseQualityHeight("1280x720"))

        val filter560 = MediaFilterConfig(enabled = true, minDurationSeconds = 15, minSizeBytes = 500L * 1024L, maxQualityHeight = 560)
        val item720Only = SniffedMediaItem(
            url = "https://cdn.example.com/720.mp4",
            title = "720p only",
            kind = SniffedMediaKind.VIDEO,
            qualityLabel = "720p",
            sizeBytes = 5L * 1024L * 1024L
        )
        val item560 = item720Only.copy(url = "https://cdn.example.com/560.mp4", qualityLabel = "560p")
        val multiQuality = SniffedMediaItem(
            url = "https://cdn.example.com/master.m3u8",
            title = "Multi",
            kind = SniffedMediaKind.STREAM,
            qualityLabel = "1080p",
            availableQualities = listOf("1080p", "720p", "560p", "480p", "360p"),
            sizeBytes = 15L * 1024L * 1024L
        )
        val audioOnly = SniffedMediaItem(
            url = "https://cdn.example.com/song.mp3",
            title = "Song",
            kind = SniffedMediaKind.AUDIO,
            qualityLabel = "320 kbps",
            sizeBytes = 5L * 1024L * 1024L
        )

        assertFalse(PageMediaSniffer.matchesMediaFilter(item720Only, filter560))
        assertTrue(PageMediaSniffer.matchesMediaFilter(item560, filter560))
        assertTrue(PageMediaSniffer.matchesMediaFilter(multiQuality, filter560))
        assertTrue(PageMediaSniffer.matchesMediaFilter(audioOnly, filter560))

        val capped = PageMediaSniffer.applyQualityLimitToItem(multiQuality, filter560)
        assertEquals(listOf("560p", "480p", "360p"), capped.availableQualities)
        assertEquals("560p", capped.qualityLabel)

        val streamOptions = listOf(
            StreamQualityOption(id = "v1080", label = "1080p", height = 1080),
            StreamQualityOption(id = "v720", label = "720p", height = 720),
            StreamQualityOption(id = "v560", label = "560p", height = 560),
            StreamQualityOption(id = "v480", label = "480p", height = 480),
            StreamQualityOption(id = "audio", label = "Audio Only", isAudioOnly = true)
        )
        val filteredStreamOptions = PageMediaSniffer.filterStreamQualityOptions(streamOptions, filter560)
        assertEquals(listOf("v560", "v480", "audio"), filteredStreamOptions.map { it.id })
    }

    @Test
    fun preferencesAndBackupRoundTripMediaFilterSettings() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        BrowserPreferencesStore.init(context)

        val original = BrowserUiState(
            mediaFilterEnabled = true,
            mediaFilterMinDurationSec = 300,
            mediaFilterMinSizeBytes = 10L * 1024L * 1024L,
            mediaFilterMaxQualityP = 560
        )
        BrowserPreferencesStore.saveSettings(original, sync = true)
        val loaded = BrowserPreferencesStore.applyToState(BrowserUiState())
        assertTrue(loaded.mediaFilterEnabled)
        assertEquals(300, loaded.mediaFilterMinDurationSec)
        assertEquals(10L * 1024L * 1024L, loaded.mediaFilterMinSizeBytes)
        assertEquals(560, loaded.mediaFilterMaxQualityP)

        val json = BackupRestoreManager.exportBackupJson(original)
        val parsed = BackupRestoreManager.parseBackupJson(json).getOrThrow()
        assertTrue(parsed.mediaFilterEnabled)
        assertEquals(300, parsed.mediaFilterMinDurationSec)
        assertEquals(10L * 1024L * 1024L, parsed.mediaFilterMinSizeBytes)
        assertEquals(560, parsed.mediaFilterMaxQualityP)
    }

    @androidx.compose.runtime.Composable
    private fun RenderMediaSettings(
        uiState: BrowserUiState,
        onToggleMediaFilter: (Boolean) -> Unit = {},
        onMediaFilterMinDurationChange: (Int) -> Unit = {},
        onMediaFilterMinSizeChange: (Long) -> Unit = {},
        onMediaFilterMaxQualityChange: (Int) -> Unit = {}
    ) {
        BrowsonTheme {
            SettingsScreen(
                uiState = uiState,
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
                onToggleMediaFilter = onToggleMediaFilter,
                onMediaFilterMinDurationChange = onMediaFilterMinDurationChange,
                onMediaFilterMinSizeChange = onMediaFilterMinSizeChange,
                onMediaFilterMaxQualityChange = onMediaFilterMaxQualityChange
            )
        }
    }

    @Test
    fun mediaGrabberSettingsShowsToggleAndThreeDropdownMenus() {
        var filterEnabled = false
        val selectedDuration = 60
        val selectedSize = 1024L * 1024L
        val selectedQuality = 1080

        composeRule.setContent {
            RenderMediaSettings(
                uiState = BrowserUiState(
                    mediaFilterEnabled = filterEnabled,
                    mediaFilterMinDurationSec = selectedDuration,
                    mediaFilterMinSizeBytes = selectedSize,
                    mediaFilterMaxQualityP = selectedQuality
                ),
                onToggleMediaFilter = { filterEnabled = it }
            )
        }

        // Toggle is present and dropdowns are disabled when filter is off
        composeRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("settings_media_filter_card"))
        composeRule.onNodeWithTag("settings_toggle_media_filter").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_media_filter_time_btn").assertIsNotEnabled()
        composeRule.onNodeWithTag("settings_media_filter_size_btn").assertIsNotEnabled()
        composeRule.onNodeWithTag("settings_media_filter_quality_btn").assertIsNotEnabled()

        // Enable filter and verify callback
        composeRule.onNodeWithTag("settings_toggle_media_filter").performClick()
        assertTrue(filterEnabled)
    }

    @Test
    fun mediaGrabberFilterDropdownsInvokeCallbacksWhenEnabled() {
        var selectedDuration = 60
        var selectedSize = 1024L * 1024L
        var selectedQuality = 1080

        composeRule.setContent {
            RenderMediaSettings(
                uiState = BrowserUiState(
                    mediaFilterEnabled = true,
                    mediaFilterMinDurationSec = selectedDuration,
                    mediaFilterMinSizeBytes = selectedSize,
                    mediaFilterMaxQualityP = selectedQuality
                ),
                onMediaFilterMinDurationChange = { selectedDuration = it },
                onMediaFilterMinSizeChange = { selectedSize = it },
                onMediaFilterMaxQualityChange = { selectedQuality = it }
            )
        }

        composeRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("settings_media_filter_card"))
        composeRule.onNodeWithTag("settings_media_filter_time_btn").assertIsEnabled().performClick()
        composeRule.onNodeWithTag("settings_media_filter_time_300").performClick()
        assertEquals(300, selectedDuration)

        composeRule.onNodeWithTag("settings_media_filter_size_btn").assertIsEnabled().performClick()
        composeRule.onNodeWithTag("settings_media_filter_size_${10L * 1024L * 1024L}").performClick()
        assertEquals(10L * 1024L * 1024L, selectedSize)

        composeRule.onNodeWithTag("settings_media_filter_quality_btn").assertIsEnabled().performClick()
        composeRule.onNodeWithTag("settings_media_filter_quality_560").performClick()
        assertEquals(560, selectedQuality)
    }

    @Test
    fun pageMediaSheetAppliesFilterAndShowsBanner() {
        val filter = MediaFilterConfig(
            enabled = true,
            minDurationSeconds = 120,
            minSizeBytes = 5L * 1024L * 1024L,
            maxQualityHeight = 720
        )
        val filteredOutShort = SniffedMediaItem(
            url = "https://cdn.example.com/short.mp4",
            title = "ShortClip",
            kind = SniffedMediaKind.VIDEO,
            durationSeconds = 30.0,
            sizeBytes = 8L * 1024L * 1024L,
            qualityLabel = "480p"
        )
        val visible = SniffedMediaItem(
            url = "https://cdn.example.com/valid.mp4",
            title = "ValidVideo",
            kind = SniffedMediaKind.VIDEO,
            durationSeconds = 180.0,
            sizeBytes = 12L * 1024L * 1024L,
            qualityLabel = "720p"
        )

        composeRule.setContent {
            BrowsonTheme {
                PageMediaSheet(
                    host = "example.com",
                    items = listOf(filteredOutShort, visible),
                    mediaFilterConfig = filter,
                    onRescan = {},
                    onDownloadItem = {},
                    onOpenInNewTab = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("page_media_active_filter_banner").assertIsDisplayed()
        composeRule.onNodeWithText("ValidVideo", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("ShortClip", substring = true).assertDoesNotExist()
    }
}
