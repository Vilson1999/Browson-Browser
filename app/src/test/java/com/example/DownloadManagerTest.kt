package com.example

import android.Manifest
import android.app.Application
import android.app.DownloadManager
import android.app.NotificationManager
import android.content.Context
import android.util.Base64
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.downloads.DownloadRepository
import com.example.data.history.BrowsonDatabase
import com.example.downloads.BrowserDownloadManager
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import com.example.ui.BrowserViewModel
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DownloadManagerTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var context: Context
    private lateinit var database: BrowsonDatabase
    private lateinit var repository: DownloadRepository

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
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
    fun `download repository tracks progress completion and clears completed`() = runBlocking {
        val active = DownloadItem(
            id = "dl-1",
            fileName = "archive.zip",
            url = "https://example.com/archive.zip",
            totalBytes = 10_000L,
            downloadedBytes = 2_500L,
            speedBytesPerSec = 500_000L,
            isDownloading = true,
            extension = "zip",
            timestamp = 1000L,
            status = DownloadStatus.RUNNING
        )
        val completed = DownloadItem(
            id = "dl-2",
            fileName = "guide.pdf",
            url = "https://example.com/guide.pdf",
            totalBytes = 4_096L,
            downloadedBytes = 4_096L,
            speedBytesPerSec = 0L,
            isDownloading = false,
            extension = "pdf",
            timestamp = 2000L,
            status = DownloadStatus.COMPLETED
        )

        repository.upsert(active)
        repository.upsert(completed)

        val stored = repository.allDownloads.first()
        assertEquals(2, stored.size)
        assertEquals("dl-2", stored[0].id)
        assertTrue(stored[0].isCompleted)
        assertFalse(stored[1].isCompleted)

        repository.updateProgress(
            id = "dl-1",
            downloadedBytes = 7_500L,
            totalBytes = 10_000L,
            speedBytesPerSec = 900_000L,
            isDownloading = true,
            status = DownloadStatus.RUNNING
        )
        val updated = repository.getById("dl-1")
        assertNotNull(updated)
        assertEquals(7_500L, updated!!.downloadedBytes)
        assertEquals(900_000L, updated.speedBytesPerSec)

        repository.deleteCompleted()
        val remaining = repository.allDownloads.first()
        assertEquals(1, remaining.size)
        assertEquals("dl-1", remaining[0].id)
    }

    @Test
    fun `data uri download saves file, creates notification channels, and notifies`() = runBlocking {
        val manager = BrowserDownloadManager(context, repository)
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val shadowNm = Shadows.shadowOf(nm)

            val payload = Base64.encodeToString("hello browson".toByteArray(), Base64.NO_WRAP)
            val result = manager.enqueueWebDownload(
                url = "data:text/plain;base64,$payload",
                contentDisposition = "attachment; filename=\"notes.txt\"",
                mimeType = "text/plain"
            )

            assertEquals(DownloadStatus.COMPLETED, result.status)
            assertFalse(result.isDownloading)
            assertTrue(result.fileName.startsWith("notes"))
            assertNotNull(result.localUri)

            val savedFile = File(
                BrowserDownloadManager.getDownloadsDirectory(context),
                result.fileName
            )
            assertTrue(savedFile.exists())
            assertEquals("hello browson", savedFile.readText())
            savedFile.delete()

            assertNotNull(nm.getNotificationChannel(BrowserDownloadManager.CHANNEL_PROGRESS_ID))
            assertNotNull(nm.getNotificationChannel(BrowserDownloadManager.CHANNEL_COMPLETE_ID))
            assertTrue(shadowNm.allNotifications.isNotEmpty())
        } finally {
            manager.release()
        }
    }

    @Test
    fun `unknown totalBytes does not falsely mark download completed`() {
        val fresh = DownloadItem(
            id = "dl-unknown",
            fileName = "stream.mp4",
            url = "https://example.com/stream.mp4",
            totalBytes = 0L,
            downloadedBytes = 0L,
            isDownloading = true,
            extension = "mp4",
            status = DownloadStatus.QUEUED
        )
        assertFalse(fresh.isCompleted)

        val done = fresh.copy(status = DownloadStatus.COMPLETED, isDownloading = false)
        assertTrue(done.isCompleted)
    }

    @Test
    fun `viewModel download actions persist through repository`(): Unit = runBlocking {
        val viewModel = BrowserViewModel()
        viewModel.attachDownloadRepository(repository)

        val id1 = viewModel.addDownloadItem(
            fileName = "video.mp4",
            url = "https://example.com/video.mp4",
            totalBytes = 5_000L,
            extension = "mp4",
            downloadedBytes = 1_000L,
            isDownloading = true,
            status = DownloadStatus.RUNNING
        )
        val id2 = viewModel.addDownloadItem(
            fileName = "done.pdf",
            url = "https://example.com/done.pdf",
            totalBytes = 2_000L,
            extension = "pdf",
            downloadedBytes = 2_000L,
            isDownloading = false,
            status = DownloadStatus.COMPLETED
        )

        withTimeout(5_000) {
            viewModel.uiState.first { it.downloadItems.size == 2 }
        }

        viewModel.pauseOrResumeDownload(id1)
        val pausedState = withTimeout(5_000) {
            viewModel.uiState.first { state ->
                state.downloadItems.firstOrNull { it.id == id1 }?.status == DownloadStatus.PAUSED
            }
        }
        assertFalse(pausedState.downloadItems.first { it.id == id1 }.isDownloading)

        viewModel.resumeAllDownloads()
        withTimeout(5_000) {
            viewModel.uiState.first { state ->
                state.downloadItems.firstOrNull { it.id == id1 }?.isDownloading == true
            }
        }

        viewModel.clearCompletedDownloads()
        val afterClearCompleted = withTimeout(5_000) {
            viewModel.uiState.first { it.downloadItems.size == 1 }
        }
        assertEquals(id1, afterClearCompleted.downloadItems[0].id)

        viewModel.deleteDownload(id1)
        val afterDelete = withTimeout(5_000) {
            viewModel.uiState.first { it.downloadItems.isEmpty() }
        }
        assertTrue(afterDelete.downloadItems.isEmpty())
    }

    @Test
    fun `migration 2 to 3 creates downloads table cleanly`() {
        val dbFile = File(context.cacheDir, "migration_2_3_test.db")
        if (dbFile.exists()) dbFile.delete()
        val config = androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbFile.absolutePath)
            .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(2) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    BrowsonDatabase.MIGRATION_1_2.migrate(db)
                }
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val sqliteDb = helper.writableDatabase
        BrowsonDatabase.MIGRATION_2_3.migrate(sqliteDb)
        val cursor = sqliteDb.query("SELECT name FROM sqlite_master WHERE type='table' AND name='downloads'")
        assertTrue(cursor.moveToFirst())
        cursor.close()
        helper.close()
        dbFile.delete()
    }

    @Test
    fun `helper filename mime and error mapping functions work cleanly`() {
        val name = BrowserDownloadManager.guessSafeFileName(
            url = "https://example.com/files/report",
            contentDisposition = "attachment; filename=\"quarterly-report.pdf\"",
            mimeType = "application/pdf"
        )
        assertEquals("quarterly-report.pdf", name)
        assertEquals("application/pdf", BrowserDownloadManager.resolveMimeType("quarterly-report.pdf", null))
        assertEquals("Insufficient storage", BrowserDownloadManager.mapDownloadErrorReason(DownloadManager.ERROR_INSUFFICIENT_SPACE))
    }
}
