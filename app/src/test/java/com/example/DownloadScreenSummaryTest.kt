package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import com.example.ui.DownloadScreen
import com.example.ui.ThemeMode
import com.example.ui.theme.BrowsonTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DownloadScreenSummaryTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `empty download summary displays 4 label-free columns`() {
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                DownloadScreen(
                    downloadItems = emptyList(),
                    onPauseOrResume = {},
                    onDeleteDownload = {},
                    onPauseAll = {},
                    onResumeAll = {},
                    onClearCompleted = {},
                    onOpenSettings = {},
                    onClose = {}
                )
            }
        }

        composeRule.onNodeWithTag("downloads_summary_card").assertIsDisplayed()
        composeRule.onNodeWithTag("download_summary_count").assertIsDisplayed()
        composeRule.onNodeWithTag("download_summary_remaining_time").assertIsDisplayed()
        composeRule.onNodeWithTag("download_summary_size").assertIsDisplayed()
        composeRule.onNodeWithTag("download_summary_speed").assertIsDisplayed()

        // No legacy labels
        composeRule.onNodeWithText("Idle", substring = true, ignoreCase = true).assertDoesNotExist()
        composeRule.onNodeWithText("Total Downloading", substring = true, ignoreCase = true).assertDoesNotExist()

        // Expected 4 values + icons
        composeRule.onNodeWithTag("download_summary_count", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("0").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Remaining time").assertIsDisplayed()
        composeRule.onNodeWithText("--").assertIsDisplayed()
        composeRule.onNodeWithText("0 B").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Download speed").assertIsDisplayed()
        composeRule.onNodeWithText("0 KB/s").assertIsDisplayed()

        // Columns arranged horizontally left-to-right on a single row with equal gaps
        val countBounds = composeRule.onNodeWithTag("download_summary_count").fetchSemanticsNode().boundsInRoot
        val timeBounds = composeRule.onNodeWithTag("download_summary_remaining_time").fetchSemanticsNode().boundsInRoot
        val sizeBounds = composeRule.onNodeWithTag("download_summary_size").fetchSemanticsNode().boundsInRoot
        val speedBounds = composeRule.onNodeWithTag("download_summary_speed").fetchSemanticsNode().boundsInRoot

        assertTrue(countBounds.left < sizeBounds.left)
        assertTrue(sizeBounds.left < timeBounds.left)
        assertTrue(timeBounds.left < speedBounds.left)

        val gap1 = sizeBounds.left - countBounds.right
        val gap2 = timeBounds.left - sizeBounds.right
        val gap3 = speedBounds.left - timeBounds.right
        assertTrue("Expected equal gaps, got gap1=$gap1 gap2=$gap2 gap3=$gap3", kotlin.math.abs(gap1 - gap2) <= 2f)
        assertTrue("Expected equal gaps, got gap1=$gap1 gap2=$gap2 gap3=$gap3", kotlin.math.abs(gap2 - gap3) <= 2f)
    }

    @Test
    fun `summary transitions from queued slash total to completed count and back when new download added`() {
        val activeOne = DownloadItem(
            id = "dl-1",
            fileName = "video.mp4",
            url = "https://example.com/video.mp4",
            totalBytes = 10L * 1024L * 1024L,
            downloadedBytes = 2L * 1024L * 1024L,
            speedBytesPerSec = 512L * 1024L,
            isDownloading = true,
            extension = "mp4",
            timestamp = 100L,
            status = DownloadStatus.RUNNING
        )
        val completedOne = DownloadItem(
            id = "dl-2",
            fileName = "song.mp3",
            url = "https://example.com/song.mp3",
            totalBytes = 5L * 1024L * 1024L,
            downloadedBytes = 5L * 1024L * 1024L,
            speedBytesPerSec = 0L,
            isDownloading = false,
            extension = "mp3",
            timestamp = 200L,
            status = DownloadStatus.COMPLETED
        )
        val completedTwo = DownloadItem(
            id = "dl-3",
            fileName = "doc.pdf",
            url = "https://example.com/doc.pdf",
            totalBytes = 1L * 1024L * 1024L,
            downloadedBytes = 1L * 1024L * 1024L,
            speedBytesPerSec = 0L,
            isDownloading = false,
            extension = "pdf",
            timestamp = 300L,
            status = DownloadStatus.COMPLETED
        )

        var items by mutableStateOf(listOf(activeOne, completedOne, completedTwo))

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                DownloadScreen(
                    downloadItems = items,
                    onPauseOrResume = {},
                    onDeleteDownload = {},
                    onPauseAll = {},
                    onResumeAll = {},
                    onClearCompleted = {},
                    onOpenSettings = {},
                    onClose = {}
                )
            }
        }

        // 1 queued/running out of 3 total -> shows remaining count "1" only, remaining 8MB @ 512KB/s = 16s, "8.0 MB", "512 KB/s"
        composeRule.onNode(
            hasText("1") and hasAnyAncestor(hasTestTag("download_summary_count"))
        ).assertIsDisplayed()
        composeRule.onNodeWithText("1/3").assertDoesNotExist()
        composeRule.onNode(
            hasText("16s") and hasAnyAncestor(hasTestTag("download_summary_remaining_time"))
        ).assertIsDisplayed()
        composeRule.onNodeWithText("8.0 MB").assertIsDisplayed()
        composeRule.onNodeWithText("512 KB/s").assertIsDisplayed()

        // Finish all downloads -> shows only all downloaded count "3"
        items = listOf(
            activeOne.copy(
                downloadedBytes = activeOne.totalBytes,
                speedBytesPerSec = 0L,
                isDownloading = false,
                status = DownloadStatus.COMPLETED
            ),
            completedOne,
            completedTwo
        )
        composeRule.waitForIdle()
        composeRule.onNode(
            hasText("3") and hasAnyAncestor(hasTestTag("download_summary_count"))
        ).assertIsDisplayed()
        composeRule.onNodeWithText("1/3").assertDoesNotExist()
        composeRule.onNodeWithText("--").assertIsDisplayed()
        composeRule.onNodeWithText("0 B").assertIsDisplayed()
        composeRule.onNodeWithText("0 KB/s").assertIsDisplayed()

        // Add 1 new queued download -> shows remaining downloading count "1" only
        val newQueued = DownloadItem(
            id = "dl-4",
            fileName = "installer.apk",
            url = "https://example.com/installer.apk",
            totalBytes = 4L * 1024L * 1024L,
            downloadedBytes = 1L * 1024L * 1024L,
            speedBytesPerSec = 1024L * 1024L,
            isDownloading = true,
            extension = "apk",
            timestamp = 400L,
            status = DownloadStatus.QUEUED
        )
        items = items + newQueued
        composeRule.waitForIdle()
        composeRule.onNode(
            hasText("1") and hasAnyAncestor(hasTestTag("download_summary_count"))
        ).assertIsDisplayed()
        composeRule.onNodeWithText("1/4").assertDoesNotExist()
        composeRule.onNode(
            hasText("3s") and hasAnyAncestor(hasTestTag("download_summary_remaining_time"))
        ).assertIsDisplayed()
        composeRule.onNodeWithText("3.0 MB").assertIsDisplayed()
        composeRule.onNodeWithText("1.0 MB/s").assertIsDisplayed()
    }

    @Test
    fun `download item card omits percentage and speed below bar and keeps action buttons close on right`() {
        val active = DownloadItem(
            id = "dl-card-ui",
            fileName = "episode.mkv",
            url = "https://example.com/episode.mkv",
            totalBytes = 10L * 1024L * 1024L,
            downloadedBytes = 2L * 1024L * 1024L,
            speedBytesPerSec = 512L * 1024L,
            isDownloading = true,
            extension = "mkv",
            timestamp = 100L,
            status = DownloadStatus.RUNNING
        )

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                DownloadScreen(
                    downloadItems = listOf(active),
                    onPauseOrResume = {},
                    onDeleteDownload = {},
                    onPauseAll = {},
                    onResumeAll = {},
                    onClearCompleted = {},
                    onOpenSettings = {},
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()

        // No percentage or speed inside the card footer below the progress bar
        composeRule.onNodeWithText("20%", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("512 KB/s •", substring = true).assertDoesNotExist()

        // Summary pill appears above the file-type filter row, which appears above the download card
        val summaryBounds = composeRule.onNodeWithTag("downloads_summary_card").fetchSemanticsNode().boundsInRoot
        val categoryRowBounds = composeRule.onNodeWithTag("downloads_category_filters").fetchSemanticsNode().boundsInRoot
        val cardBounds = composeRule.onNodeWithTag("download_card_dl-card-ui").fetchSemanticsNode().boundsInRoot
        assertTrue(summaryBounds.bottom <= categoryRowBounds.top)
        assertTrue(categoryRowBounds.bottom <= cardBounds.top)

        // Play/pause and 3-dot menu buttons sit tightly together near the right edge of the card
        val pauseBounds = composeRule.onNodeWithTag("download_pause_resume_dl-card-ui").fetchSemanticsNode().boundsInRoot
        val menuBounds = composeRule.onNodeWithTag("download_item_menu_dl-card-ui").fetchSemanticsNode().boundsInRoot

        assertTrue(pauseBounds.right <= menuBounds.left + 1f)
        assertTrue(menuBounds.left - pauseBounds.right <= 8f)
        assertTrue(cardBounds.right - menuBounds.right < 30f)
    }

    @Test
    fun `wait for wifi appears in overflow menu and downloading item menu`() {
        val active = DownloadItem(
            id = "dl-wifi-1",
            fileName = "archive.zip",
            url = "https://example.com/archive.zip",
            totalBytes = 10L * 1024L * 1024L,
            downloadedBytes = 1L * 1024L * 1024L,
            speedBytesPerSec = 0L,
            isDownloading = true,
            extension = "zip",
            timestamp = 100L,
            status = DownloadStatus.RUNNING
        )
        val completed = DownloadItem(
            id = "dl-wifi-done",
            fileName = "done.pdf",
            url = "https://example.com/done.pdf",
            totalBytes = 2L * 1024L * 1024L,
            downloadedBytes = 2L * 1024L * 1024L,
            speedBytesPerSec = 0L,
            isDownloading = false,
            extension = "pdf",
            timestamp = 200L,
            status = DownloadStatus.COMPLETED
        )

        var waitAllArg: Boolean? = null
        var toggledFile: Pair<String, Boolean>? = null
        var waitIds by mutableStateOf(emptySet<String>())

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                DownloadScreen(
                    downloadItems = listOf(active, completed),
                    onPauseOrResume = {},
                    onDeleteDownload = {},
                    onPauseAll = {},
                    onResumeAll = {},
                    onClearCompleted = {},
                    onOpenSettings = {},
                    onClose = {},
                    waitForWifiDownloadIds = waitIds,
                    onToggleDownloadWaitForWifi = { id, enabled ->
                        toggledFile = id to enabled
                        waitIds = if (enabled) waitIds + id else waitIds - id
                    },
                    onWaitForWifiAll = { enabled ->
                        waitAllArg = enabled
                        waitIds = if (enabled) setOf(active.id) else emptySet()
                    }
                )
            }
        }
        composeRule.waitForIdle()

        // Overflow menu has Wait for Wi-Fi (all files) and does not have Clear all downloads
        composeRule.onNodeWithTag("download_overflow_menu_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Clear all downloads").assertDoesNotExist()
        composeRule.onNodeWithTag("download_overflow_wait_for_wifi").performClick()
        assertEquals(true, waitAllArg)
        composeRule.waitForIdle()

        // Re-open overflow menu -> toggles off when all incomplete files already wait for Wi-Fi
        composeRule.onNodeWithTag("download_overflow_menu_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("download_overflow_wait_for_wifi").performClick()
        assertEquals(false, waitAllArg)
        composeRule.waitForIdle()

        // Downloading file 3-dot menu has Wait for Wi-Fi
        composeRule.onNodeWithTag("download_item_menu_dl-wifi-1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("download_wait_for_wifi_dl-wifi-1").performClick()
        assertEquals("dl-wifi-1" to true, toggledFile)
        composeRule.waitForIdle()

        // Completed file 3-dot menu does not show Wait for Wi-Fi
        composeRule.onNodeWithTag("download_item_menu_dl-wifi-done").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("download_wait_for_wifi_dl-wifi-done").assertDoesNotExist()
    }
}
