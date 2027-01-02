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
        ensureTestNetworkConnected(context)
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

    @Test
    fun `pauseOrResumeById pauses mid-stream without failing or reverting to running and resumes to completion`(): Unit = runBlocking {
        val payload = ByteArray(128 * 1024) { (it % 239).toByte() }
        val splitPoint = 32 * 1024
        val serverSocket = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val firstChunkSentLatch = java.util.concurrent.CountDownLatch(1)
        val allowRemainingServer = java.util.concurrent.atomic.AtomicBoolean(false)
        val requestCount = java.util.concurrent.atomic.AtomicInteger(0)
        val resumeRangeObserved = java.util.concurrent.atomic.AtomicLong(-1L)

        val serverThread = thread(start = true) {
            while (!serverSocket.isClosed) {
                val client = runCatching { serverSocket.accept() }.getOrNull() ?: break
                thread(start = true) {
                    runCatching {
                        client.use { sock ->
                            val reader = sock.getInputStream().bufferedReader()
                            var rangeStart = 0L
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (line.startsWith("Range:", ignoreCase = true)) {
                                    val value = line.substringAfter("bytes=", "").substringBefore('-').trim().toLongOrNull()
                                    if (value != null) rangeStart = value
                                }
                                if (line.isEmpty()) break
                            }
                            val reqIdx = requestCount.incrementAndGet()
                            val out = sock.getOutputStream()
                            if (rangeStart > 0L) {
                                resumeRangeObserved.set(rangeStart)
                                val start = rangeStart.toInt().coerceIn(0, payload.size)
                                val remaining = payload.size - start
                                val header = (
                                    "HTTP/1.1 206 Partial Content\r\n" +
                                        "Content-Type: application/octet-stream\r\n" +
                                        "Content-Range: bytes $start-${payload.size - 1}/${payload.size}\r\n" +
                                        "Content-Length: $remaining\r\n" +
                                        "Connection: close\r\n\r\n"
                                    ).toByteArray(Charsets.US_ASCII)
                                out.write(header)
                                out.write(payload, start, remaining)
                                out.flush()
                            } else {
                                val header = (
                                    "HTTP/1.1 200 OK\r\n" +
                                        "Content-Type: application/octet-stream\r\n" +
                                        "Content-Disposition: attachment; filename=\"pause-resume.bin\"\r\n" +
                                        "Content-Length: ${payload.size}\r\n" +
                                        "Accept-Ranges: bytes\r\n" +
                                        "Connection: close\r\n\r\n"
                                    ).toByteArray(Charsets.US_ASCII)
                                out.write(header)
                                out.write(payload, 0, splitPoint)
                                out.flush()
                                if (reqIdx == 1) {
                                    firstChunkSentLatch.countDown()
                                    while (!allowRemainingServer.get() && !serverSocket.isClosed) {
                                        Thread.sleep(25L)
                                    }
                                    if (allowRemainingServer.get()) {
                                        out.write(payload, splitPoint, payload.size - splitPoint)
                                        out.flush()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val manager = BrowserDownloadManager(context, repository)
        try {
            val queued = manager.enqueueWebDownload(
                url = "http://127.0.0.1:$port/pause-resume.bin",
                contentDisposition = "attachment; filename=\"pause-resume.bin\"",
                mimeType = "application/octet-stream",
                contentLength = payload.size.toLong()
            )

            assertTrue(firstChunkSentLatch.await(5, java.util.concurrent.TimeUnit.SECONDS))
            withTimeout(5_000L) {
                repository.allDownloads.first { list ->
                    val item = list.firstOrNull { it.id == queued.id }
                    item?.status == DownloadStatus.RUNNING && item.downloadedBytes > 0L
                }
            }

            // Pause immediately while the socket is open and stalled after persisted progress
            manager.pauseOrResumeById(queued.id)

            val paused = withTimeout(5_000L) {
                repository.allDownloads.first { list ->
                    val item = list.firstOrNull { it.id == queued.id }
                    item?.status == DownloadStatus.PAUSED && !item.isDownloading
                }.first { it.id == queued.id }
            }
            assertEquals(DownloadStatus.PAUSED, paused.status)
            assertFalse(paused.isDownloading)
            assertEquals(0L, paused.speedBytesPerSec)

            // Wait briefly and verify no zombie progress ticks revert PAUSED back to RUNNING or FAILED
            kotlinx.coroutines.delay(450L)
            val stillPaused = repository.getById(queued.id)!!
            assertEquals(DownloadStatus.PAUSED, stillPaused.status)
            assertFalse(stillPaused.isDownloading)

            // Now resume and allow remaining bytes
            allowRemainingServer.set(true)
            manager.pauseOrResumeById(queued.id)

            val completed = withTimeout(10_000L) {
                repository.allDownloads.first { list ->
                    val st = list.firstOrNull { it.id == queued.id }?.status
                    st == DownloadStatus.COMPLETED || st == DownloadStatus.FAILED
                }.first { it.id == queued.id }
            }

            assertEquals("Expected completed but got ${completed.status} (${completed.errorReason})", DownloadStatus.COMPLETED, completed.status)
            assertFalse(completed.isDownloading)
            assertTrue("Expected HTTP Range resume > 0, got ${resumeRangeObserved.get()}", resumeRangeObserved.get() > 0L)
            val savedBytes = readDownloadedBytes(completed)
            assertNotNull(savedBytes)
            assertTrue(payload.contentEquals(savedBytes))
            cleanupDownloadedItem(completed)
        } finally {
            manager.release()
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000L) }
        }
    }

    @Test
    fun `running download writes directly to destination with localUri set and no part or seg cache files`() = runBlocking {
        val part1 = ByteArray(16 * 1024) { 0x33 }
        val part2 = ByteArray(16 * 1024) { 0x55 }
        val firstChunkSent = java.util.concurrent.CountDownLatch(1)
        val allowFinish = java.util.concurrent.atomic.AtomicBoolean(false)
        val serverSocket = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort

        val serverThread = thread(start = true) {
            while (!serverSocket.isClosed) {
                val sock = runCatching { serverSocket.accept() }.getOrNull() ?: break
                thread(start = true) {
                    runCatching {
                        sock.use { client ->
                            val reader = client.getInputStream().bufferedReader()
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (line.isEmpty()) break
                            }
                            val out = client.getOutputStream()
                            val header = (
                                "HTTP/1.1 200 OK\r\n" +
                                    "Content-Type: application/octet-stream\r\n" +
                                    "Content-Length: ${part1.size + part2.size}\r\n" +
                                    "Connection: close\r\n\r\n"
                                ).toByteArray(Charsets.US_ASCII)
                            out.write(header)
                            out.write(part1)
                            out.flush()
                            firstChunkSent.countDown()
                            while (!allowFinish.get() && !serverSocket.isClosed) {
                                Thread.sleep(20L)
                            }
                            if (allowFinish.get()) {
                                out.write(part2)
                                out.flush()
                            }
                        }
                    }
                }
            }
        }

        val manager = BrowserDownloadManager(context, repository)
        val dir = BrowserDownloadManager.getDownloadsDirectory(context)
        val fileName = "direct_visible.bin"
        try {
            val queued = manager.enqueueWebDownload(
                url = "http://127.0.0.1:$port/$fileName",
                contentDisposition = "attachment; filename=\"$fileName\"",
                mimeType = "application/octet-stream",
                contentLength = (part1.size + part2.size).toLong(),
                overrideFileName = fileName
            )

            assertTrue(firstChunkSent.await(5, java.util.concurrent.TimeUnit.SECONDS))
            val running = withTimeout(5_000L) {
                repository.allDownloads.first { list ->
                    val item = list.firstOrNull { it.id == queued.id }
                    item?.status == DownloadStatus.RUNNING && !item.localUri.isNullOrBlank()
                }.first { it.id == queued.id }
            }

            assertNotNull(running.localUri)
            assertFalse(File(dir, "$fileName.part").exists())
            assertTrue(dir.listFiles { f -> f.name.startsWith("$fileName.part.seg") }.isNullOrEmpty())

            allowFinish.set(true)
            val completed = withTimeout(10_000L) {
                repository.allDownloads.first { list ->
                    list.firstOrNull { it.id == queued.id }?.status == DownloadStatus.COMPLETED
                }.first { it.id == queued.id }
            }

            val saved = readDownloadedBytes(completed)
            assertNotNull(saved)
            assertTrue((part1 + part2).contentEquals(saved))
            assertFalse(File(dir, "$fileName.part").exists())
            cleanupDownloadedItem(completed)
        } finally {
            manager.release()
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000L) }
            File(dir, fileName).delete()
            File(dir, "$fileName.part").delete()
        }
    }

    @Test
    fun `default download request omits Origin and fallback order covers browser nav and referer stripping`() {
        val req = BrowserDownloadManager.buildDownloadHttpRequest(
            url = "https://cdn.groovy.monster/download/sample.mp4",
            userAgent = "TestBrowser/1.0",
            referer = "https://animetoonhindi.com/cdn/lipt/ep1",
            cookies = "sid=abc123"
        )
        assertEquals("https://animetoonhindi.com/cdn/lipt/ep1", req.header("Referer"))
        assertEquals(null, req.header("Origin"))
        assertEquals("sid=abc123", req.header("Cookie"))

        val order = BrowserDownloadManager.buildDownloadHeaderFallbackOrder(
            referer = "https://animetoonhindi.com/cdn/lipt/ep1",
            hasCookies = true
        )
        assertTrue(order.size >= 4)
        assertFalse("First attempt must not include Origin", order.first().includeOrigin)
        assertTrue("First attempt must keep Referer", order.first().includeReferer)
        assertTrue("Order must include browser navigation headers", order.any { it.useBrowserNavigationHeaders })
        assertTrue("Order must include dropping Referer", order.any { !it.includeReferer })
        assertTrue("Order must include pairing Origin as fallback", order.any { it.includeOrigin && it.includeReferer })
        assertTrue("Order must include dropping cookies as fallback", order.any { !it.includeCookies })
        assertEquals(order.size, order.distinct().size)

        val navReq = BrowserDownloadManager.buildDownloadHttpRequest(
            url = "https://cdn.groovy.monster/download/sample.mp4",
            userAgent = "TestBrowser/1.0",
            referer = "https://animetoonhindi.com/cdn/lipt/ep1",
            cookies = "sid=abc123",
            headerProfile = order.first { it.useBrowserNavigationHeaders && it.includeReferer }
        )
        assertEquals("cross-site", navReq.header("Sec-Fetch-Site"))
        assertEquals("document", navReq.header("Sec-Fetch-Dest"))
        assertEquals("navigate", navReq.header("Sec-Fetch-Mode"))
        assertEquals(null, navReq.header("Origin"))
    }

    @Test
    fun `download manager recovers from HTTP 403 caused by cross-origin Referer and Range probe`() = runBlocking {
        val payload = "BlueBoxEpisodePayload-".repeat(64).toByteArray(Charsets.UTF_8)
        val receivedRequests = java.util.Collections.synchronizedList(mutableListOf<Map<String, String>>())
        val serverSocket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val running = java.util.concurrent.atomic.AtomicBoolean(true)

        val serverThread = thread(isDaemon = true) {
            while (running.get()) {
                val client = try {
                    serverSocket.accept()
                } catch (_: Exception) {
                    break
                }
                thread(isDaemon = true) {
                    client.use { socket ->
                        socket.soTimeout = 3000
                        val reader = socket.getInputStream().bufferedReader(Charsets.US_ASCII)
                        val headers = mutableMapOf<String, String>()
                        val requestLine = reader.readLine() ?: return@use
                        headers["__line"] = requestLine
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            val idx = line.indexOf(':')
                            if (idx > 0) {
                                headers[line.substring(0, idx).trim().lowercase()] =
                                    line.substring(idx + 1).trim()
                            }
                        }
                        receivedRequests.add(headers)
                        val out = socket.getOutputStream()
                        val hasOrigin = headers.containsKey("origin")
                        val hasForeignReferer = headers["referer"]?.contains("animetoonhindi.com") == true
                        val isZeroByteRange = headers["range"] == "bytes=0-0"
                        if (hasOrigin || hasForeignReferer || isZeroByteRange) {
                            val body = "Forbidden".toByteArray(Charsets.UTF_8)
                            out.write(
                                ("HTTP/1.1 403 Forbidden\r\n" +
                                    "Content-Type: text/plain\r\n" +
                                    "Content-Length: ${body.size}\r\n" +
                                    "Connection: close\r\n\r\n").toByteArray(Charsets.US_ASCII)
                            )
                            out.write(body)
                            out.flush()
                        } else {
                            out.write(
                                ("HTTP/1.1 200 OK\r\n" +
                                    "Content-Type: video/mp4\r\n" +
                                    "Content-Length: ${payload.size}\r\n" +
                                    "Connection: close\r\n\r\n").toByteArray(Charsets.US_ASCII)
                            )
                            out.write(payload)
                            out.flush()
                        }
                    }
                }
            }
        }

        val manager = BrowserDownloadManager(context, repository)
        val fileName = "bluebox_403_recovery.mp4"
        val dir = BrowserDownloadManager.getDownloadsDirectory(context)
        try {
            val queued = manager.enqueueWebDownload(
                url = "http://127.0.0.1:$port/download/$fileName",
                userAgent = "TestBrowser/1.0",
                contentDisposition = null,
                mimeType = "video/mp4",
                contentLength = payload.size.toLong(),
                referer = "https://animetoonhindi.com/cdn/lipt/ep1",
                overrideFileName = fileName
            )

            val completed = withTimeout(10_000L) {
                repository.allDownloads.first { list ->
                    list.firstOrNull { it.id == queued.id }?.status == DownloadStatus.COMPLETED
                }.first { it.id == queued.id }
            }

            val saved = readDownloadedBytes(completed)
            assertNotNull(saved)
            assertTrue("Downloaded bytes should match payload after 403 fallback", payload.contentEquals(saved))
            assertTrue("Server should have seen a rejected attempt before fallback", receivedRequests.size >= 2)
            assertTrue("No request should have included Origin on default GET fallback before succeeding",
                receivedRequests.last().containsKey("origin").not()
            )
            cleanupDownloadedItem(completed)
        } finally {
            running.set(false)
            manager.release()
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000L) }
            File(dir, fileName).delete()
            File(dir, "$fileName.part").delete()
        }
    }

    @Test
    fun `fallback order includes origin-only referer, target-origin referer, client hints, and HTTP 1_1`() {
        val url = "https://cdn.groovy.monster/download/sample.mp4"
        val referer = "https://animetoonhindi.com/cdn/lipt/ep1"
        val ua = "Mozilla/5.0 (Linux; Android 15) Chrome/131.0.0.0 Mobile Safari/537.36"
        val order = BrowserDownloadManager.buildDownloadHeaderFallbackOrder(
            referer = referer,
            hasCookies = true
        )
        val originOnlyProfile = order.firstOrNull { it.useOriginOnlyReferer }
        val targetOriginProfile = order.firstOrNull { it.useTargetOriginReferer }
        val http1Profile = order.firstOrNull { it.forceHttp1 }
        val navProfile = order.firstOrNull { it.useBrowserNavigationHeaders && it.includeReferer }
        assertNotNull("Expected origin-only Referer fallback", originOnlyProfile)
        assertNotNull("Expected target-origin Referer fallback", targetOriginProfile)
        assertNotNull("Expected HTTP/1.1 fallback", http1Profile)
        assertNotNull("Expected browser navigation fallback", navProfile)

        val originOnlyReq = BrowserDownloadManager.buildDownloadHttpRequest(
            url = url,
            userAgent = ua,
            referer = referer,
            cookies = "sid=abc",
            headerProfile = originOnlyProfile!!
        )
        assertEquals("https://animetoonhindi.com/", originOnlyReq.header("Referer"))
        assertEquals("en-US,en;q=0.9", originOnlyReq.header("Accept-Language"))

        val targetOriginReq = BrowserDownloadManager.buildDownloadHttpRequest(
            url = url,
            userAgent = ua,
            referer = referer,
            cookies = "sid=abc",
            headerProfile = targetOriginProfile!!
        )
        assertEquals("https://cdn.groovy.monster/", targetOriginReq.header("Referer"))

        val navReq = BrowserDownloadManager.buildDownloadHttpRequest(
            url = url,
            userAgent = ua,
            referer = referer,
            cookies = "sid=abc",
            headerProfile = navProfile!!
        )
        assertTrue(navReq.header("Sec-CH-UA")?.contains("131") == true)
        assertEquals("?1", navReq.header("Sec-CH-UA-Mobile"))
        assertEquals("\"Android\"", navReq.header("Sec-CH-UA-Platform"))
    }

    @Test
    fun `redirectCookieInterceptor strips Origin and previous-host Cookie on cross-host redirect`() {
        val targetHeaders = java.util.concurrent.atomic.AtomicReference<Map<String, String>>()
        val serverSocket = ServerSocket(0, 8)
        val port = serverSocket.localPort
        val running = java.util.concurrent.atomic.AtomicBoolean(true)
        val serverThread = thread(isDaemon = true) {
            while (running.get()) {
                val client = try {
                    serverSocket.accept()
                } catch (_: Exception) {
                    break
                }
                thread(isDaemon = true) {
                    client.use { socket ->
                        socket.soTimeout = 3000
                        val reader = socket.getInputStream().bufferedReader(Charsets.US_ASCII)
                        val requestLine = reader.readLine() ?: return@use
                        val path = requestLine.substringAfter(' ').substringBefore(' ')
                        val headers = mutableMapOf<String, String>()
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            val idx = line.indexOf(':')
                            if (idx > 0) {
                                headers[line.substring(0, idx).trim().lowercase()] =
                                    line.substring(idx + 1).trim()
                            }
                        }
                        val out = socket.getOutputStream()
                        if (path.startsWith("/hop")) {
                            out.write(
                                ("HTTP/1.1 302 Found\r\n" +
                                    "Location: http://localhost:$port/final\r\n" +
                                    "Set-Cookie: hop_tok=999; Path=/\r\n" +
                                    "Content-Length: 0\r\n" +
                                    "Connection: close\r\n\r\n").toByteArray(Charsets.US_ASCII)
                            )
                        } else {
                            targetHeaders.set(headers)
                            val body = "ok".toByteArray(Charsets.UTF_8)
                            out.write(
                                ("HTTP/1.1 200 OK\r\n" +
                                    "Content-Type: video/mp4\r\n" +
                                    "Content-Length: ${body.size}\r\n" +
                                    "Connection: close\r\n\r\n").toByteArray(Charsets.US_ASCII)
                            )
                            out.write(body)
                        }
                        out.flush()
                    }
                }
            }
        }

        try {
            val client = okhttp3.OkHttpClient.Builder()
                .addNetworkInterceptor(com.example.downloads.DownloadHttpCompat.redirectCookieInterceptor)
                .build()
            val req = okhttp3.Request.Builder()
                .url("http://127.0.0.1:$port/hop")
                .header("Origin", "https://origin.example.com")
                .header("Cookie", "site_sid=secret")
                .tag(
                    com.example.downloads.DownloadRedirectState::class.java,
                    com.example.downloads.DownloadRedirectState(
                        initialHost = "127.0.0.1",
                        includeCookies = true,
                        cookieLookup = { null }
                    )
                )
                .build()
            client.newCall(req).execute().use { resp ->
                assertEquals(200, resp.code)
                assertEquals("ok", resp.body?.string())
            }
            val received = targetHeaders.get()
            assertNotNull(received)
            assertFalse("Cross-host redirect must strip Origin", received!!.containsKey("origin"))
            assertFalse("Cross-host redirect must strip previous-host Cookie", received.containsKey("cookie"))
        } finally {
            running.set(false)
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000L) }
        }
    }

    @Test
    fun `zero-byte Range probe stops after first 403 and falls through to plain GET`() = runBlocking {
        val payload = "ZeroByteShortCircuit-".repeat(48).toByteArray(Charsets.UTF_8)
        val zeroByteProbeCount = java.util.concurrent.atomic.AtomicInteger(0)
        val serverSocket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val running = java.util.concurrent.atomic.AtomicBoolean(true)
        val serverThread = thread(isDaemon = true) {
            while (running.get()) {
                val client = try {
                    serverSocket.accept()
                } catch (_: Exception) {
                    break
                }
                thread(isDaemon = true) {
                    client.use { socket ->
                        socket.soTimeout = 3000
                        val reader = socket.getInputStream().bufferedReader(Charsets.US_ASCII)
                        reader.readLine() ?: return@use
                        var rangeHeader: String? = null
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            if (line.startsWith("Range:", ignoreCase = true)) {
                                rangeHeader = line.substringAfter(':').trim()
                            }
                        }
                        val out = socket.getOutputStream()
                        if (rangeHeader == "bytes=0-0") {
                            zeroByteProbeCount.incrementAndGet()
                            out.write(
                                ("HTTP/1.1 403 Forbidden\r\n" +
                                    "Content-Length: 0\r\n" +
                                    "Connection: close\r\n\r\n").toByteArray(Charsets.US_ASCII)
                            )
                        } else {
                            out.write(
                                ("HTTP/1.1 200 OK\r\n" +
                                    "Content-Type: video/mp4\r\n" +
                                    "Content-Length: ${payload.size}\r\n" +
                                    "Connection: close\r\n\r\n").toByteArray(Charsets.US_ASCII)
                            )
                            out.write(payload)
                        }
                        out.flush()
                    }
                }
            }
        }

        val manager = BrowserDownloadManager(context, repository)
        val fileName = "range_probe_once.mp4"
        val dir = BrowserDownloadManager.getDownloadsDirectory(context)
        try {
            val queued = manager.enqueueWebDownload(
                url = "http://127.0.0.1:$port/$fileName",
                userAgent = "TestBrowser/1.0",
                contentDisposition = null,
                mimeType = "video/mp4",
                contentLength = payload.size.toLong(),
                referer = "https://animetoonhindi.com/cdn/lipt/ep1",
                overrideFileName = fileName
            )
            val completed = withTimeout(10_000L) {
                repository.allDownloads.first { list ->
                    list.firstOrNull { it.id == queued.id }?.status == DownloadStatus.COMPLETED
                }.first { it.id == queued.id }
            }
            assertTrue(payload.contentEquals(readDownloadedBytes(completed)))
            assertEquals("Zero-byte Range probe must stop after first 403", 1, zeroByteProbeCount.get())
            cleanupDownloadedItem(completed)
        } finally {
            running.set(false)
            manager.release()
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000L) }
            File(dir, fileName).delete()
            File(dir, "$fileName.part").delete()
        }
    }

    @Test
    fun `probeStreamQualities detects multi-quality HLS on opaque URL without m3u8 extension`() = runBlocking {
        val masterBody = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=4500000,RESOLUTION=1920x1080
            /v/1080p.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2400000,RESOLUTION=1280x720
            /v/720p.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=640x360
            /v/360p.m3u8
        """.trimIndent().toByteArray(Charsets.UTF_8)
        val serverSocket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val running = java.util.concurrent.atomic.AtomicBoolean(true)
        val serverThread = thread(isDaemon = true) {
            while (running.get()) {
                val client = try {
                    serverSocket.accept()
                } catch (_: Exception) {
                    break
                }
                thread(isDaemon = true) {
                    client.use { socket ->
                        socket.soTimeout = 3000
                        val reader = socket.getInputStream().bufferedReader(Charsets.US_ASCII)
                        val requestLine = reader.readLine() ?: return@use
                        val path = requestLine.substringAfter(' ').substringBefore(' ')
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        val out = socket.getOutputStream()
                        if (path.startsWith("/stream/episode1")) {
                            out.write(
                                ("HTTP/1.1 200 OK\r\n" +
                                    "Content-Type: text/plain\r\n" +
                                    "Content-Length: ${masterBody.size}\r\n" +
                                    "Connection: close\r\n\r\n").toByteArray(Charsets.US_ASCII)
                            )
                            out.write(masterBody)
                        } else {
                            val media = "#EXTM3U\n#EXTINF:4.0,\nseg0.ts\n#EXT-X-ENDLIST".toByteArray(Charsets.UTF_8)
                            out.write(
                                ("HTTP/1.1 200 OK\r\n" +
                                    "Content-Type: application/vnd.apple.mpegurl\r\n" +
                                    "Content-Length: ${media.size}\r\n" +
                                    "Connection: close\r\n\r\n").toByteArray(Charsets.US_ASCII)
                            )
                            out.write(media)
                        }
                        out.flush()
                    }
                }
            }
        }

        val manager = BrowserDownloadManager(
            context = context,
            repository = repository,
            httpClient = okhttp3.OkHttpClient.Builder().build()
        )
        try {
            val options = manager.probeStreamQualities(
                url = "http://127.0.0.1:$port/stream/episode1",
                userAgent = "TestBrowser/1.0",
                referer = "https://toono.app/episode/test",
                mimeType = "application/octet-stream"
            )
            val labels = options.filterNot { it.isAudioOnly }.map { it.label }
            assertEquals(listOf("1080p", "720p", "360p"), labels)
        } finally {
            running.set(false)
            manager.release()
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000L) }
        }
    }

    @Test
    fun `DownloadHttpCompat retry helpers cover 502, Cloudflare 520-526, Retry-After, and HTTP2 errors`() {
        assertTrue(com.example.downloads.DownloadHttpCompat.isRetryableHttpCode(502))
        assertTrue(com.example.downloads.DownloadHttpCompat.isRetryableHttpCode(503))
        assertTrue(com.example.downloads.DownloadHttpCompat.isRetryableHttpCode(504))
        assertTrue(com.example.downloads.DownloadHttpCompat.isRetryableHttpCode(425))
        assertTrue(com.example.downloads.DownloadHttpCompat.isRetryableHttpCode(429))
        assertTrue(com.example.downloads.DownloadHttpCompat.isRetryableHttpCode(522))
        assertFalse(com.example.downloads.DownloadHttpCompat.isRetryableHttpCode(404))
        assertFalse(com.example.downloads.DownloadHttpCompat.isRetryableHttpCode(403))
        assertEquals(2000L, com.example.downloads.DownloadHttpCompat.parseRetryAfterMillis("2"))
        assertEquals(250L, com.example.downloads.DownloadHttpCompat.parseRetryAfterMillis("0"))
        assertEquals(5000L, com.example.downloads.DownloadHttpCompat.parseRetryAfterMillis("99"))
        val baseNowMs = 1_700_000_000_000L
        val fmt = java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("GMT")
        }
        val futureDate = fmt.format(java.util.Date(baseNowMs + 3_000L))
        val farFutureDate = fmt.format(java.util.Date(baseNowMs + 60_000L))
        val pastDate = fmt.format(java.util.Date(baseNowMs - 5_000L))
        assertEquals(3000L, com.example.downloads.DownloadHttpCompat.parseRetryAfterMillis(futureDate, maxMs = 5_000L, nowMs = baseNowMs))
        assertEquals(5000L, com.example.downloads.DownloadHttpCompat.parseRetryAfterMillis(farFutureDate, maxMs = 5_000L, nowMs = baseNowMs))
        assertEquals(250L, com.example.downloads.DownloadHttpCompat.parseRetryAfterMillis(pastDate, maxMs = 5_000L, nowMs = baseNowMs))
        org.junit.Assert.assertNull(com.example.downloads.DownloadHttpCompat.parseRetryAfterMillis("not-a-number"))
        assertTrue(com.example.downloads.DownloadHttpCompat.shouldRetryWithHttp1OnFailure(java.net.ProtocolException("bad frame")))
        assertTrue(com.example.downloads.DownloadHttpCompat.shouldRetryWithHttp1OnFailure(java.io.EOFException("eof")))
        assertTrue(com.example.downloads.DownloadHttpCompat.formatHttpErrorMessage(425).contains("HTTP 425"))
        assertTrue(com.example.downloads.DownloadHttpCompat.formatHttpErrorMessage(502).contains("HTTP 502"))
    }

    @Test
    fun `download manager recovers from HTTP 502 on Range probe and transient 502 on GET`() = runBlocking {
        val payload = "Psyren502RecoveryPayload-".repeat(64).toByteArray(Charsets.UTF_8)
        val rangeProbe502Count = java.util.concurrent.atomic.AtomicInteger(0)
        val getAttempts = java.util.concurrent.atomic.AtomicInteger(0)
        val serverSocket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val running = java.util.concurrent.atomic.AtomicBoolean(true)
        val serverThread = thread(isDaemon = true) {
            while (running.get()) {
                val client = try {
                    serverSocket.accept()
                } catch (_: Exception) {
                    break
                }
                thread(isDaemon = true) {
                    client.use { socket ->
                        socket.soTimeout = 3000
                        val reader = socket.getInputStream().bufferedReader(Charsets.US_ASCII)
                        reader.readLine() ?: return@use
                        var rangeHeader: String? = null
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            if (line.startsWith("Range:", ignoreCase = true)) {
                                rangeHeader = line.substringAfter(':').trim()
                            }
                        }
                        val out = socket.getOutputStream()
                        when {
                            rangeHeader == "bytes=0-0" -> {
                                rangeProbe502Count.incrementAndGet()
                                out.write(
                                    ("HTTP/1.1 502 Bad Gateway\r\n" +
                                        "Content-Length: 0\r\n" +
                                        "Connection: close\r\n\r\n").toByteArray(Charsets.US_ASCII)
                                )
                            }
                            getAttempts.incrementAndGet() == 1 -> {
                                out.write(
                                    ("HTTP/1.1 502 Bad Gateway\r\n" +
                                        "Content-Length: 0\r\n" +
                                        "Connection: close\r\n\r\n").toByteArray(Charsets.US_ASCII)
                                )
                            }
                            else -> {
                                out.write(
                                    ("HTTP/1.1 200 OK\r\n" +
                                        "Content-Type: video/mp4\r\n" +
                                        "Content-Length: ${payload.size}\r\n" +
                                        "Connection: close\r\n\r\n").toByteArray(Charsets.US_ASCII)
                                )
                                out.write(payload)
                            }
                        }
                        out.flush()
                    }
                }
            }
        }

        val manager = BrowserDownloadManager(context, repository)
        val fileName = "psyren_502_recovery.mp4"
        val dir = BrowserDownloadManager.getDownloadsDirectory(context)
        try {
            val queued = manager.enqueueWebDownload(
                url = "http://127.0.0.1:$port/$fileName",
                userAgent = "TestBrowser/1.0",
                contentDisposition = null,
                mimeType = "video/mp4",
                contentLength = payload.size.toLong(),
                referer = "https://animetoonhindi.com/cdn/lipt/ep1",
                overrideFileName = fileName
            )
            val completed = withTimeout(12_000L) {
                repository.allDownloads.first { list ->
                    val item = list.firstOrNull { it.id == queued.id }
                    item?.status == DownloadStatus.COMPLETED || item?.status == DownloadStatus.FAILED
                }.first { it.id == queued.id }
            }
            assertEquals("Expected COMPLETED after 502 recovery, got ${completed.errorReason}", DownloadStatus.COMPLETED, completed.status)
            assertTrue(payload.contentEquals(readDownloadedBytes(completed)))
            assertEquals("Range probe must stop after first 502", 1, rangeProbe502Count.get())
            assertTrue("Plain GET should retry after 502", getAttempts.get() >= 2)
            cleanupDownloadedItem(completed)
        } finally {
            running.set(false)
            manager.release()
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000L) }
            File(dir, fileName).delete()
            File(dir, "$fileName.part").delete()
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

    @Test
    fun `cross-host redirect keeps Referer on redirector and strips on CDN when configured`() {
        val redirectorHost = "127.0.0.1"
        val cdnHost = "localhost"
        val redirectorSawReferer = java.util.concurrent.atomic.AtomicReference<String?>(null)
        val cdnSawReferer = java.util.concurrent.atomic.AtomicReference<String?>("UNSET")
        val cdnSawSecFetchSite = java.util.concurrent.atomic.AtomicReference<String?>(null)
        val cdnServer = ServerSocket(0, 4)
        val cdnPort = cdnServer.localPort
        val redirectorServer = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        val redirectorPort = redirectorServer.localPort
        val cdnThread = thread(isDaemon = true) {
            runCatching {
                cdnServer.accept().use { sock ->
                    val reader = sock.getInputStream().bufferedReader()
                    reader.readLine()
                    var ref: String? = null
                    var sfs: String? = null
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        if (line.startsWith("Referer:", ignoreCase = true)) {
                            ref = line.substringAfter(':').trim()
                        } else if (line.startsWith("Sec-Fetch-Site:", ignoreCase = true)) {
                            sfs = line.substringAfter(':').trim()
                        }
                    }
                    cdnSawReferer.set(ref)
                    cdnSawSecFetchSite.set(sfs)
                    val out = sock.getOutputStream()
                    if (ref != null) {
                        out.write("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                    } else {
                        val body = "MP4OK".toByteArray()
                        out.write("HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        out.write(body)
                    }
                    out.flush()
                }
            }
        }
        val redirectorThread = thread(isDaemon = true) {
            runCatching {
                redirectorServer.accept().use { sock ->
                    val reader = sock.getInputStream().bufferedReader()
                    reader.readLine()
                    var ref: String? = null
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        if (line.startsWith("Referer:", ignoreCase = true)) {
                            ref = line.substringAfter(':').trim()
                        }
                    }
                    redirectorSawReferer.set(ref)
                    val out = sock.getOutputStream()
                    if (ref == null) {
                        out.write("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                    } else {
                        val location = "http://$cdnHost:$cdnPort/video.mp4"
                        out.write(
                            ("HTTP/1.1 302 Found\r\nLocation: $location\r\nContent-Length: 0\r\nConnection: close\r\n\r\n")
                                .toByteArray()
                        )
                    }
                    out.flush()
                }
            }
        }
        try {
            val profiles = BrowserDownloadManager.buildDownloadHeaderFallbackOrder(
                referer = "https://toono.app/episode/sample-1x1/",
                hasCookies = true
            )
            assertTrue(
                profiles.any {
                    it.includeReferer &&
                        it.crossHostRedirectRefererMode == com.example.downloads.CrossHostRedirectRefererMode.STRIP
                }
            )
            val req = BrowserDownloadManager.buildDownloadHttpRequest(
                url = "http://$redirectorHost:$redirectorPort/?trdownload=0&trid=51712&t=ser",
                userAgent = "TestUA",
                referer = "https://toono.app/episode/sample-1x1/",
                cookies = null,
                headerProfile = BrowserDownloadManager.Companion.DownloadHeaderProfile(
                    includeReferer = true,
                    includeOrigin = false,
                    includeCookies = false,
                    useBrowserNavigationHeaders = true,
                    crossHostRedirectRefererMode = com.example.downloads.CrossHostRedirectRefererMode.STRIP
                )
            )
            val client = okhttp3.OkHttpClient.Builder()
                .addNetworkInterceptor(com.example.downloads.DownloadHttpCompat.redirectCookieInterceptor)
                .build()
            client.newCall(req).execute().use { resp ->
                assertEquals(200, resp.code)
                assertEquals("MP4OK", resp.body?.string())
            }
            assertEquals("https://toono.app/episode/sample-1x1/", redirectorSawReferer.get())
            org.junit.Assert.assertNull(cdnSawReferer.get())
            assertEquals("none", cdnSawSecFetchSite.get())
        } finally {
            runCatching { redirectorServer.close() }
            runCatching { cdnServer.close() }
            runCatching { redirectorThread.join(1000L) }
            runCatching { cdnThread.join(1000L) }
        }
    }

    @Test
    fun `retryAllFailed retries only FAILED downloads and keeps PAUSED downloads paused`() = runBlocking {
        val payload = "RetryFailedPayload".repeat(32).toByteArray(Charsets.UTF_8)
        val serverSocket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val running = java.util.concurrent.atomic.AtomicBoolean(true)
        val pausedHit = java.util.concurrent.atomic.AtomicBoolean(false)
        val serverThread = thread(isDaemon = true) {
            while (running.get()) {
                val client = try {
                    serverSocket.accept()
                } catch (_: Exception) {
                    break
                }
                thread(isDaemon = true) {
                    client.use { socket ->
                        socket.soTimeout = 3000
                        val reader = socket.getInputStream().bufferedReader(Charsets.US_ASCII)
                        val requestLine = reader.readLine() ?: return@use
                        val path = requestLine.substringAfter(' ').substringBefore(' ')
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        if (path.contains("paused_item")) {
                            pausedHit.set(true)
                        }
                        val out = socket.getOutputStream()
                        out.write(
                            ("HTTP/1.1 200 OK\r\n" +
                                "Content-Type: application/octet-stream\r\n" +
                                "Content-Length: ${payload.size}\r\n" +
                                "Connection: close\r\n\r\n").toByteArray(Charsets.US_ASCII)
                        )
                        out.write(payload)
                        out.flush()
                    }
                }
            }
        }

        val failedItem = DownloadItem(
            id = "failed-only-test",
            fileName = "failed_item.bin",
            url = "http://127.0.0.1:$port/failed_item.bin",
            totalBytes = payload.size.toLong(),
            downloadedBytes = 0L,
            isDownloading = false,
            status = DownloadStatus.FAILED,
            errorReason = "HTTP 503"
        )
        val pausedItem = DownloadItem(
            id = "paused-keep-test",
            fileName = "paused_item.bin",
            url = "http://127.0.0.1:$port/paused_item.bin",
            totalBytes = payload.size.toLong(),
            downloadedBytes = 10L,
            isDownloading = false,
            status = DownloadStatus.PAUSED
        )
        repository.upsert(failedItem)
        repository.upsert(pausedItem)

        val manager = BrowserDownloadManager(context, repository)
        val dir = BrowserDownloadManager.getDownloadsDirectory(context)
        try {
            manager.retryAllFailed()
            val retried = withTimeout(10_000L) {
                repository.allDownloads.first { list ->
                    list.firstOrNull { it.id == failedItem.id }?.status == DownloadStatus.COMPLETED
                }.first { it.id == failedItem.id }
            }
            assertEquals(DownloadStatus.COMPLETED, retried.status)
            val stillPaused = repository.getById(pausedItem.id)
            assertEquals(DownloadStatus.PAUSED, stillPaused?.status)
            assertFalse("Paused item must not be requested by retryAllFailed()", pausedHit.get())
            cleanupDownloadedItem(retried)
        } finally {
            running.set(false)
            manager.release()
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000L) }
            File(dir, failedItem.fileName).delete()
            File(dir, "${failedItem.fileName}.part").delete()
            File(dir, pausedItem.fileName).delete()
            File(dir, "${pausedItem.fileName}.part").delete()
        }
    }

    @Test
    fun `redirect state preserves Domain cookies and updates Sec-Fetch-Site on cross-host redirect`() {
        val state = com.example.downloads.DownloadRedirectState(
            initialHost = "a.example.com",
            includeCookies = false,
            crossHostRedirectRefererMode = com.example.downloads.CrossHostRedirectRefererMode.KEEP,
            cookieLookup = { url -> if (url.contains("cdn.other.com")) "cdn_tok=xyz" else null },
            allowRedirectCookies = true
        )
        state.recordSetCookies("a.example.com", listOf("sess=123; Domain=.example.com; Path=/"))
        // Subdomain shares Domain=.example.com cookie even when initial URL had no cookies
        assertEquals("sess=123", state.cookieHeaderFor("https://b.example.com/file", "b.example.com"))
        // Redirected third-party host receives its own CookieManager cookie without leaking a.example.com cookie
        assertEquals("cdn_tok=xyz", state.cookieHeaderFor("https://cdn.other.com/file", "cdn.other.com"))

        // Explicit cookie drop disables redirect cookies completely
        val droppedState = com.example.downloads.DownloadRedirectState(
            initialHost = "a.example.com",
            includeCookies = false,
            cookieLookup = { "cdn_tok=xyz" },
            allowRedirectCookies = false
        )
        droppedState.recordSetCookies("a.example.com", listOf("sess=123; Domain=.example.com"))
        assertEquals(null, droppedState.cookieHeaderFor("https://cdn.other.com/file", "cdn.other.com"))

        // Verify cross-host KEEP redirect updates Sec-Fetch-Site from same-origin to cross-site
        val cdnSawFetchSite = java.util.concurrent.atomic.AtomicReference<String?>()
        val cdnServer = ServerSocket(0, 4, InetAddress.getByName("localhost"))
        val cdnPort = cdnServer.localPort
        val redirectServer = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        val redirectPort = redirectServer.localPort
        val cdnThread = thread(isDaemon = true) {
            runCatching {
                cdnServer.accept().use { s ->
                    val r = s.getInputStream().bufferedReader(Charsets.US_ASCII)
                    r.readLine()
                    while (true) {
                        val line = r.readLine() ?: break
                        if (line.isEmpty()) break
                        if (line.startsWith("Sec-Fetch-Site:", ignoreCase = true)) {
                            cdnSawFetchSite.set(line.substringAfter(':').trim())
                        }
                    }
                    val out = s.getOutputStream()
                    val body = "OK".toByteArray(Charsets.UTF_8)
                    out.write(
                        ("HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n")
                            .toByteArray(Charsets.US_ASCII)
                    )
                    out.write(body)
                    out.flush()
                }
            }
        }
        val redirectThread = thread(isDaemon = true) {
            runCatching {
                redirectServer.accept().use { s ->
                    val r = s.getInputStream().bufferedReader(Charsets.US_ASCII)
                    r.readLine()
                    while (true) {
                        val line = r.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val out = s.getOutputStream()
                    out.write(
                        ("HTTP/1.1 302 Found\r\nLocation: http://localhost:$cdnPort/file\r\nContent-Length: 0\r\nConnection: close\r\n\r\n")
                            .toByteArray(Charsets.US_ASCII)
                    )
                    out.flush()
                }
            }
        }
        try {
            val req = BrowserDownloadManager.buildDownloadHttpRequest(
                url = "http://127.0.0.1:$redirectPort/dl",
                userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/131.0.0.0 Safari/537.36",
                referer = "http://127.0.0.1:$redirectPort/page",
                cookies = null,
                headerProfile = BrowserDownloadManager.Companion.DownloadHeaderProfile(
                    includeReferer = true,
                    includeOrigin = false,
                    includeCookies = false,
                    useBrowserNavigationHeaders = true,
                    crossHostRedirectRefererMode = com.example.downloads.CrossHostRedirectRefererMode.KEEP
                )
            )
            // Desktop UA must emit desktop client hints rather than hardcoded Android/Mobile
            assertEquals("?0", req.header("Sec-CH-UA-Mobile"))
            assertEquals("\"Windows\"", req.header("Sec-CH-UA-Platform"))
            assertEquals("same-origin", req.header("Sec-Fetch-Site"))

            val client = okhttp3.OkHttpClient.Builder()
                .addNetworkInterceptor(com.example.downloads.DownloadHttpCompat.redirectCookieInterceptor)
                .build()
            client.newCall(req).execute().use { resp ->
                assertEquals(200, resp.code)
                assertEquals("OK", resp.body?.string())
            }
            assertEquals("cross-site", cdnSawFetchSite.get())
        } finally {
            runCatching { redirectServer.close() }
            runCatching { cdnServer.close() }
            runCatching { redirectThread.join(1000L) }
            runCatching { cdnThread.join(1000L) }
        }
    }

    @Test
    fun `Connection close header is emitted only for HTTP 1_1 fresh connection retries`() {
        val h2Req = BrowserDownloadManager.buildDownloadHttpRequest(
            url = "https://cdn.example.com/file.mp4",
            userAgent = "TestUA",
            referer = null,
            cookies = null,
            headerProfile = BrowserDownloadManager.Companion.DownloadHeaderProfile(
                forceHttp1 = false,
                forceNewConnection = true
            )
        )
        assertEquals(null, h2Req.header("Connection"))

        val h1FreshReq = BrowserDownloadManager.buildDownloadHttpRequest(
            url = "https://cdn.example.com/file.mp4",
            userAgent = "TestUA",
            referer = null,
            cookies = null,
            headerProfile = BrowserDownloadManager.Companion.DownloadHeaderProfile(
                forceHttp1 = true,
                forceNewConnection = true
            )
        )
        assertEquals("close", h1FreshReq.header("Connection"))
    }

    @Test
    fun `deriveSecFetchSite distinguishes same-origin, same-site subdomains, cross-site, and none`() {
        val compat = com.example.downloads.DownloadHttpCompat
        assertEquals("none", compat.deriveSecFetchSite("https://cdn.example.com/v.mp4", null))
        assertEquals("none", compat.deriveSecFetchSite("https://cdn.example.com/v.mp4", ""))
        assertEquals("same-origin", compat.deriveSecFetchSite("https://site.example/dl/1", "https://site.example/watch/1"))
        assertEquals("same-site", compat.deriveSecFetchSite("https://dl1.stream-site.com/file.mp4", "https://stream-site.com/watch/1"))
        assertEquals("same-site", compat.deriveSecFetchSite("https://edge.video.co.uk/file.mp4", "https://www.video.co.uk/ep/2"))
        assertEquals("cross-site", compat.deriveSecFetchSite("https://other.co.uk/file.mp4", "https://www.video.co.uk/ep/2"))
        assertEquals("cross-site", compat.deriveSecFetchSite("https://cdn.other.net/file.mp4", "https://stream-site.com/watch/1"))
        assertEquals("cross-site", compat.deriveSecFetchSite("http://127.0.0.1:8080/a", "http://127.0.0.2:8080/b"))
    }

    @Test
    fun `video fetch fallback profile emits media Sec-Fetch headers and same-site Sec-Fetch-Site`() {
        val url = "https://dl.stream-site.com/video/ep1.mp4"
        val referer = "https://stream-site.com/watch/ep1"
        val order = BrowserDownloadManager.buildDownloadHeaderFallbackOrder(referer = referer, hasCookies = true)
        val videoProfile = order.firstOrNull { it.useVideoFetchHeaders && it.includeReferer }
        assertNotNull("Expected video fetch fallback profile", videoProfile)
        assertTrue(
            "Expected HTTP/1.1 video fetch fallback",
            order.any { it.useVideoFetchHeaders && it.forceHttp1 }
        )
        val req = BrowserDownloadManager.buildDownloadHttpRequest(
            url = url,
            userAgent = "Mozilla/5.0 (Linux; Android 15) Chrome/131.0.0.0 Mobile Safari/537.36",
            referer = referer,
            cookies = "tok=abc",
            headerProfile = videoProfile!!
        )
        assertEquals("video", req.header("Sec-Fetch-Dest"))
        assertEquals("no-cors", req.header("Sec-Fetch-Mode"))
        assertEquals("same-site", req.header("Sec-Fetch-Site"))
        assertTrue(req.header("Accept").orEmpty().contains("video/"))
        assertEquals(null, req.header("Origin"))
    }

    @Test
    fun `probeContentLength does not follow 403 or 502 HEAD with a second Range request`() = runBlocking {
        for (status in listOf("403 Forbidden", "429 Too Many Requests", "502 Bad Gateway")) {
            val hitCount = java.util.concurrent.atomic.AtomicInteger(0)
            val server = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
            val port = server.localPort
            val running = java.util.concurrent.atomic.AtomicBoolean(true)
            val thread = thread(isDaemon = true) {
                while (running.get()) {
                    val sock = try {
                        server.accept()
                    } catch (_: Exception) {
                        break
                    }
                    sock.use { s ->
                        val r = s.getInputStream().bufferedReader(Charsets.US_ASCII)
                        r.readLine() ?: return@use
                        while (true) {
                            val line = r.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        hitCount.incrementAndGet()
                        val out = s.getOutputStream()
                        out.write("HTTP/1.1 $status\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
                        out.flush()
                    }
                }
            }
            val manager = BrowserDownloadManager(context, repository)
            try {
                val (len, cd) = manager.probeContentLength(
                    url = "http://127.0.0.1:$port/direct.mp4",
                    userAgent = "TestUA",
                    referer = "https://stream-site.com/watch"
                )
                assertEquals(-1L, len)
                assertEquals(null, cd)
                assertEquals("HEAD $status must not trigger a second Range GET", 1, hitCount.get())
            } finally {
                running.set(false)
                manager.release()
                runCatching { server.close() }
                runCatching { thread.join(1000L) }
            }
        }
    }

    @Test
    fun `http1FreshClientFor uses isolated HTTP 1_1 pool`() {
        val base = okhttp3.OkHttpClient.Builder().build()
        val pooledH1 = com.example.downloads.DownloadHttpCompat.http1ClientFor(base)
        val freshH1 = com.example.downloads.DownloadHttpCompat.http1FreshClientFor(base)
        assertEquals(listOf(okhttp3.Protocol.HTTP_1_1), pooledH1.protocols)
        assertEquals(listOf(okhttp3.Protocol.HTTP_1_1), freshH1.protocols)
        assertTrue(pooledH1.connectionPool !== base.connectionPool)
        assertTrue(freshH1.connectionPool !== pooledH1.connectionPool)
        assertTrue(freshH1.connectionPool !== base.connectionPool)
    }
}


