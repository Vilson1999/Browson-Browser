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

    @Test
    fun `completed download 3-dot menu shows Clear which removes from list without deleting file`() {
        val active = DownloadItem(
            id = "dl-active-clear",
            fileName = "running.zip",
            url = "https://example.com/running.zip",
            totalBytes = 10L * 1024L * 1024L,
            downloadedBytes = 1L * 1024L * 1024L,
            isDownloading = true,
            extension = "zip",
            timestamp = 100L,
            status = DownloadStatus.RUNNING
        )
        val completed = DownloadItem(
            id = "dl-done-clear",
            fileName = "saved.pdf",
            url = "https://example.com/saved.pdf",
            totalBytes = 2L * 1024L * 1024L,
            downloadedBytes = 2L * 1024L * 1024L,
            isDownloading = false,
            extension = "pdf",
            timestamp = 200L,
            status = DownloadStatus.COMPLETED
        )

        var removedIds: Set<String> = emptySet()
        var deletedId: String? = null

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                DownloadScreen(
                    downloadItems = listOf(active, completed),
                    onPauseOrResume = {},
                    onDeleteDownload = { deletedId = it },
                    onRemoveDownloads = { removedIds = it },
                    onPauseAll = {},
                    onResumeAll = {},
                    onClearCompleted = {},
                    onOpenSettings = {},
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Active download 3-dot menu does NOT show Clear
        composeRule.onNodeWithTag("download_item_menu_dl-active-clear").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("download_clear_dl-active-clear").assertDoesNotExist()
        composeRule.onNodeWithText("Pause").performClick()
        composeRule.waitForIdle()

        // Completed download 3-dot menu shows Clear and triggers onRemoveDownloads
        composeRule.onNodeWithTag("download_item_menu_dl-done-clear").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("download_clear_dl-done-clear").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Advance past the 3-second undo window so remove commits
        composeRule.mainClock.advanceTimeBy(3500L)
        composeRule.waitForIdle()

        assertEquals(setOf("dl-done-clear"), removedIds)
        assertEquals(null, deletedId)
    }

    @Test
    fun `top summary size shows MB below 10 GB and GB at or above 10 GB`() {
        val oneMb = 1024L * 1024L
        val oneGb = 1024L * oneMb
        var items by mutableStateOf(
            listOf(
                DownloadItem(
                    id = "dl-size-test",
                    fileName = "archive.bin",
                    url = "https://example.com/archive.bin",
                    totalBytes = 512L * 1024L,
                    downloadedBytes = 0L,
                    speedBytesPerSec = 0L,
                    isDownloading = true,
                    extension = "bin",
                    timestamp = 100L,
                    status = DownloadStatus.RUNNING
                )
            )
        )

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
        composeRule.waitForIdle()

        // 512 KB -> 0.5 MB in top summary
        composeRule.onNode(
            hasText("0.5 MB") and hasAnyAncestor(hasTestTag("download_summary_size"))
        ).assertIsDisplayed()

        // 2.5 GB (< 10 GB) -> 2560.0 MB in top summary
        items = listOf(items.first().copy(totalBytes = 2560L * oneMb, downloadedBytes = 0L))
        composeRule.waitForIdle()
        composeRule.onNode(
            hasText("2560.0 MB") and hasAnyAncestor(hasTestTag("download_summary_size"))
        ).assertIsDisplayed()

        // 9.9 GB (< 10 GB) -> 10137.6 MB in top summary
        items = listOf(items.first().copy(totalBytes = (9.9 * oneGb).toLong(), downloadedBytes = 0L))
        composeRule.waitForIdle()
        composeRule.onNode(
            hasText("10137.6 MB") and hasAnyAncestor(hasTestTag("download_summary_size"))
        ).assertIsDisplayed()

        // 10 GB -> 10.0 GB in top summary
        items = listOf(items.first().copy(totalBytes = 10L * oneGb, downloadedBytes = 0L))
        composeRule.waitForIdle()
        composeRule.onNode(
            hasText("10.0 GB") and hasAnyAncestor(hasTestTag("download_summary_size"))
        ).assertIsDisplayed()

        // 12.5 GB -> 12.5 GB in top summary
        items = listOf(items.first().copy(totalBytes = (12.5 * oneGb).toLong(), downloadedBytes = 0L))
        composeRule.waitForIdle()
        composeRule.onNode(
            hasText("12.5 GB") and hasAnyAncestor(hasTestTag("download_summary_size"))
        ).assertIsDisplayed()
    }

    @Test
    fun `category pills use app default when selected and requested unselected colors`() {
        val defaultPrimary = androidx.compose.ui.graphics.Color(0xFFEC4899)
        val onPrimary = androidx.compose.ui.graphics.Color.White

        val all = com.example.ui.resolveCategoryPillPalette(
            com.example.model.DownloadCategory.ALL,
            defaultPrimary,
            onPrimary,
            isDark = false
        )
        assertEquals(defaultPrimary, all.selectedBackground)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF64748B).copy(alpha = 0.16f), all.unselectedBackground)

        val video = com.example.ui.resolveCategoryPillPalette(
            com.example.model.DownloadCategory.VIDEO,
            defaultPrimary,
            onPrimary,
            isDark = false
        )
        assertEquals(defaultPrimary, video.selectedBackground)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF2563EB).copy(alpha = 0.16f), video.unselectedBackground)

        val images = com.example.ui.resolveCategoryPillPalette(
            com.example.model.DownloadCategory.IMAGES,
            defaultPrimary,
            onPrimary,
            isDark = false
        )
        assertEquals(defaultPrimary, images.selectedBackground)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF06B6D4).copy(alpha = 0.16f), images.unselectedBackground)

        val zip = com.example.ui.resolveCategoryPillPalette(
            com.example.model.DownloadCategory.ZIP,
            defaultPrimary,
            onPrimary,
            isDark = false
        )
        assertEquals(defaultPrimary, zip.selectedBackground)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFDC2626).copy(alpha = 0.16f), zip.unselectedBackground)

        val audio = com.example.ui.resolveCategoryPillPalette(
            com.example.model.DownloadCategory.AUDIO,
            defaultPrimary,
            onPrimary,
            isDark = false
        )
        assertEquals(defaultPrimary, audio.selectedBackground)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF9333EA).copy(alpha = 0.16f), audio.unselectedBackground)
    }

    @Test
    fun `added queued download always appears below currently downloading file`() {
        val running = DownloadItem(
            id = "dl-running",
            fileName = "first.mp4",
            url = "https://example.com/first.mp4",
            totalBytes = 100L * 1024L * 1024L,
            downloadedBytes = 10L * 1024L * 1024L,
            speedBytesPerSec = 1024L * 1024L,
            isDownloading = true,
            extension = "mp4",
            timestamp = 100L,
            status = DownloadStatus.RUNNING
        )
        val newerQueued = DownloadItem(
            id = "dl-queued-new",
            fileName = "second.zip",
            url = "https://example.com/second.zip",
            totalBytes = 50L * 1024L * 1024L,
            downloadedBytes = 0L,
            speedBytesPerSec = 0L,
            isDownloading = true,
            extension = "zip",
            timestamp = 999L,
            status = DownloadStatus.QUEUED
        )

        // Intentionally pass queued item first (as newest-first list does)
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                DownloadScreen(
                    downloadItems = listOf(newerQueued, running),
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

        val runningBounds = composeRule.onNodeWithTag("download_card_dl-running").fetchSemanticsNode().boundsInRoot
        val queuedBounds = composeRule.onNodeWithTag("download_card_dl-queued-new").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Downloading card (${runningBounds.bottom}) must appear above queued card (${queuedBounds.top})",
            runningBounds.bottom <= queuedBounds.top + 1f
        )
    }

    @Test
    fun `topbar clear icon only clears downloaded files and leaves active downloads alone`() {
        val active = DownloadItem(
            id = "dl-active-top",
            fileName = "active.mp4",
            url = "https://example.com/active.mp4",
            totalBytes = 10L * 1024L * 1024L,
            downloadedBytes = 2L * 1024L * 1024L,
            isDownloading = true,
            extension = "mp4",
            timestamp = 100L,
            status = DownloadStatus.RUNNING
        )
        val completed = DownloadItem(
            id = "dl-done-top",
            fileName = "done.pdf",
            url = "https://example.com/done.pdf",
            totalBytes = 2L * 1024L * 1024L,
            downloadedBytes = 2L * 1024L * 1024L,
            isDownloading = false,
            extension = "pdf",
            timestamp = 200L,
            status = DownloadStatus.COMPLETED
        )

        var clearedCompleted = false
        var clearedAll = false

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                DownloadScreen(
                    downloadItems = listOf(active, completed),
                    onPauseOrResume = {},
                    onDeleteDownload = {},
                    onPauseAll = {},
                    onResumeAll = {},
                    onClearCompleted = { clearedCompleted = true },
                    onClearAllDownloads = { clearedAll = true },
                    onOpenSettings = {},
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("download_clear_all_top_button").performClick()
        composeRule.waitForIdle()

        // Active item stays visible while completed item is hidden pending undo
        composeRule.onNodeWithTag("download_card_dl-active-top").assertIsDisplayed()
        composeRule.onNodeWithTag("download_card_dl-done-top").assertDoesNotExist()

        composeRule.mainClock.advanceTimeBy(3500L)
        composeRule.waitForIdle()

        assertTrue(clearedCompleted)
        org.junit.Assert.assertFalse(clearedAll)
    }
}
