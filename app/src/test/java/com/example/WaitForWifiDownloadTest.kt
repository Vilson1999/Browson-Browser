package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.downloads.DownloadRepository
import com.example.data.history.BrowsonDatabase
import com.example.downloads.BrowserDownloadManager
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import com.example.model.PendingDownloadRequest
import com.example.ui.BrowserViewModel
import com.example.ui.DownloadScreen
import com.example.ui.components.DownloadPromptDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WaitForWifiDownloadTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var context: Context
    private lateinit var database: BrowsonDatabase
    private lateinit var repository: DownloadRepository

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, BrowsonDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = DownloadRepository(database.downloadDao())
    }

    @After
    fun teardown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `wait for wifi queues file when disconnected while other downloads continue`() = runBlocking {
        val wifiFlag = AtomicBoolean(false)
        val manager = BrowserDownloadManager(
            context = context,
            repository = repository,
            wifiConnectedChecker = { wifiFlag.get() }
        )
        try {
            val wifiItem = manager.enqueueWebDownload(
                url = "https://example.com/large-video.mp4",
                contentDisposition = "attachment; filename=\"large-video.mp4\"",
                mimeType = "video/mp4",
                contentLength = 50_000_000L,
                waitForWifi = true
            )

            assertEquals(DownloadStatus.QUEUED, wifiItem.status)
            assertFalse(wifiItem.isDownloading)
            assertTrue(wifiItem.waitForWifi)
            assertEquals(-1L, wifiItem.systemDownloadId)
            assertEquals(BrowserDownloadManager.WAIT_FOR_WIFI_REASON, wifiItem.errorReason)

            val normalItem = manager.enqueueWebDownload(
                url = "https://example.com/small-doc.pdf",
                contentDisposition = "attachment; filename=\"small-doc.pdf\"",
                mimeType = "application/pdf",
                contentLength = 120_000L,
                waitForWifi = false
            )

            assertFalse(normalItem.waitForWifi)
            assertTrue(normalItem.isDownloading)
            assertTrue(normalItem.systemDownloadId > 0L)

            // Wait-for-Wi-Fi file remains queued while normal file runs; once Wi-Fi connects it starts.
            wifiFlag.set(true)
            manager.processWifiConnectedQueue()

            val storedWifiItem = repository.getById(wifiItem.id)!!
            assertTrue(storedWifiItem.waitForWifi)
            assertTrue(storedWifiItem.isDownloading)
            assertTrue(storedWifiItem.systemDownloadId > 0L)
            assertEquals(null, storedWifiItem.errorReason)
        } finally {
            manager.release()
        }
    }

    @Test
    fun `enabling wait for wifi mid-download queues only that file when wifi is off`() = runBlocking {
        val wifiFlag = AtomicBoolean(true)
        val manager = BrowserDownloadManager(
            context = context,
            repository = repository,
            wifiConnectedChecker = { wifiFlag.get() }
        )
        try {
            val first = manager.enqueueWebDownload(
                url = "https://example.com/movie.mkv",
                contentDisposition = "attachment; filename=\"movie.mkv\"",
                mimeType = "video/x-matroska",
                contentLength = 100_000_000L,
                waitForWifi = false
            )
            val second = manager.enqueueWebDownload(
                url = "https://example.com/notes.txt",
                contentDisposition = "attachment; filename=\"notes.txt\"",
                mimeType = "text/plain",
                contentLength = 2_048L,
                waitForWifi = false
            )

            assertTrue(first.isDownloading)
            assertTrue(second.isDownloading)

            // Turn off Wi-Fi and mark ONLY the first file as Wait for Wi-Fi
            wifiFlag.set(false)
            manager.setWaitForWifi(first, enabled = true)

            val updatedFirst = repository.getById(first.id)!!
            val untouchedSecond = repository.getById(second.id)!!

            assertTrue(updatedFirst.waitForWifi)
            assertEquals(DownloadStatus.QUEUED, updatedFirst.status)
            assertFalse(updatedFirst.isDownloading)
            assertEquals(-1L, updatedFirst.systemDownloadId)
            assertEquals(BrowserDownloadManager.WAIT_FOR_WIFI_REASON, updatedFirst.errorReason)

            assertFalse(untouchedSecond.waitForWifi)
            assertTrue(untouchedSecond.isDownloading)
            assertTrue(untouchedSecond.systemDownloadId > 0L)
        } finally {
            manager.release()
        }
    }

    @Test
    fun `download popup menu lets user edit filename, view type and size, copy url, and toggle Wait for Wi-Fi`(): Unit = runBlocking {
        val viewModel = BrowserViewModel()
        viewModel.attachDownloadRepository(repository)
        viewModel.setWifiConnectedForTesting(false)
        viewModel.requestWebDownload(
            url = "https://example.com/files/archive.zip?token=123456",
            contentDisposition = "attachment; filename=\"archive.zip\"",
            mimeType = "application/zip",
            contentLength = 8_388_608L
        )

        val request = viewModel.uiState.value.pendingDownloadRequest!!
        var confirmedName: String? = null
        var confirmedWaitForWifi: Boolean? = null

        composeTestRule.setContent {
            DownloadPromptDialog(
                request = request,
                defaultWaitForWifi = false,
                isWifiConnected = false,
                onDismiss = {},
                onConfirm = { name, wait ->
                    confirmedName = name
                    confirmedWaitForWifi = wait
                    viewModel.confirmPendingDownload(name, wait)
                }
            )
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("download_popup_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("download_popup_filename_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("download_popup_file_type_row").assertIsDisplayed()
        composeTestRule.onNodeWithTag("download_popup_file_type_icon").assertIsDisplayed()
        composeTestRule.onNodeWithTag("download_popup_file_type_text").assertIsDisplayed()
        composeTestRule.onNodeWithText("Archive (ZIP)").assertIsDisplayed()
        composeTestRule.onNodeWithTag("download_popup_file_size").assertIsDisplayed()
        composeTestRule.onNodeWithText("8.0 MB").assertIsDisplayed()
        composeTestRule.onNodeWithTag("download_popup_url_text").assertIsDisplayed()
        composeTestRule.onNodeWithTag("download_popup_copy_url_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("download_popup_cancel_btn").assertIsDisplayed()

        // Copy URL action places the download URL in system clipboard
        composeTestRule.onNodeWithTag("download_popup_copy_url_btn").performClick()
        composeTestRule.waitForIdle()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        assertEquals(
            "https://example.com/files/archive.zip?token=123456",
            clipboard.primaryClip?.getItemAt(0)?.text?.toString()
        )

        // Edit file name on top
        composeTestRule.onNodeWithTag("download_popup_filename_input")
            .performTextReplacement("custom-archive.zip")
        composeTestRule.waitForIdle()

        // Enable Wait for Wi-Fi
        composeTestRule.onNodeWithTag("download_popup_wait_for_wifi_row").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Queue for Wi-Fi").assertIsDisplayed()
        composeTestRule.onNodeWithTag("download_popup_confirm_btn").performClick()
        composeTestRule.waitForIdle()

        assertEquals("custom-archive.zip", confirmedName)
        assertEquals(true, confirmedWaitForWifi)

        val persisted = withTimeout(5_000) {
            viewModel.uiState.first { it.downloadItems.isNotEmpty() }
        }
        val item = persisted.downloadItems.first()
        assertEquals("custom-archive.zip", item.fileName)
        assertTrue(item.waitForWifi)
        assertEquals(DownloadStatus.QUEUED, item.status)
        assertFalse(item.isDownloading)
        assertEquals(BrowserDownloadManager.WAIT_FOR_WIFI_REASON, item.errorReason)
    }

    @Test
    fun `every downloading file card displays wait for wifi toggle chip and menu option`() {
        val toggledCalls = mutableListOf<Pair<String, Boolean>>()
        val items = listOf(
            DownloadItem(
                id = "active-1",
                fileName = "ubuntu.iso",
                url = "https://example.com/ubuntu.iso",
                totalBytes = 10_000L,
                downloadedBytes = 2_000L,
                speedBytesPerSec = 50_000L,
                isDownloading = true,
                extension = "iso",
                status = DownloadStatus.RUNNING,
                waitForWifi = false
            ),
            DownloadItem(
                id = "wifi-2",
                fileName = "backup.zip",
                url = "https://example.com/backup.zip",
                totalBytes = 20_000L,
                downloadedBytes = 0L,
                isDownloading = false,
                extension = "zip",
                status = DownloadStatus.QUEUED,
                errorReason = BrowserDownloadManager.WAIT_FOR_WIFI_REASON,
                waitForWifi = true
            )
        )

        composeTestRule.setContent {
            DownloadScreen(
                downloadItems = items,
                onPauseOrResume = {},
                onDeleteDownload = {},
                onPauseAll = {},
                onResumeAll = {},
                onClearCompleted = {},
                onToggleWaitForWifi = { id, wait -> toggledCalls.add(id to wait) },
                isWifiConnected = false,
                onOpenSettings = {},
                onClose = {}
            )
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("download_wait_wifi_toggle_active-1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("download_wait_wifi_toggle_wifi-2").assertIsDisplayed()

        // Tap direct Wait for Wi-Fi chip on active file
        composeTestRule.onNodeWithTag("download_wait_wifi_toggle_active-1").performClick()
        composeTestRule.waitForIdle()
        assertEquals("active-1" to true, toggledCalls.first())

        // Open per-file 3-dot menu on queued Wi-Fi file and tap Wait for Wi-Fi toggle inside menu
        composeTestRule.onNodeWithTag("download_item_menu_wifi-2").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("download_item_menu_wait_wifi_wifi-2").performClick()
        composeTestRule.waitForIdle()
        assertEquals("wifi-2" to false, toggledCalls.last())
    }

    @Test
    fun `migration 3 to 4 adds waitForWifi column defaulting to false`() {
        val dbFile = File(context.cacheDir, "migration_3_4_test.db")
        if (dbFile.exists()) dbFile.delete()
        val config = androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbFile.absolutePath)
            .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(3) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    BrowsonDatabase.MIGRATION_1_2.migrate(db)
                    BrowsonDatabase.MIGRATION_2_3.migrate(db)
                    db.execSQL(
                        """
                        INSERT INTO downloads (id, fileName, url, totalBytes, downloadedBytes, speedBytesPerSec, isDownloading, extension, timestamp, systemDownloadId, localUri, mimeType, status, errorReason)
                        VALUES ('legacy-1', 'old.pdf', 'https://example.com/old.pdf', 1000, 1000, 0, 0, 'pdf', 12345, -1, NULL, 'application/pdf', 'COMPLETED', NULL)
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val sqliteDb = helper.writableDatabase
        BrowsonDatabase.MIGRATION_3_4.migrate(sqliteDb)
        val cursor = sqliteDb.query("SELECT id, waitForWifi FROM downloads WHERE id = 'legacy-1'")
        assertTrue(cursor.moveToFirst())
        assertEquals("legacy-1", cursor.getString(0))
        assertEquals(0, cursor.getInt(1))
        cursor.close()
        helper.close()
        dbFile.delete()
    }
}
