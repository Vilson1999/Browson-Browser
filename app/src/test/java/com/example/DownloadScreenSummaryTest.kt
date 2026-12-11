package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import com.example.ui.DownloadScreen
import com.example.ui.ThemeMode
import com.example.ui.theme.BrowsonTheme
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
        composeRule.onNodeWithText("0 B/0 B").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Download speed").assertIsDisplayed()
        composeRule.onNodeWithText("0 KB/s").assertIsDisplayed()

        // Columns arranged horizontally left-to-right on a single row
        val countBounds = composeRule.onNodeWithTag("download_summary_count").fetchSemanticsNode().boundsInRoot
        val timeBounds = composeRule.onNodeWithTag("download_summary_remaining_time").fetchSemanticsNode().boundsInRoot
        val sizeBounds = composeRule.onNodeWithTag("download_summary_size").fetchSemanticsNode().boundsInRoot
        val speedBounds = composeRule.onNodeWithTag("download_summary_speed").fetchSemanticsNode().boundsInRoot

        assertTrue(countBounds.left < timeBounds.left)
        assertTrue(timeBounds.left < sizeBounds.left)
        assertTrue(sizeBounds.left < speedBounds.left)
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

        // 1 queued/running out of 3 total -> "1/3", remaining 8MB @ 512KB/s = 16s, "2.0 MB/10.0 MB", "512 KB/s"
        composeRule.onNodeWithText("1/3").assertIsDisplayed()
        composeRule.onNodeWithText("16s").assertIsDisplayed()
        composeRule.onNodeWithText("2.0 MB/10.0 MB").assertIsDisplayed()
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
        composeRule.onNodeWithText("3").assertIsDisplayed()
        composeRule.onNodeWithText("1/3").assertDoesNotExist()
        composeRule.onNodeWithText("--").assertIsDisplayed()
        composeRule.onNodeWithText("0 B/0 B").assertIsDisplayed()
        composeRule.onNodeWithText("0 KB/s").assertIsDisplayed()

        // Add 1 new queued download -> shows current queue / current total "1/4"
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
        composeRule.onNodeWithText("1/4").assertIsDisplayed()
        composeRule.onNodeWithText("3s").assertIsDisplayed()
        composeRule.onNodeWithText("1.0 MB/4.0 MB").assertIsDisplayed()
        composeRule.onNodeWithText("1.0 MB/s").assertIsDisplayed()
    }
}
