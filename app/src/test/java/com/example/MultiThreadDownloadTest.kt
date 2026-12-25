package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.BackupRestoreManager
import com.example.data.BrowserPreferencesStore
import com.example.data.downloads.DownloadRepository
import com.example.data.history.BrowsonDatabase
import com.example.downloads.BrowserDownloadManager
import com.example.model.DownloadStatus
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.SettingsMenuPage
import com.example.ui.SettingsScreen
import com.example.ui.theme.BrowsonTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MultiThreadDownloadTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var context: Context
    private lateinit var database: BrowsonDatabase
    private lateinit var repository: DownloadRepository

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        ensureTestNetworkConnected(context)
        BrowserPreferencesStore.init(context)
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
    fun `smart multi-thread splits range-capable file across 4 threads and reassembles exact payload`(): Unit = runBlocking {
        val totalSize = 128 * 1024
        val payload = ByteArray(totalSize) { idx -> ((idx * 31 + (idx ushr 8)) and 0xFF).toByte() }
        val serverSocket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val seenRanges = Collections.synchronizedList(mutableListOf<String>())
        val requestCount = AtomicInteger(0)

        val acceptThread = thread(start = true) {
            while (!serverSocket.isClosed) {
                val sock = runCatching { serverSocket.accept() }.getOrNull() ?: break
                thread(start = true) {
                    runCatching {
                        sock.use { client ->
                            val reader = client.getInputStream().bufferedReader()
                            var rangeHeader: String? = null
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (line.isEmpty()) break
                                if (line.startsWith("Range:", ignoreCase = true)) {
                                    rangeHeader = line.substringAfter(':').trim()
                                }
                            }
                            requestCount.incrementAndGet()
                            rangeHeader?.let { seenRanges.add(it) }

                            val out = client.getOutputStream()
                            val spec = rangeHeader?.removePrefix("bytes=")?.trim()
                            val start = spec?.substringBefore('-')?.toIntOrNull()
                            val endRaw = spec?.substringAfter('-', "")?.trim()
                            val end = if (!endRaw.isNullOrEmpty()) endRaw.toIntOrNull() else null

                            if (start != null && start in 0 until totalSize) {
                                val resolvedEnd = (end ?: (totalSize - 1)).coerceAtMost(totalSize - 1)
                                val sliceLen = resolvedEnd - start + 1
                                val header = (
                                    "HTTP/1.1 206 Partial Content\r\n" +
                                        "Accept-Ranges: bytes\r\n" +
                                        "Content-Type: application/octet-stream\r\n" +
                                        "Content-Range: bytes $start-$resolvedEnd/$totalSize\r\n" +
                                        "Content-Length: $sliceLen\r\n" +
                                        "Connection: close\r\n\r\n"
                                    ).toByteArray(Charsets.US_ASCII)
                                out.write(header)
                                out.write(payload, start, sliceLen)
                            } else {
                                val header = (
                                    "HTTP/1.1 200 OK\r\n" +
                                        "Accept-Ranges: bytes\r\n" +
                                        "Content-Type: application/octet-stream\r\n" +
                                        "Content-Length: $totalSize\r\n" +
                                        "Connection: close\r\n\r\n"
                                    ).toByteArray(Charsets.US_ASCII)
                                out.write(header)
                                out.write(payload)
                            }
                            out.flush()
                        }
                    }
                }
            }
        }

        val manager = BrowserDownloadManager(context, repository)
        val fileName = "multi_4_threads_test.bin"
        try {
            manager.multiThreadEnabled = true
            manager.setMultiThreadCount(4)

            val item = manager.enqueueWebDownload(
                url = "http://127.0.0.1:$port/$fileName",
                mimeType = "application/octet-stream",
                contentLength = totalSize.toLong(),
                overrideFileName = fileName
            )

            val completed = withTimeout(10_000L) {
                repository.allDownloads.first { list ->
                    list.firstOrNull { it.id == item.id }?.status == DownloadStatus.COMPLETED
                }.first { it.id == item.id }
            }

            assertEquals(totalSize.toLong(), completed.downloadedBytes)
            assertEquals(totalSize.toLong(), completed.totalBytes)
            // Probe bytes=0-0 + 4 segment ranges (bytes=1-..., bytes=32768-..., etc.)
            assertTrue("Expected probe + 4 segment requests, got ${seenRanges.size}: $seenRanges", seenRanges.size == 5)
            assertEquals("bytes=0-0", seenRanges.first())

            val savedBytes = readDownloadedBytes(completed)
            assertNotNull("Output bytes should be readable from MediaStore or file", savedBytes)
            assertArrayEquals(payload, savedBytes)

            // Verify temp metadata & segment files are cleaned up
            val dir = BrowserDownloadManager.getDownloadsDirectory(context)
            assertFalse(File(dir, "${completed.fileName}.mt").exists())
            assertFalse(File(dir, "${completed.fileName}.part.seg0").exists())
            cleanupDownloadedItem(completed)
        } finally {
            manager.release()
            runCatching { serverSocket.close() }
            runCatching { acceptThread.join(1000L) }
            val dir = BrowserDownloadManager.getDownloadsDirectory(context)
            File(dir, fileName).delete()
            File(dir, "$fileName.part").delete()
            File(dir, "$fileName.mt").delete()
            dir.listFiles { f -> f.name.startsWith("$fileName.part.seg") }?.forEach { it.delete() }
        }
    }

    @Test
    fun `smart multi-thread falls back seamlessly to single stream when server returns 200 OK`(): Unit = runBlocking {
        val totalSize = 96 * 1024
        val payload = ByteArray(totalSize) { idx -> ((idx * 17) and 0xFF).toByte() }
        val serverSocket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val requestCount = AtomicInteger(0)

        val acceptThread = thread(start = true) {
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
                            requestCount.incrementAndGet()
                            val out = client.getOutputStream()
                            val header = (
                                "HTTP/1.1 200 OK\r\n" +
                                    "Content-Type: application/octet-stream\r\n" +
                                    "Content-Length: $totalSize\r\n" +
                                    "Connection: close\r\n\r\n"
                                ).toByteArray(Charsets.US_ASCII)
                            out.write(header)
                            out.write(payload)
                            out.flush()
                        }
                    }
                }
            }
        }

        val manager = BrowserDownloadManager(context, repository)
        val fileName = "fallback_200_ok.bin"
        try {
            manager.multiThreadEnabled = true
            manager.setMultiThreadCount(4)

            val item = manager.enqueueWebDownload(
                url = "http://127.0.0.1:$port/$fileName",
                mimeType = "application/octet-stream",
                contentLength = totalSize.toLong(),
                overrideFileName = fileName
            )

            val completed = withTimeout(10_000L) {
                repository.allDownloads.first { list ->
                    list.firstOrNull { it.id == item.id }?.status == DownloadStatus.COMPLETED
                }.first { it.id == item.id }
            }

            assertEquals(1, requestCount.get())
            assertEquals(totalSize.toLong(), completed.downloadedBytes)
            val savedBytes = readDownloadedBytes(completed)
            assertNotNull("Fallback bytes should be readable from MediaStore or file", savedBytes)
            assertArrayEquals(payload, savedBytes)
            cleanupDownloadedItem(completed)
        } finally {
            manager.release()
            runCatching { serverSocket.close() }
            runCatching { acceptThread.join(1000L) }
            val dir = BrowserDownloadManager.getDownloadsDirectory(context)
            File(dir, fileName).delete()
            File(dir, "$fileName.part").delete()
        }
    }

    @Test
    fun `disabled multi-thread downloads with single HTTP connection even when server supports Range`(): Unit = runBlocking {
        val totalSize = 96 * 1024
        val payload = ByteArray(totalSize) { idx -> (idx % 251).toByte() }
        val serverSocket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val requestCount = AtomicInteger(0)
        val sawRangeHeader = AtomicInteger(0)

        val acceptThread = thread(start = true) {
            while (!serverSocket.isClosed) {
                val sock = runCatching { serverSocket.accept() }.getOrNull() ?: break
                thread(start = true) {
                    runCatching {
                        sock.use { client ->
                            val reader = client.getInputStream().bufferedReader()
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (line.isEmpty()) break
                                if (line.startsWith("Range:", ignoreCase = true)) {
                                    sawRangeHeader.incrementAndGet()
                                }
                            }
                            requestCount.incrementAndGet()
                            val out = client.getOutputStream()
                            val header = (
                                "HTTP/1.1 200 OK\r\n" +
                                    "Accept-Ranges: bytes\r\n" +
                                    "Content-Type: application/octet-stream\r\n" +
                                    "Content-Length: $totalSize\r\n" +
                                    "Connection: close\r\n\r\n"
                                ).toByteArray(Charsets.US_ASCII)
                            out.write(header)
                            out.write(payload)
                            out.flush()
                        }
                    }
                }
            }
        }

        val manager = BrowserDownloadManager(context, repository)
        val fileName = "disabled_multi_thread.bin"
        try {
            manager.multiThreadEnabled = false
            manager.setMultiThreadCount(4)

            val item = manager.enqueueWebDownload(
                url = "http://127.0.0.1:$port/$fileName",
                mimeType = "application/octet-stream",
                contentLength = totalSize.toLong(),
                overrideFileName = fileName
            )

            val completed = withTimeout(10_000L) {
                repository.allDownloads.first { list ->
                    list.firstOrNull { it.id == item.id }?.status == DownloadStatus.COMPLETED
                }.first { it.id == item.id }
            }

            assertEquals(1, requestCount.get())
            assertEquals(0, sawRangeHeader.get())
            assertEquals(totalSize.toLong(), completed.downloadedBytes)
        } finally {
            manager.release()
            runCatching { serverSocket.close() }
            runCatching { acceptThread.join(1000L) }
            val dir = BrowserDownloadManager.getDownloadsDirectory(context)
            File(dir, fileName).delete()
            File(dir, "$fileName.part").delete()
        }
    }

    @Test
    fun `multi-thread download settings persist in ViewModel, PreferencesStore, and BackupRestoreManager`() {
        val viewModel = BrowserViewModel()
        viewModel.setMultiThreadEnabled(false)
        viewModel.setMultiThreadCount(2)

        assertFalse(viewModel.uiState.value.multiThreadEnabled)
        assertEquals(2, viewModel.uiState.value.multiThreadCount)

        // Clamps out-of-range thread counts to 1..4
        viewModel.setMultiThreadCount(99)
        assertEquals(4, viewModel.uiState.value.multiThreadCount)
        viewModel.setMultiThreadCount(0)
        assertEquals(1, viewModel.uiState.value.multiThreadCount)

        BrowserPreferencesStore.saveSettings(viewModel.uiState.value, sync = true)
        val restored = BrowserPreferencesStore.applyToState(BrowserUiState())
        assertFalse(restored.multiThreadEnabled)
        assertEquals(1, restored.multiThreadCount)

        val backupJson = BackupRestoreManager.exportBackupJson(viewModel.uiState.value.copy(multiThreadEnabled = true, multiThreadCount = 3))
        val parsed = BackupRestoreManager.parseBackupJson(backupJson).getOrThrow()
        assertTrue(parsed.multiThreadEnabled)
        assertEquals(3, parsed.multiThreadCount)

        viewModel.resetAllSettings()
        assertEquals(BrowserDownloadManager.DEFAULT_MULTI_THREAD_ENABLED, viewModel.uiState.value.multiThreadEnabled)
        assertEquals(BrowserDownloadManager.DEFAULT_MULTI_THREAD_COUNT, viewModel.uiState.value.multiThreadCount)
    }

    @Test
    fun `Multi Thread menu in Download Settings renders toggle and 1 to 4 dot bar`() {
        var latestEnabled = true
        var latestThreads = 3

        composeRule.setContent {
            BrowsonTheme {
                SettingsScreen(
                    uiState = BrowserUiState(
                        multiThreadEnabled = true,
                        multiThreadCount = 3
                    ),
                    initialSubPage = SettingsMenuPage.DOWNLOAD_MANAGER,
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
                    onToggleMultiThreadDownloads = { latestEnabled = it },
                    onMultiThreadCountChange = { latestThreads = it }
                )
            }
        }

        composeRule.waitForIdle()
        val listNode = composeRule.onNodeWithTag("settings_subpage_list")
        listNode.performScrollToNode(hasTestTag("toggle_multi_thread_downloads"))
        composeRule.onNodeWithTag("toggle_multi_thread_downloads").assertIsDisplayed()
        listNode.performScrollToNode(hasTestTag("multi_thread_slider"))
        composeRule.onNodeWithTag("multi_thread_slider").assertIsDisplayed()
        composeRule.onNodeWithTag("multi_thread_count_badge").assertTextContains("3 threads")
        (1..4).forEach { step ->
            listNode.performScrollToNode(hasTestTag("multi_thread_dot_$step"))
            composeRule.onNodeWithTag("multi_thread_dot_$step").assertIsDisplayed()
        }

        listNode.performScrollToNode(hasTestTag("multi_thread_dot_2"))
        composeRule.onNodeWithTag("multi_thread_dot_2").performClick()
        assertEquals(2, latestThreads)

        listNode.performScrollToNode(hasTestTag("multi_thread_dot_4"))
        composeRule.onNodeWithTag("multi_thread_dot_4").performClick()
        assertEquals(4, latestThreads)

        listNode.performScrollToNode(hasTestTag("toggle_multi_thread_downloads"))
        composeRule.onNodeWithTag("toggle_multi_thread_downloads").performClick()
        assertFalse(latestEnabled)
    }

    @Test
    fun `smart multi-thread retries transient 503 on a single segment without losing other segments`(): Unit = runBlocking {
        val totalSize = 128 * 1024
        val payload = ByteArray(totalSize) { idx -> ((idx * 19 + 7) and 0xFF).toByte() }
        val serverSocket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val seg2Failures = AtomicInteger(0)

        val acceptThread = thread(start = true) {
            while (!serverSocket.isClosed) {
                val sock = runCatching { serverSocket.accept() }.getOrNull() ?: break
                thread(start = true) {
                    runCatching {
                        sock.use { client ->
                            val reader = client.getInputStream().bufferedReader()
                            var rangeHeader: String? = null
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (line.isEmpty()) break
                                if (line.startsWith("Range:", ignoreCase = true)) {
                                    rangeHeader = line.substringAfter(':').trim()
                                }
                            }
                            val out = client.getOutputStream()
                            val spec = rangeHeader?.removePrefix("bytes=")?.trim()
                            val start = spec?.substringBefore('-')?.toIntOrNull()
                            val endRaw = spec?.substringAfter('-', "")?.trim()
                            val end = if (!endRaw.isNullOrEmpty()) endRaw.toIntOrNull() else null

                            // Inject a single transient 503 on the second segment
                            if (start == 32768 && seg2Failures.incrementAndGet() == 1) {
                                val resp = (
                                    "HTTP/1.1 503 Service Unavailable\r\n" +
                                        "Retry-After: 0\r\n" +
                                        "Content-Length: 0\r\n" +
                                        "Connection: close\r\n\r\n"
                                    ).toByteArray(Charsets.US_ASCII)
                                out.write(resp)
                                out.flush()
                                return@use
                            }

                            if (start != null && start in 0 until totalSize) {
                                val resolvedEnd = (end ?: (totalSize - 1)).coerceAtMost(totalSize - 1)
                                val sliceLen = resolvedEnd - start + 1
                                val header = (
                                    "HTTP/1.1 206 Partial Content\r\n" +
                                        "Accept-Ranges: bytes\r\n" +
                                        "Content-Type: application/octet-stream\r\n" +
                                        "Content-Range: bytes $start-$resolvedEnd/$totalSize\r\n" +
                                        "Content-Length: $sliceLen\r\n" +
                                        "Connection: close\r\n\r\n"
                                    ).toByteArray(Charsets.US_ASCII)
                                out.write(header)
                                out.write(payload, start, sliceLen)
                            } else {
                                val header = (
                                    "HTTP/1.1 200 OK\r\n" +
                                        "Content-Type: application/octet-stream\r\n" +
                                        "Content-Length: $totalSize\r\n" +
                                        "Connection: close\r\n\r\n"
                                    ).toByteArray(Charsets.US_ASCII)
                                out.write(header)
                                out.write(payload)
                            }
                            out.flush()
                        }
                    }
                }
            }
        }

        val manager = BrowserDownloadManager(context, repository)
        val fileName = "multi_retry_503_test.bin"
        try {
            manager.multiThreadEnabled = true
            manager.setMultiThreadCount(4)

            val item = manager.enqueueWebDownload(
                url = "http://127.0.0.1:$port/$fileName",
                mimeType = "application/octet-stream",
                contentLength = totalSize.toLong(),
                overrideFileName = fileName
            )

            val completed = withTimeout(10_000L) {
                repository.allDownloads.first { list ->
                    list.firstOrNull { it.id == item.id }?.status == DownloadStatus.COMPLETED
                }.first { it.id == item.id }
            }

            assertTrue("Expected segment 2 to hit injected 503 once and retry", seg2Failures.get() >= 2)
            assertEquals(totalSize.toLong(), completed.downloadedBytes)
            val savedBytes = readDownloadedBytes(completed)
            assertNotNull(savedBytes)
            assertArrayEquals(payload, savedBytes)
            cleanupDownloadedItem(completed)
        } finally {
            manager.release()
            runCatching { serverSocket.close() }
            runCatching { acceptThread.join(1000L) }
            val dir = BrowserDownloadManager.getDownloadsDirectory(context)
            File(dir, fileName).delete()
            File(dir, "$fileName.part").delete()
            File(dir, "$fileName.mt").delete()
        }
    }

    @Test
    fun `smart multi-thread falls back safely when segment Content-Range start mismatches request`(): Unit = runBlocking {
        val totalSize = 128 * 1024
        val payload = ByteArray(totalSize) { idx -> ((idx * 23 + 3) and 0xFF).toByte() }
        val serverSocket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort

        val acceptThread = thread(start = true) {
            while (!serverSocket.isClosed) {
                val sock = runCatching { serverSocket.accept() }.getOrNull() ?: break
                thread(start = true) {
                    runCatching {
                        sock.use { client ->
                            val reader = client.getInputStream().bufferedReader()
                            var rangeHeader: String? = null
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (line.isEmpty()) break
                                if (line.startsWith("Range:", ignoreCase = true)) {
                                    rangeHeader = line.substringAfter(':').trim()
                                }
                            }
                            val out = client.getOutputStream()
                            val spec = rangeHeader?.removePrefix("bytes=")?.trim()
                            val start = spec?.substringBefore('-')?.toIntOrNull()
                            val endRaw = spec?.substringAfter('-', "")?.trim()
                            val end = if (!endRaw.isNullOrEmpty()) endRaw.toIntOrNull() else null

                            if (start == 0 && end == 0) {
                                val header = (
                                    "HTTP/1.1 206 Partial Content\r\n" +
                                        "Accept-Ranges: bytes\r\n" +
                                        "Content-Type: application/octet-stream\r\n" +
                                        "Content-Range: bytes 0-0/$totalSize\r\n" +
                                        "Content-Length: 1\r\n" +
                                        "Connection: close\r\n\r\n"
                                    ).toByteArray(Charsets.US_ASCII)
                                out.write(header)
                                out.write(payload, 0, 1)
                            } else if (start != null && start > 1) {
                                // Buggy server returns bytes starting at 0 instead of requested start
                                val header = (
                                    "HTTP/1.1 206 Partial Content\r\n" +
                                        "Accept-Ranges: bytes\r\n" +
                                        "Content-Type: application/octet-stream\r\n" +
                                        "Content-Range: bytes 0-${totalSize - 1}/$totalSize\r\n" +
                                        "Content-Length: $totalSize\r\n" +
                                        "Connection: close\r\n\r\n"
                                    ).toByteArray(Charsets.US_ASCII)
                                out.write(header)
                                out.write(payload)
                            } else {
                                val header = (
                                    "HTTP/1.1 200 OK\r\n" +
                                        "Content-Type: application/octet-stream\r\n" +
                                        "Content-Length: $totalSize\r\n" +
                                        "Connection: close\r\n\r\n"
                                    ).toByteArray(Charsets.US_ASCII)
                                out.write(header)
                                out.write(payload)
                            }
                            out.flush()
                        }
                    }
                }
            }
        }

        val manager = BrowserDownloadManager(context, repository)
        val fileName = "multi_mismatch_range_test.bin"
        try {
            manager.multiThreadEnabled = true
            manager.setMultiThreadCount(4)

            val item = manager.enqueueWebDownload(
                url = "http://127.0.0.1:$port/$fileName",
                mimeType = "application/octet-stream",
                contentLength = totalSize.toLong(),
                overrideFileName = fileName
            )

            val completed = withTimeout(10_000L) {
                repository.allDownloads.first { list ->
                    list.firstOrNull { it.id == item.id }?.status == DownloadStatus.COMPLETED
                }.first { it.id == item.id }
            }

            assertEquals(totalSize.toLong(), completed.downloadedBytes)
            val savedBytes = readDownloadedBytes(completed)
            assertNotNull(savedBytes)
            assertArrayEquals(payload, savedBytes)
            cleanupDownloadedItem(completed)
        } finally {
            manager.release()
            runCatching { serverSocket.close() }
            runCatching { acceptThread.join(1000L) }
            val dir = BrowserDownloadManager.getDownloadsDirectory(context)
            File(dir, fileName).delete()
            File(dir, "$fileName.part").delete()
            File(dir, "$fileName.mt").delete()
        }
    }

    private fun readDownloadedBytes(item: com.example.model.DownloadItem): ByteArray? {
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

    private fun cleanupDownloadedItem(item: com.example.model.DownloadItem) {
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
