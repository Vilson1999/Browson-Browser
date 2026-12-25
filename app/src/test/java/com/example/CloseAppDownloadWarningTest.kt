package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import com.example.ui.BrowserViewModel
import com.example.ui.CloseAppDownloadWarningDialog
import com.example.ui.theme.BrowsonTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CloseAppDownloadWarningTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `warning dialog shows Stay and Exit buttons and Stay keeps app open`() {
        var stayClicked = false
        var exitClicked = false

        composeRule.setContent {
            BrowsonTheme {
                CloseAppDownloadWarningDialog(
                    activeDownloadCount = 1,
                    onStay = { stayClicked = true },
                    onExit = { exitClicked = true }
                )
            }
        }

        composeRule.onNodeWithTag("close_app_download_warning_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("close_app_download_stay_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("close_app_download_exit_btn").assertIsDisplayed()
        composeRule.onNodeWithText("Stay").assertIsDisplayed()
        composeRule.onNodeWithText("Exit").assertIsDisplayed()

        val exitBounds = composeRule.onNodeWithTag("close_app_download_exit_btn").fetchSemanticsNode().boundsInRoot
        val stayBounds = composeRule.onNodeWithTag("close_app_download_stay_btn").fetchSemanticsNode().boundsInRoot
        assertTrue(exitBounds.left < stayBounds.left)

        composeRule.onNodeWithTag("close_app_download_stay_btn").performClick()

        assertTrue(stayClicked)
        assertFalse(exitClicked)
    }

    @Test
    fun `warning dialog Exit button triggers exit callback`() {
        var stayClicked = false
        var exitClicked = false

        composeRule.setContent {
            BrowsonTheme {
                CloseAppDownloadWarningDialog(
                    activeDownloadCount = 2,
                    onStay = { stayClicked = true },
                    onExit = { exitClicked = true }
                )
            }
        }

        composeRule.onNodeWithText("2 downloads are currently running. If you exit now, they will be paused.")
            .assertIsDisplayed()
        composeRule.onNodeWithTag("close_app_download_exit_btn").performClick()

        assertTrue(exitClicked)
        assertFalse(stayClicked)
    }

    @Test
    fun `activeDownloadCount counts only running or queued items and shutdownAppCompletely pauses them`() {
        val viewModel = BrowserViewModel()
        val items = listOf(
            DownloadItem(
                id = "running-1",
                fileName = "movie.mp4",
                url = "https://example.com/movie.mp4",
                totalBytes = 10_000L,
                downloadedBytes = 2_000L,
                speedBytesPerSec = 500L,
                isDownloading = true,
                status = DownloadStatus.RUNNING
            ),
            DownloadItem(
                id = "queued-2",
                fileName = "archive.zip",
                url = "https://example.com/archive.zip",
                totalBytes = 5_000L,
                downloadedBytes = 0L,
                isDownloading = true,
                status = DownloadStatus.QUEUED
            ),
            DownloadItem(
                id = "paused-3",
                fileName = "song.mp3",
                url = "https://example.com/song.mp3",
                totalBytes = 3_000L,
                downloadedBytes = 1_000L,
                isDownloading = false,
                status = DownloadStatus.PAUSED
            ),
            DownloadItem(
                id = "done-4",
                fileName = "doc.pdf",
                url = "https://example.com/doc.pdf",
                totalBytes = 1_000L,
                downloadedBytes = 1_000L,
                isDownloading = false,
                status = DownloadStatus.COMPLETED
            )
        )

        assertEquals(2, viewModel.activeDownloadCount(items))

        val id = viewModel.addDownloadItem("sample.bin", "https://example.com/sample.bin", 4096L, "bin")
        assertEquals(1, viewModel.activeDownloadCount())

        viewModel.shutdownAppCompletely()

        val paused = viewModel.uiState.value.downloadItems.first { it.id == id }
        assertEquals(DownloadStatus.PAUSED, paused.status)
        assertFalse(paused.isDownloading)
        assertEquals(0L, paused.speedBytesPerSec)
        assertEquals(0, viewModel.activeDownloadCount())
    }
}
