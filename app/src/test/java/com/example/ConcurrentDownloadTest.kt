package com.example

import android.content.Context
import android.os.Environment
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.BackupRestoreManager
import com.example.data.BrowserPreferencesStore
import com.example.data.downloads.DownloadRepository
import com.example.data.history.BrowsonDatabase
import com.example.downloads.BrowserDownloadManager
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.DownloadScreen
import com.example.ui.SettingsMenuPage
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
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
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ConcurrentDownloadTest {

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
    fun `formatStorageLocationDisplay returns concise internal and external paths without full system paths`() {
        val defaultPath = BrowserDownloadManager.formatStorageLocationDisplay(
            context = context,
            directoryType = Environment.DIRECTORY_DOWNLOADS,
            treeUri = null,
            locationLabel = "Downloads/Browson"
        )
        assertEquals("internal/download/browson", defaultPath)
        assertFalse(defaultPath.contains("/storage/"))

        val docsPath = BrowserDownloadManager.formatStorageLocationDisplay(
            context = context,
            directoryType = Environment.DIRECTORY_DOCUMENTS,
            treeUri = null,
            locationLabel = "Documents"
        )
        assertEquals("internal/documents", docsPath)

        val primarySafPath = BrowserDownloadManager.formatStorageLocationDisplay(
            context = context,
            directoryType = Environment.DIRECTORY_DOWNLOADS,
            treeUri = "content://com.android.externalstorage.documents/tree/primary%3ADownload",
            locationLabel = "Download"
        )
        assertEquals("internal/download", primarySafPath)

        val externalSdPath = BrowserDownloadManager.formatStorageLocationDisplay(
            context = context,
            directoryType = Environment.DIRECTORY_DOWNLOADS,
            treeUri = "content://com.android.externalstorage.documents/tree/1A2B-3C4D%3ABrowson",
            locationLabel = "Browson"
        )
        assertEquals("external/browson", externalSdPath)
    }

    @Test
    fun `concurrent download queue holds excess files in QUEUED state until running slots finish`(): Unit = runBlocking {
        val payload = ByteArray(4096) { (it % 199).toByte() }
        val serverSocket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val activeConnections = AtomicInteger(0)
        val peakActiveConnections = AtomicInteger(0)
        val releaseFirstBatch = CountDownLatch(1)
        val firstBatchReached = CountDownLatch(2)

        val acceptThread = thread(start = true) {
            var idx = 0
            while (!serverSocket.isClosed) {
                val sock = runCatching { serverSocket.accept() }.getOrNull() ?: break
                val reqNum = idx++
                thread(start = true) {
                    runCatching {
                        sock.use { client ->
                            val nowActive = activeConnections.incrementAndGet()
                            peakActiveConnections.updateAndGet { prev -> maxOf(prev, nowActive) }
                            try {
                                val reader = client.getInputStream().bufferedReader()
                                while (true) {
                                    val line = reader.readLine() ?: break
                                    if (line.isEmpty()) break
                                }
                                if (reqNum < 2) {
                                    firstBatchReached.countDown()
                                    releaseFirstBatch.await(5, TimeUnit.SECONDS)
                                }
                                val header = (
                                    "HTTP/1.1 200 OK\r\n" +
                                        "Content-Type: application/octet-stream\r\n" +
                                        "Content-Length: ${payload.size}\r\n" +
                                        "Connection: close\r\n\r\n"
                                    ).toByteArray(Charsets.US_ASCII)
                                val out = client.getOutputStream()
                                out.write(header)
                                out.write(payload)
                                out.flush()
                            } finally {
                                activeConnections.decrementAndGet()
                            }
                        }
                    }
                }
            }
        }

        val manager = BrowserDownloadManager(context, repository)
        val createdFiles = mutableListOf<String>()
        try {
            manager.setMaxConcurrentDownloads(2)

            val items = (1..4).map { n ->
                manager.enqueueWebDownload(
                    url = "http://127.0.0.1:$port/file-$n.bin",
                    mimeType = "application/octet-stream",
                    contentLength = payload.size.toLong(),
                    overrideFileName = "concurrent_$n.bin"
                ).also { createdFiles.add(it.fileName) }
            }

            assertTrue(firstBatchReached.await(5, TimeUnit.SECONDS))
            withTimeout(5_000L) {
                while (manager.activeExecutionCount() != 2 || manager.waitingQueueCount() != 2) {
                    kotlinx.coroutines.delay(15L)
                }
            }

            // Only 2 should be actively executing while the remaining 2 stay queued
            assertEquals(2, manager.activeExecutionCount())
            assertEquals(2, manager.waitingQueueCount())
            assertEquals(2, peakActiveConnections.get())

            val thirdSnapshot = repository.getById(items[2].id)!!
            val fourthSnapshot = repository.getById(items[3].id)!!
            assertEquals(DownloadStatus.QUEUED, thirdSnapshot.status)
            assertEquals(DownloadStatus.QUEUED, fourthSnapshot.status)

            // Release the first 2 downloads -> queued items auto-start and finish
            releaseFirstBatch.countDown()

            val allCompleted = withTimeout(10_000L) {
                repository.allDownloads.first { list ->
                    items.all { queued ->
                        list.firstOrNull { it.id == queued.id }?.status == DownloadStatus.COMPLETED
                    }
                }
            }
            assertEquals(4, allCompleted.count { it.status == DownloadStatus.COMPLETED })
            assertTrue("Expected max 2 concurrent HTTP calls, observed ${peakActiveConnections.get()}", peakActiveConnections.get() <= 2)
        } finally {
            manager.release()
            runCatching { serverSocket.close() }
            runCatching { acceptThread.join(1000L) }
            val dir = BrowserDownloadManager.getDownloadsDirectory(context)
            createdFiles.forEach { name ->
                File(dir, name).delete()
                File(dir, "$name.part").delete()
            }
        }
    }

    @Test
    fun `concurrent download dropdown in Download Settings lists all options and persists selection`() {
        val viewModel = BrowserViewModel()
        var selectedLimit: Int? = null

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    uiState = BrowserUiState(maxConcurrentDownloads = 3),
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
                    onRemoveToolbarTool = { false },
                    onAddToolbarTool = { false },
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
                    initialSubPage = SettingsMenuPage.DOWNLOAD_MANAGER,
                    onMaxConcurrentDownloadsChange = { selectedLimit = it }
                )
            }
        }
        composeRule.waitForIdle()

        val subpageList = composeRule.onNodeWithTag("settings_subpage_list")
        listOf(
            "download_menu_wifi",
            "download_menu_concurrent",
            "download_menu_location",
            "download_menu_multi_thread"
        ).forEach { menuTag ->
            subpageList.performScrollToNode(hasTestTag(menuTag))
            composeRule.onNodeWithTag(menuTag).assertIsDisplayed()
        }

        subpageList.performScrollToNode(hasTestTag("settings_download_location_text"))
        composeRule.onNodeWithTag("settings_download_location_text")
            .assertTextContains("internal/download/browson", substring = true)

        subpageList.performScrollToNode(hasTestTag("settings_concurrent_downloads_btn"))
        composeRule.onNodeWithTag("settings_concurrent_downloads_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_concurrent_downloads_btn").performClick()
        composeRule.waitForIdle()

        listOf("1", "2", "3", "4", "6", "8", "10", "unlimited").forEach { opt ->
            composeRule.onNodeWithTag("concurrent_download_option_$opt").assertIsDisplayed()
        }

        composeRule.onNodeWithTag("concurrent_download_option_unlimited").performClick()
        assertEquals(BrowserDownloadManager.UNLIMITED_CONCURRENT_DOWNLOADS, selectedLimit)

        viewModel.setMaxConcurrentDownloads(6)
        assertEquals(6, viewModel.uiState.value.maxConcurrentDownloads)
        val restored = BrowserPreferencesStore.applyToState(BrowserUiState())
        assertEquals(6, restored.maxConcurrentDownloads)

        val backupJson = BackupRestoreManager.exportBackupJson(viewModel.uiState.value)
        val parsed = BackupRestoreManager.parseBackupJson(backupJson).getOrThrow()
        assertEquals(6, parsed.maxConcurrentDownloads)

        viewModel.setMaxConcurrentDownloads(BrowserDownloadManager.UNLIMITED_CONCURRENT_DOWNLOADS)
        assertEquals(0, viewModel.uiState.value.maxConcurrentDownloads)
        assertEquals("Unlimited", BrowserDownloadManager.formatConcurrentDownloadsLabel(viewModel.uiState.value.maxConcurrentDownloads))

        viewModel.resetAllSettings()
        assertEquals(BrowserDownloadManager.DEFAULT_MAX_CONCURRENT_DOWNLOADS, viewModel.uiState.value.maxConcurrentDownloads)
    }

    @Test
    fun `startNowById immediately starts a queued download even when concurrency slots are full`(): Unit = runBlocking {
        val payload = ByteArray(2048) { (it % 173).toByte() }
        val serverSocket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val firstReached = CountDownLatch(1)
        val releaseFirst = CountDownLatch(1)

        val acceptThread = thread(start = true) {
            while (!serverSocket.isClosed) {
                val sock = runCatching { serverSocket.accept() }.getOrNull() ?: break
                thread(start = true) {
                    runCatching {
                        sock.use { client ->
                            val reader = client.getInputStream().bufferedReader()
                            var path = ""
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (path.isEmpty() && line.startsWith("GET ")) {
                                    path = line.substringAfter("GET ").substringBefore(" ")
                                }
                                if (line.isEmpty()) break
                            }
                            if (path.contains("first")) {
                                firstReached.countDown()
                                releaseFirst.await(5, TimeUnit.SECONDS)
                            }
                            val header = (
                                "HTTP/1.1 200 OK\r\n" +
                                    "Content-Type: application/octet-stream\r\n" +
                                    "Content-Length: ${payload.size}\r\n" +
                                    "Connection: close\r\n\r\n"
                                ).toByteArray(Charsets.US_ASCII)
                            val out = client.getOutputStream()
                            out.write(header)
                            out.write(payload)
                            out.flush()
                        }
                    }
                }
            }
        }

        val manager = BrowserDownloadManager(context, repository)
        val createdFiles = mutableListOf<String>()
        try {
            manager.setMaxConcurrentDownloads(1)

            val first = manager.enqueueWebDownload(
                url = "http://127.0.0.1:$port/first.bin",
                mimeType = "application/octet-stream",
                contentLength = payload.size.toLong(),
                overrideFileName = "first_blocking.bin"
            ).also { createdFiles.add(it.fileName) }
            val second = manager.enqueueWebDownload(
                url = "http://127.0.0.1:$port/second.bin",
                mimeType = "application/octet-stream",
                contentLength = payload.size.toLong(),
                overrideFileName = "second_queued.bin"
            ).also { createdFiles.add(it.fileName) }

            assertTrue(firstReached.await(5, TimeUnit.SECONDS))
            withTimeout(5_000L) {
                while (repository.getById(second.id)?.status != DownloadStatus.QUEUED) {
                    kotlinx.coroutines.delay(15L)
                }
            }
            assertEquals(DownloadStatus.QUEUED, repository.getById(second.id)!!.status)

            // Trigger Start Now while first download is still holding the single slot
            manager.startNowById(second.id)

            val secondDone = withTimeout(5_000L) {
                repository.allDownloads.first { list ->
                    list.firstOrNull { it.id == second.id }?.status == DownloadStatus.COMPLETED
                }.first { it.id == second.id }
            }
            assertEquals(DownloadStatus.COMPLETED, secondDone.status)

            releaseFirst.countDown()
            withTimeout(5_000L) {
                repository.allDownloads.first { list ->
                    list.firstOrNull { it.id == first.id }?.status == DownloadStatus.COMPLETED
                }
            }
        } finally {
            manager.release()
            runCatching { serverSocket.close() }
            runCatching { acceptThread.join(1000L) }
            val dir = BrowserDownloadManager.getDownloadsDirectory(context)
            createdFiles.forEach { name ->
                File(dir, name).delete()
                File(dir, "$name.part").delete()
            }
        }
    }

    @Test
    fun `download card 3-dot menu shows Start now only for queued items and triggers callback`() {
        val queuedItem = DownloadItem(
            id = "dl-queued-1",
            fileName = "queued.zip",
            url = "https://example.com/queued.zip",
            totalBytes = 10_000L,
            downloadedBytes = 0L,
            speedBytesPerSec = 0L,
            isDownloading = true,
            extension = "zip",
            status = DownloadStatus.QUEUED
        )
        val runningItem = DownloadItem(
            id = "dl-running-1",
            fileName = "running.mp4",
            url = "https://example.com/running.mp4",
            totalBytes = 10_000L,
            downloadedBytes = 3_000L,
            speedBytesPerSec = 500_000L,
            isDownloading = true,
            extension = "mp4",
            status = DownloadStatus.RUNNING
        )
        var startedId: String? = null

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                DownloadScreen(
                    downloadItems = listOf(queuedItem, runningItem),
                    onPauseOrResume = {},
                    onDeleteDownload = {},
                    onPauseAll = {},
                    onResumeAll = {},
                    onClearCompleted = {},
                    onOpenSettings = {},
                    onClose = {},
                    onStartNow = { startedId = it }
                )
            }
        }
        composeRule.waitForIdle()

        // Open queued item 3-dot menu and tap Start now (which dismisses the menu)
        composeRule.onNodeWithTag("download_item_menu_dl-queued-1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("download_start_now_dl-queued-1").assertIsDisplayed()
        composeRule.onNodeWithText("Start now").performClick()
        composeRule.waitForIdle()
        assertEquals("dl-queued-1", startedId)

        // Running item 3-dot menu should NOT show Start now
        composeRule.onNodeWithTag("download_item_menu_dl-running-1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("download_start_now_dl-running-1").assertDoesNotExist()
    }

    @Test
    fun `pausing or failing a running download immediately starts the next queued download`(): Unit = runBlocking {
        val payload = ByteArray(2048) { (it % 151).toByte() }
        val serverSocket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val firstReached = CountDownLatch(1)
        val releaseFirst = CountDownLatch(1)
        val secondStartedAt = java.util.concurrent.atomic.AtomicLong(0L)
        val failReached = CountDownLatch(1)
        val thirdStartedAt = java.util.concurrent.atomic.AtomicLong(0L)

        val acceptThread = thread(start = true) {
            while (!serverSocket.isClosed) {
                val sock = runCatching { serverSocket.accept() }.getOrNull() ?: break
                thread(start = true) {
                    runCatching {
                        sock.use { client ->
                            val reader = client.getInputStream().bufferedReader()
                            var path = ""
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (path.isEmpty() && line.startsWith("GET ")) {
                                    path = line.substringAfter("GET ").substringBefore(" ")
                                }
                                if (line.isEmpty()) break
                            }
                            val out = client.getOutputStream()
                            when {
                                path.contains("slow_pause") -> {
                                    firstReached.countDown()
                                    releaseFirst.await(5, TimeUnit.SECONDS)
                                    val header = (
                                        "HTTP/1.1 200 OK\r\n" +
                                            "Content-Type: application/octet-stream\r\n" +
                                            "Content-Length: ${payload.size}\r\n" +
                                            "Connection: close\r\n\r\n"
                                        ).toByteArray(Charsets.US_ASCII)
                                    out.write(header)
                                    out.write(payload)
                                    out.flush()
                                }
                                path.contains("will_fail") -> {
                                    secondStartedAt.compareAndSet(0L, System.currentTimeMillis())
                                    failReached.countDown()
                                    val header = (
                                        "HTTP/1.1 404 Not Found\r\n" +
                                            "Content-Type: text/plain\r\n" +
                                            "Content-Length: 9\r\n" +
                                            "Connection: close\r\n\r\nNot Found"
                                        ).toByteArray(Charsets.US_ASCII)
                                    out.write(header)
                                    out.flush()
                                }
                                else -> {
                                    thirdStartedAt.compareAndSet(0L, System.currentTimeMillis())
                                    val header = (
                                        "HTTP/1.1 200 OK\r\n" +
                                            "Content-Type: application/octet-stream\r\n" +
                                            "Content-Length: ${payload.size}\r\n" +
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
            }
        }

        val manager = BrowserDownloadManager(context, repository)
        val createdFiles = mutableListOf<String>()
        try {
            manager.setMaxConcurrentDownloads(1)

            val first = manager.enqueueWebDownload(
                url = "http://127.0.0.1:$port/slow_pause.bin",
                mimeType = "application/octet-stream",
                contentLength = payload.size.toLong(),
                overrideFileName = "handoff_first.bin"
            ).also { createdFiles.add(it.fileName) }
            val second = manager.enqueueWebDownload(
                url = "http://127.0.0.1:$port/will_fail.bin",
                mimeType = "application/octet-stream",
                contentLength = payload.size.toLong(),
                overrideFileName = "handoff_second_fail.bin"
            ).also { createdFiles.add(it.fileName) }
            val third = manager.enqueueWebDownload(
                url = "http://127.0.0.1:$port/after_fail.bin",
                mimeType = "application/octet-stream",
                contentLength = payload.size.toLong(),
                overrideFileName = "handoff_third.bin"
            ).also { createdFiles.add(it.fileName) }

            assertTrue(firstReached.await(5, TimeUnit.SECONDS))
            kotlinx.coroutines.delay(150L)
            assertEquals(DownloadStatus.QUEUED, repository.getById(second.id)!!.status)
            assertEquals(DownloadStatus.QUEUED, repository.getById(third.id)!!.status)

            // Pause first while server keeps it blocked -> second must start immediately,
            // then second fails (HTTP 404) -> third must start and complete right away.
            val pauseRequestedAt = System.currentTimeMillis()
            manager.pauseById(first.id)
            assertTrue(failReached.await(3, TimeUnit.SECONDS))
            val pauseHandoffMs = secondStartedAt.get() - pauseRequestedAt
            assertTrue("Expected fast handoff on pause, took ${pauseHandoffMs}ms", pauseHandoffMs < 1000L)

            val thirdDone = withTimeout(5_000L) {
                repository.allDownloads.first { list ->
                    list.firstOrNull { it.id == third.id }?.status == DownloadStatus.COMPLETED &&
                        list.firstOrNull { it.id == second.id }?.status == DownloadStatus.FAILED &&
                        list.firstOrNull { it.id == first.id }?.status == DownloadStatus.PAUSED
                }
            }
            assertEquals(DownloadStatus.PAUSED, thirdDone.first { it.id == first.id }.status)
            assertEquals(DownloadStatus.FAILED, thirdDone.first { it.id == second.id }.status)
            assertEquals(DownloadStatus.COMPLETED, thirdDone.first { it.id == third.id }.status)
            assertTrue(thirdStartedAt.get() >= secondStartedAt.get())
        } finally {
            releaseFirst.countDown()
            manager.release()
            runCatching { serverSocket.close() }
            runCatching { acceptThread.join(1000L) }
            val dir = BrowserDownloadManager.getDownloadsDirectory(context)
            createdFiles.forEach { name ->
                File(dir, name).delete()
                File(dir, "$name.part").delete()
            }
        }
    }

    @Test
    fun `resuming paused or failed download queues when limit reached and starts immediately when idle`(): Unit = runBlocking {
        val payload = ByteArray(2048) { (it % 131).toByte() }
        val serverSocket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val blockerReached = CountDownLatch(1)
        val releaseBlocker = CountDownLatch(1)

        val acceptThread = thread(start = true) {
            while (!serverSocket.isClosed) {
                val sock = runCatching { serverSocket.accept() }.getOrNull() ?: break
                thread(start = true) {
                    runCatching {
                        sock.use { client ->
                            val reader = client.getInputStream().bufferedReader()
                            var path = ""
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (path.isEmpty() && line.startsWith("GET ")) {
                                    path = line.substringAfter("GET ").substringBefore(" ")
                                }
                                if (line.isEmpty()) break
                            }
                            if (path.contains("blocker")) {
                                blockerReached.countDown()
                                releaseBlocker.await(5, TimeUnit.SECONDS)
                            }
                            val header = (
                                "HTTP/1.1 200 OK\r\n" +
                                    "Content-Type: application/octet-stream\r\n" +
                                    "Content-Length: ${payload.size}\r\n" +
                                    "Connection: close\r\n\r\n"
                                ).toByteArray(Charsets.US_ASCII)
                            val out = client.getOutputStream()
                            out.write(header)
                            out.write(payload)
                            out.flush()
                        }
                    }
                }
            }
        }

        val manager = BrowserDownloadManager(context, repository)
        val createdFiles = mutableListOf<String>()
        try {
            manager.setMaxConcurrentDownloads(1)

            val pausedItem = DownloadItem(
                id = "paused-resume-test",
                fileName = "paused_resume.bin",
                url = "http://127.0.0.1:$port/paused.bin",
                totalBytes = payload.size.toLong(),
                downloadedBytes = 0L,
                speedBytesPerSec = 0L,
                isDownloading = false,
                extension = "bin",
                timestamp = 1_000L,
                status = DownloadStatus.PAUSED
            ).also { createdFiles.add(it.fileName) }
            val failedItem = DownloadItem(
                id = "failed-resume-test",
                fileName = "failed_resume.bin",
                url = "http://127.0.0.1:$port/failed.bin",
                totalBytes = payload.size.toLong(),
                downloadedBytes = 0L,
                speedBytesPerSec = 0L,
                isDownloading = false,
                extension = "bin",
                timestamp = 900L,
                status = DownloadStatus.FAILED,
                errorReason = "HTTP 500"
            ).also { createdFiles.add(it.fileName) }
            repository.upsert(pausedItem)
            repository.upsert(failedItem)

            // Start a blocking download occupying the single slot
            val blocker = manager.enqueueWebDownload(
                url = "http://127.0.0.1:$port/blocker.bin",
                mimeType = "application/octet-stream",
                contentLength = payload.size.toLong(),
                overrideFileName = "blocker_limit.bin"
            ).also { createdFiles.add(it.fileName) }
            assertTrue(blockerReached.await(5, TimeUnit.SECONDS))

            // Resume paused item while blocker is running -> must stay QUEUED
            manager.pauseOrResumeById(pausedItem.id)
            withTimeout(5_000L) {
                while (
                    manager.activeExecutionCount() != 1 ||
                    manager.waitingQueueCount() != 1 ||
                    repository.getById(pausedItem.id)?.status != DownloadStatus.QUEUED
                ) {
                    kotlinx.coroutines.delay(15L)
                }
            }
            assertEquals(1, manager.activeExecutionCount())
            assertEquals(1, manager.waitingQueueCount())
            assertEquals(DownloadStatus.QUEUED, repository.getById(pausedItem.id)!!.status)

            // Release blocker -> queued paused item auto-starts and both complete
            releaseBlocker.countDown()
            withTimeout(10_000L) {
                repository.allDownloads.first { list ->
                    list.firstOrNull { it.id == blocker.id }?.status == DownloadStatus.COMPLETED &&
                        list.firstOrNull { it.id == pausedItem.id }?.status == DownloadStatus.COMPLETED
                }
            }

            // Now no download is running -> starting failed item must begin and finish right away
            withTimeout(5_000L) {
                while (manager.activeExecutionCount() != 0) {
                    kotlinx.coroutines.delay(15L)
                }
            }
            assertEquals(0, manager.activeExecutionCount())
            manager.retryOrResume(failedItem)
            withTimeout(5_000L) {
                repository.allDownloads.first { list ->
                    list.firstOrNull { it.id == failedItem.id }?.status == DownloadStatus.COMPLETED
                }
            }
        } finally {
            releaseBlocker.countDown()
            manager.release()
            runCatching { serverSocket.close() }
            runCatching { acceptThread.join(1000L) }
            val dir = BrowserDownloadManager.getDownloadsDirectory(context)
            createdFiles.forEach { name ->
                File(dir, name).delete()
                File(dir, "$name.part").delete()
            }
        }
    }
}
