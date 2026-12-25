package com.example

import android.content.Context
import android.os.Environment
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.BrowserPreferencesStore
import com.example.downloads.BrowserDownloadManager
import com.example.model.DownloadFolderPreset
import com.example.model.PendingDownloadRequest
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.ThemeMode
import com.example.ui.components.AskForDownloadSheet
import com.example.ui.theme.BrowsonTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AskForDownloadTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `ask for download popup renders sections in exact order with edit icon left and pill buttons`() {
        val req = PendingDownloadRequest(
            id = "req-1",
            url = "https://example.com/archive.zip",
            fileName = "archive.zip",
            mimeType = "application/zip",
            contentLength = 5 * 1024L * 1024L
        )
        var customFolderClicked = false
        var cancelled = false
        var confirmedName: String? = null

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                Box(modifier = Modifier.width(412.dp).height(915.dp).testTag("test_root_container")) {
                    AskForDownloadSheet(
                        request = req,
                        selectedLocationLabel = "Downloads",
                        selectedDirectoryType = Environment.DIRECTORY_DOWNLOADS,
                        isCustomTreeSelected = false,
                        onSelectPresetLocation = {},
                        onChooseCustomFolder = { customFolderClicked = true },
                        onCancel = { cancelled = true },
                        onDownload = { confirmedName = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("ask_download_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("ask_download_edit_name_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("ask_download_filename_text", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("ask_download_file_icon").assertIsDisplayed()
        composeRule.onNodeWithText("5.0 MB").assertIsDisplayed()
        composeRule.onNodeWithTag("ask_download_file_type").assertIsDisplayed()
        composeRule.onNodeWithText("Archive (zip)").assertIsDisplayed()
        composeRule.onNodeWithText("Download location").assertDoesNotExist()
        composeRule.onNodeWithText("internal/download/browson").assertIsDisplayed()
        composeRule.onNodeWithTag("ask_download_cancel_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("ask_download_confirm_btn").assertIsDisplayed()

        // Verify layout order and positioning
        val rootBounds = composeRule.onNodeWithTag("test_root_container").getUnclippedBoundsInRoot()
        val sheetBounds = composeRule.onNodeWithTag("ask_download_sheet").getUnclippedBoundsInRoot()
        val editBtnBounds = composeRule.onNodeWithTag("ask_download_edit_name_btn").getUnclippedBoundsInRoot()
        val fileNameBounds = composeRule.onNodeWithTag("ask_download_filename_text", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val fileNameRowBounds = composeRule.onNodeWithTag("ask_download_filename_row").getUnclippedBoundsInRoot()
        val fileInfoRowBounds = composeRule.onNodeWithTag("ask_download_file_info_row").getUnclippedBoundsInRoot()
        val fileSizeBounds = composeRule.onNodeWithTag("ask_download_file_size").getUnclippedBoundsInRoot()
        val fileTypeBounds = composeRule.onNodeWithTag("ask_download_file_type").getUnclippedBoundsInRoot()
        val locationRowBounds = composeRule.onNodeWithTag("ask_download_location_row").getUnclippedBoundsInRoot()
        val locationTextBounds = composeRule.onNodeWithTag("ask_download_location_text").getUnclippedBoundsInRoot()
        val chooseBtnBounds = composeRule.onNodeWithTag("ask_download_choose_location_btn").getUnclippedBoundsInRoot()
        val cancelBounds = composeRule.onNodeWithTag("ask_download_cancel_btn").getUnclippedBoundsInRoot()
        val confirmBounds = composeRule.onNodeWithTag("ask_download_confirm_btn").getUnclippedBoundsInRoot()

        // File type sits on the right side of the file info card
        assertTrue(
            "File type (${fileTypeBounds.left}) should be right of file size (${fileSizeBounds.right})",
            fileTypeBounds.left.value >= fileSizeBounds.right.value - 2f
        )
        // Free space (when reported by filesystem) sits below file location and left of Choose
        val freeSpaceNodes = composeRule.onAllNodes(
            androidx.compose.ui.test.hasTestTag("ask_download_free_space_text")
        ).fetchSemanticsNodes()
        if (freeSpaceNodes.isNotEmpty()) {
            val freeBounds = composeRule.onNodeWithTag("ask_download_free_space_text").getUnclippedBoundsInRoot()
            assertTrue(
                "Free space (${freeBounds.top}) should be below file location (${locationTextBounds.bottom})",
                freeBounds.top.value >= locationTextBounds.bottom.value - 1f
            )
            assertTrue(
                "Free space (${freeBounds.left}) should align left with file location (${locationTextBounds.left})",
                kotlin.math.abs(freeBounds.left.value - locationTextBounds.left.value) <= 2f
            )
            assertTrue(
                "Free space (${freeBounds.right}) should be left of Choose button (${chooseBtnBounds.left})",
                freeBounds.right.value <= chooseBtnBounds.left.value + 2f
            )
        }

        // Anchored at bottom of screen
        assertTrue(
            "Sheet (${sheetBounds.bottom}) should be anchored at bottom (${rootBounds.bottom})",
            sheetBounds.bottom.value >= rootBounds.bottom.value - 4f
        )
        // Edit icon is on the left side of the file name
        assertTrue("Edit icon should be left of file name", editBtnBounds.right.value <= fileNameBounds.left.value + 2f)
        // Vertical stacking: file name -> file icon+size -> download location -> buttons
        assertTrue("File icon+size below file name", fileInfoRowBounds.top.value >= fileNameRowBounds.bottom.value - 2f)
        assertTrue("Location below file icon+size", locationRowBounds.top.value >= fileInfoRowBounds.bottom.value - 2f)
        assertTrue("Action buttons below location", cancelBounds.top.value >= locationRowBounds.bottom.value - 2f)
        // Cancel on left, Download on right
        assertTrue("Cancel on left and Download on right", cancelBounds.right.value <= confirmBounds.left.value)

        // Choose opens system folder picker directly (no preset dropdown)
        composeRule.onNodeWithTag("ask_download_choose_location_btn").performClick()
        assertTrue(customFolderClicked)

        // Inline rename then press Download
        composeRule.onNodeWithTag("ask_download_edit_name_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ask_download_filename_input").performTextReplacement("renamed-build.zip")
        composeRule.onNodeWithTag("ask_download_filename_done_btn").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("ask_download_confirm_btn").performClick()
        assertEquals("renamed-build.zip", confirmedName)

        composeRule.onNodeWithTag("ask_download_cancel_btn").performClick()
        assertTrue(cancelled)
    }

    @Test
    fun `viewmodel download confirmation handles rename, location persistence, and cancellation`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        BrowserPreferencesStore.init(context)

        val viewModel = BrowserViewModel()

        // Request download with base64 data URI -> size calculated automatically
        val payload = "hello-download"
        val encoded = android.util.Base64.encodeToString(payload.toByteArray(), android.util.Base64.NO_WRAP)
        viewModel.requestDownloadConfirmation(
            url = "data:text/plain;base64,$encoded",
            contentDisposition = "attachment; filename=\"notes.txt\"",
            mimeType = "text/plain"
        )
        val pending = viewModel.uiState.value.pendingDownloadRequest
        assertNotNull(pending)
        assertEquals("notes.txt", pending!!.fileName)
        assertEquals(payload.length.toLong(), pending.contentLength)
        assertEquals(payload.length.toLong(), BrowserDownloadManager.decodeDataUriByteLength(pending.url))

        // Select preset location and persist on exit
        viewModel.selectDownloadPresetLocation(DownloadFolderPreset.DOCUMENTS)
        assertEquals(Environment.DIRECTORY_DOCUMENTS, viewModel.uiState.value.downloadDirectoryType)
        assertEquals("Documents", viewModel.uiState.value.downloadLocationLabel)
        assertNull(viewModel.uiState.value.downloadTreeUri)

        // Cancel clears pending without queuing download
        viewModel.dismissPendingDownload()
        assertNull(viewModel.uiState.value.pendingDownloadRequest)
        assertTrue(viewModel.uiState.value.downloadItems.isEmpty())

        // Request again, select custom folder, and confirm with edited file name
        viewModel.requestDownloadConfirmation(
            url = "https://example.com/report.pdf",
            mimeType = "application/pdf",
            contentLength = 2048L
        )
        viewModel.selectCustomDownloadTreeUri("content://com.android.externalstorage.documents/tree/primary%3AMyFolder", "MyFolder")
        viewModel.confirmPendingDownload("custom-report.pdf")

        assertNull(viewModel.uiState.value.pendingDownloadRequest)
        assertEquals(1, viewModel.uiState.value.downloadItems.size)
        assertEquals("custom-report.pdf", viewModel.uiState.value.downloadItems.first().fileName)

        viewModel.saveAllStateOnExit(sync = true)
        val restored = BrowserPreferencesStore.applyToState(BrowserUiState())
        assertEquals("MyFolder", restored.downloadLocationLabel)
        assertEquals("content://com.android.externalstorage.documents/tree/primary%3AMyFolder", restored.downloadTreeUri)
    }

    @Test
    fun `long filenames wrap up to two rows and always keep file extension visible`() {
        val longNames = listOf(
            "org.mozilla.fenix_164.0a1-2016199959_3arch_6dpi_6a7a389e84f9884d_very_long_build_hash_123456.apkm" to ".apkm",
            "ultra_hd_4k_60fps_documentary_recording_episode_12_extended_directors_cut_final_render.mp4" to ".mp4",
            "classical_symphony_orchestra_live_concert_recording_master_remastered_2026_edition.mp3" to ".mp3",
            "com.example.enterprise.release.universal.signed.aligned.production.build.v12.4.0.9999.apk" to ".apk",
            "linux_kernel_source_archive_backup_snapshot_2026_12_11_full_distribution_bundle.tar.gz" to ".tar.gz"
        )
        val currentReq = androidx.compose.runtime.mutableStateOf(
            PendingDownloadRequest(
                id = "long-req-0",
                url = "https://example.com/${longNames[0].first}",
                fileName = longNames[0].first,
                mimeType = "application/octet-stream",
                contentLength = 1024L * 1024L
            )
        )

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                Box(modifier = Modifier.width(360.dp).height(800.dp)) {
                    AskForDownloadSheet(
                        request = currentReq.value,
                        selectedLocationLabel = "Downloads",
                        selectedDirectoryType = Environment.DIRECTORY_DOWNLOADS,
                        isCustomTreeSelected = false,
                        onSelectPresetLocation = {},
                        onChooseCustomFolder = {},
                        onCancel = {},
                        onDownload = {}
                    )
                }
            }
        }

        longNames.forEachIndexed { idx, (fullName, expectedExt) ->
            currentReq.value = PendingDownloadRequest(
                id = "long-req-$idx",
                url = "https://example.com/$fullName",
                fileName = fullName,
                mimeType = "application/octet-stream",
                contentLength = 1024L * 1024L
            )
            composeRule.waitForIdle()

            val node = composeRule.onNodeWithTag("ask_download_filename_text", useUnmergedTree = true).fetchSemanticsNode()
            val textList = node.config[androidx.compose.ui.semantics.SemanticsProperties.Text]
            val renderedText = textList.joinToString("") { it.text }
            assertTrue(
                "Rendered filename '$renderedText' must end with '$expectedExt'",
                renderedText.endsWith(expectedExt)
            )
        }
    }

    @Test
    fun `popup download menu toggle controls direct download and persists`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        BrowserPreferencesStore.init(context)
        val viewModel = BrowserViewModel()

        // Default ON shows popup
        assertTrue(viewModel.uiState.value.popupDownloadMenuEnabled)
        viewModel.requestDownloadConfirmation(
            url = "https://example.com/manual.pdf",
            mimeType = "application/pdf",
            contentLength = 1024L
        )
        assertNotNull(viewModel.uiState.value.pendingDownloadRequest)

        // Turning OFF clears pending popup and downloads directly without popup
        viewModel.setPopupDownloadMenuEnabled(false)
        assertNull(viewModel.uiState.value.pendingDownloadRequest)

        viewModel.requestDownloadConfirmation(
            url = "https://example.com/direct.zip",
            mimeType = "application/zip",
            contentLength = 4096L
        )
        assertNull(viewModel.uiState.value.pendingDownloadRequest)
        assertEquals(1, viewModel.uiState.value.downloadItems.size)
        assertEquals("direct.zip", viewModel.uiState.value.downloadItems.first().fileName)

        // Persists across restart
        viewModel.saveAllStateOnExit(sync = true)
        val restored = BrowserPreferencesStore.applyToState(BrowserUiState())
        assertEquals(false, restored.popupDownloadMenuEnabled)

        // Restore default ON
        viewModel.setPopupDownloadMenuEnabled(true)
        viewModel.saveAllStateOnExit(sync = true)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
    fun `stream download popup renders thumbnail left, title right, quality audio size rows, and pill buttons`() {
        val options = listOf(
            com.example.model.StreamQualityOption(
                id = "1080p",
                label = "1080p",
                subtitle = "176 MB",
                bandwidth = 4_000_000L,
                height = 1080,
                audioLabel = "English",
                estimatedBytes = 176L * 1024L * 1024L
            ),
            com.example.model.StreamQualityOption(
                id = "360p",
                label = "360p",
                subtitle = "76 MB",
                bandwidth = 1_000_000L,
                height = 360,
                audioLabel = "English",
                estimatedBytes = 76L * 1024L * 1024L
            ),
            com.example.model.StreamQualityOption(
                id = "720p",
                label = "720p",
                subtitle = "123 MB",
                bandwidth = 2_200_000L,
                height = 720,
                audioLabel = "English",
                estimatedBytes = 123L * 1024L * 1024L
            ),
            com.example.model.StreamQualityOption(
                id = "audio_only",
                label = "Audio Only",
                subtitle = "M4A Audio",
                bandwidth = 128_000L,
                isAudioOnly = true,
                audioLabel = "English",
                estimatedBytes = 12L * 1024L * 1024L
            )
        )
        val selectedId = androidx.compose.runtime.mutableStateOf<String?>("720p")
        var closeClicked = false
        var downloadClickedName: String? = null

        val req = PendingDownloadRequest(
            id = "stream-req-1",
            url = "https://example.com/video/master.m3u8",
            fileName = "Sample_Movie.mp4",
            mimeType = "video/mp4",
            isStreamConversion = true,
            streamQualityOptions = options,
            selectedStreamOptionId = "720p",
            streamDurationSeconds = 540.0
        )

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                Box(modifier = Modifier.width(412.dp).height(915.dp)) {
                    AskForDownloadSheet(
                        request = req.copy(selectedStreamOptionId = selectedId.value),
                        selectedLocationLabel = "Downloads",
                        selectedDirectoryType = Environment.DIRECTORY_DOWNLOADS,
                        isCustomTreeSelected = false,
                        onSelectPresetLocation = {},
                        onChooseCustomFolder = {},
                        onCancel = { closeClicked = true },
                        onDownload = { downloadClickedName = it },
                        onSelectStreamOption = { selectedId.value = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Thumbnail on the left, title on the right
        val thumbBounds = composeRule.onNodeWithTag("ask_download_stream_thumbnail").getUnclippedBoundsInRoot()
        val titleBounds = composeRule.onNodeWithTag("ask_download_filename_row").getUnclippedBoundsInRoot()
        assertTrue("Thumbnail should be left of title", thumbBounds.right.value <= titleBounds.left.value + 2f)

        // Quality / Audio / Size rows ordered ascending: 360p -> 720p -> 1080p -> Audio
        val r360 = composeRule.onNodeWithTag("ask_download_quality_360p").getUnclippedBoundsInRoot()
        val r720 = composeRule.onNodeWithTag("ask_download_quality_720p").getUnclippedBoundsInRoot()
        val r1080 = composeRule.onNodeWithTag("ask_download_quality_1080p").getUnclippedBoundsInRoot()
        val rAudio = composeRule.onNodeWithTag("ask_download_quality_audio_only").getUnclippedBoundsInRoot()
        assertTrue("360p above 720p", r360.top.value < r720.top.value)
        assertTrue("720p above 1080p", r720.top.value < r1080.top.value)
        assertTrue("1080p above audio only", r1080.top.value < rAudio.top.value)

        composeRule.onNodeWithText("76 MB", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("123 MB", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("176 MB", useUnmergedTree = true).assertIsDisplayed()

        // Selecting 1080p updates selection; Close left, Download right
        composeRule.onNodeWithTag("ask_download_quality_1080p").performClick()
        assertEquals("1080p", selectedId.value)

        val closeBounds = composeRule.onNodeWithTag("ask_download_cancel_btn").getUnclippedBoundsInRoot()
        val downloadBounds = composeRule.onNodeWithTag("ask_download_confirm_btn").getUnclippedBoundsInRoot()
        assertTrue("Close button left of Download button", closeBounds.right.value <= downloadBounds.left.value)
        composeRule.onNodeWithText("Close", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Download", useUnmergedTree = true).assertIsDisplayed()

        composeRule.onNodeWithTag("ask_download_confirm_btn").performClick()
        assertEquals("Sample_Movie.mp4", downloadClickedName)

        composeRule.onNodeWithTag("ask_download_cancel_btn").performClick()
        assertTrue(closeClicked)

        // Manual-only Media Grabber default
        assertEquals(false, BrowserUiState().pageMediaSniffingEnabled)
    }

    @Test
    fun `formatAskDownloadFileType formats category with lowercase extension`() {
        val f = { ext: String -> com.example.ui.components.formatAskDownloadFileType(ext) }
        assertEquals("Video (mkv)", f("mkv"))
        assertEquals("Video (mp4)", f("MP4"))
        assertEquals("Video (avi)", f(".avi"))
        assertEquals("Video (webm)", f("webm"))
        assertEquals("Image (jpeg)", f("jpeg"))
        assertEquals("Image (jpg)", f("jpg"))
        assertEquals("Image (png)", f("PNG"))
        assertEquals("Audio (mp3)", f("mp3"))
        assertEquals("Document (pdf)", f("pdf"))
        assertEquals("Document (docx)", f("docx"))
        assertEquals("Text (txt)", f("txt"))
        assertEquals("App (apk)", f("apk"))
        assertEquals("Archive (zip)", f("zip"))
        assertEquals("Archive (rar)", f("rar"))
        assertEquals("Archive (7z)", f("7z"))
        assertEquals("Program (exe)", f("exe"))
        assertEquals("Font (ttf)", f("ttf"))
        assertEquals("Web (html)", f("html"))
        assertEquals("Data (json)", f("json"))
        assertEquals("File (xyz)", f("xyz"))
        assertEquals("File", f(""))
    }
}

