package com.example

import android.app.DownloadManager
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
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
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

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
        Shadows.shadowOf(context as android.app.Application)
            .grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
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

            val savedBytes = readDownloadedBytes(result)
            assertNotNull(savedBytes)
            assertEquals("hello browson", savedBytes!!.toString(Charsets.UTF_8))
            cleanupDownloadedItem(result)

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
    fun `viewModel download actions manage active paused and cleared items`() {
        val viewModel = BrowserViewModel()

        val id1 = viewModel.addDownloadItem(
            fileName = "video.mp4",
            url = "https://example.com/video.mp4",
            totalBytes = 5_000L,
            extension = "mp4"
        )
        val id2 = viewModel.addDownloadItem(
            fileName = "done.pdf",
            url = "https://example.com/done.pdf",
            totalBytes = 2_000L,
            extension = "pdf"
        )

        assertEquals(2, viewModel.uiState.value.downloadItems.size)

        viewModel.pauseOrResumeDownload(id1)
        assertFalse(viewModel.uiState.value.downloadItems.first { it.id == id1 }.isDownloading)

        viewModel.resumeAllDownloads()
        assertTrue(viewModel.uiState.value.downloadItems.first { it.id == id1 }.isDownloading)

        viewModel.deleteDownload(id2)
        assertEquals(1, viewModel.uiState.value.downloadItems.size)
        assertEquals(id1, viewModel.uiState.value.downloadItems[0].id)

        viewModel.clearAllDownloads()
        assertTrue(viewModel.uiState.value.downloadItems.isEmpty())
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

    @Test
    fun `wifiOnlyDownloads setting persists and opens Download Manager subpage`() {
        com.example.data.BrowserPreferencesStore.init(context)
        val viewModel = BrowserViewModel()
        viewModel.setWifiOnlyDownloads(true)
        assertTrue(viewModel.uiState.value.wifiOnlyDownloads)

        val restored = com.example.data.BrowserPreferencesStore.applyToState(com.example.ui.BrowserUiState())
        assertTrue(restored.wifiOnlyDownloads)

        viewModel.openSettingsScreen(com.example.ui.SettingsMenuPage.DOWNLOAD_MANAGER)
        assertEquals(com.example.ui.SettingsMenuPage.DOWNLOAD_MANAGER, viewModel.uiState.value.initialSettingsSubPage)
        assertTrue(viewModel.uiState.value.showSettingsScreen)

        viewModel.setWifiOnlyDownloads(false)
    }

    @Test
    fun `enqueueWebDownload streams http payload to completion on disk`(): Unit = runBlocking {
        val payload = ByteArray(32_768) { (it % 251).toByte() }
        val serverSocket = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val serverAccepted = java.util.concurrent.atomic.AtomicBoolean(false)
        val serverError = java.util.concurrent.atomic.AtomicReference<String?>(null)
        val serverThread = thread(start = true) {
            try {
                serverSocket.accept().use { client ->
                    serverAccepted.set(true)
                    val reader = client.getInputStream().bufferedReader()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val header = (
                        "HTTP/1.1 200 OK\r\n" +
                            "Content-Type: application/octet-stream\r\n" +
                            "Content-Disposition: attachment; filename=\"sample.bin\"\r\n" +
                            "Content-Length: ${payload.size}\r\n" +
                            "Connection: close\r\n\r\n"
                        ).toByteArray(Charsets.US_ASCII)
                    val out = client.getOutputStream()
                    out.write(header)
                    out.write(payload)
                    out.flush()
                    runCatching { client.shutdownOutput() }
                }
            } catch (t: Throwable) {
                serverError.set("${t::class.simpleName}:${t.message}")
            }
        }

        val manager = BrowserDownloadManager(context, repository)
        try {
            val queued = manager.enqueueWebDownload(
                url = "http://127.0.0.1:$port/download?id=1",
                contentDisposition = "attachment; filename=\"sample.bin\"",
                mimeType = "application/octet-stream",
                contentLength = payload.size.toLong()
            )

            val terminal = kotlinx.coroutines.withTimeoutOrNull(10_000L) {
                repository.allDownloads.first { list ->
                    val st = list.firstOrNull { it.id == queued.id }?.status
                    st == DownloadStatus.COMPLETED || st == DownloadStatus.FAILED
                }.first { it.id == queued.id }
            } ?: run {
                val snap = repository.getById(queued.id)
                val dir = BrowserDownloadManager.getDownloadsDirectory(context)
                val part = File(dir, "${queued.fileName}.part")
                val target = File(dir, queued.fileName)
                val workerStacks = Thread.getAllStackTraces().entries
                    .filter { (t, st) ->
                        st.any { el ->
                            el.className.contains("BrowserDownloadManager") ||
                                el.className.contains("Download")
                        } || t.name.contains("DefaultDispatcher") || t.name.contains("arch_disk")
                    }
                    .joinToString("\n  ") { (t, st) ->
                        "${t.name}[${t.state}]:\n    ${st.take(20).joinToString(" -> ") { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }}"
                    }
                throw AssertionError(
                    "Timed out! stage=${manager.debugStage} serverAccepted=${serverAccepted.get()} serverError=${serverError.get()} " +
                        "part=${part.exists()}/${part.length()} target=${target.exists()}/${target.length()} " +
                        "snap=$snap\nstacks=[\n  $workerStacks\n]"
                )
            }

            assertEquals("Expected completed but failed with: ${terminal.errorReason}", DownloadStatus.COMPLETED, terminal.status)
            assertFalse(terminal.isDownloading)
            assertEquals(payload.size.toLong(), terminal.downloadedBytes)
            assertEquals(payload.size.toLong(), terminal.totalBytes)

            val savedBytes = readDownloadedBytes(terminal)
            assertNotNull(savedBytes)
            assertEquals(payload.size, savedBytes!!.size)
            assertTrue(payload.contentEquals(savedBytes))
            cleanupDownloadedItem(terminal)
        } finally {
            manager.release()
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000L) }
        }
    }

    @Test
    fun `enqueueWebDownload marks http 404 as failed cleanly instead of hanging`(): Unit = runBlocking {
        val serverSocket = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val serverThread = thread(start = true) {
            runCatching {
                serverSocket.accept().use { client ->
                    val reader = client.getInputStream().bufferedReader()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val response = (
                        "HTTP/1.1 404 Not Found\r\n" +
                            "Content-Length: 0\r\n" +
                            "Connection: close\r\n\r\n"
                        ).toByteArray(Charsets.US_ASCII)
                    client.getOutputStream().write(response)
                    client.getOutputStream().flush()
                }
            }
        }

        val manager = BrowserDownloadManager(context, repository)
        try {
            val queued = manager.enqueueWebDownload(
                url = "http://127.0.0.1:$port/missing.zip",
                mimeType = "application/zip"
            )

            val failed = withTimeout(5_000L) {
                repository.allDownloads.first { list ->
                    list.firstOrNull { it.id == queued.id }?.status == DownloadStatus.FAILED
                }.first { it.id == queued.id }
            }

            assertEquals(DownloadStatus.FAILED, failed.status)
            assertFalse(failed.isDownloading)
            assertEquals("File not found (HTTP 404)", failed.errorReason)
        } finally {
            manager.release()
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000L) }
        }
    }

    private fun readDownloadedBytes(item: DownloadItem): ByteArray? {
        val parsed = item.localUri?.takeIf { it.isNotBlank() }?.let(Uri::parse)
        if (parsed?.scheme == "content") {
            context.contentResolver.openInputStream(parsed)?.use { return it.readBytes() }
        }
        val file = when {
            parsed?.scheme == "file" && !parsed.path.isNullOrBlank() -> File(parsed.path!!)
            else -> File(BrowserDownloadManager.getDownloadsDirectory(context), item.fileName)
        }
        return if (file.exists()) file.readBytes() else null
    }

    private fun cleanupDownloadedItem(item: DownloadItem) {
        val parsed = item.localUri?.takeIf { it.isNotBlank() }?.let(Uri::parse)
        if (parsed?.scheme == "content") {
            runCatching { context.contentResolver.delete(parsed, null, null) }
        }
        val file = when {
            parsed?.scheme == "file" && !parsed.path.isNullOrBlank() -> File(parsed.path!!)
            else -> File(BrowserDownloadManager.getDownloadsDirectory(context), item.fileName)
        }
        if (file.exists()) file.delete()
    }
}
