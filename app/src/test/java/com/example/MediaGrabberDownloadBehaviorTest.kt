package com.example

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.downloads.DownloadRepository
import com.example.data.history.BrowsonDatabase
import com.example.downloads.BrowserDownloadManager
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import com.example.model.DownloadStreamHint
import com.example.ui.theme.BLUR_UI_OPACITY
import com.example.ui.theme.frostedSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MediaGrabberDownloadBehaviorTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var context: Context
    private lateinit var db: BrowsonDatabase
    private lateinit var repo: DownloadRepository

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        ensureTestNetworkConnected(context)
        db = Room.inMemoryDatabaseBuilder(context, BrowsonDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = DownloadRepository(db.downloadDao())
    }

    @After
    fun teardown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `blur ui default opacity is 90 percent`() {
        assertEquals(0.90f, BLUR_UI_OPACITY, 0.0001f)
        assertEquals(0.90f, Color.White.frostedSurface(enabled = true).alpha, 0.005f)
        assertEquals(1.0f, Color.White.frostedSurface(enabled = false).alpha, 0.0001f)
    }

    @Test
    fun `normal downloads are NOT intercepted as HLS or DASH when disabled and explicit stream conversion is refused`() =
        runBlocking {
            val rawPlaylistBody = "#EXTM3U\n#EXT-X-TARGETDURATION:10\nhttps://cdn.example.com/seg1.ts\n"
            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .header("Content-Type", "application/vnd.apple.mpegurl")
                        .body(rawPlaylistBody.toResponseBody("application/vnd.apple.mpegurl".toMediaType()))
                        .build()
                }
                .build()
            val dlMgr = BrowserDownloadManager(
                context = context,
                repository = repo,
                httpClient = client,
                onStatusNotice = {}
            ).apply {
                mediaGrabberEnabled = false
                detectHlsStreamsEnabled = false
            }
            try {
                // 1. Normal download of an .m3u8 URL must NOT be intercepted or renamed to .mp4.
                val normalItem = dlMgr.enqueueWebDownload(
                    url = "https://cdn.example.com/playlist.m3u8",
                    mimeType = "application/vnd.apple.mpegurl",
                    streamHint = DownloadStreamHint.NORMAL
                )
                assertFalse("Normal download must not be forced to .mp4 when grabber is off", normalItem.fileName.endsWith(".mp4", true))

                // 2. Explicit Media Grabber HLS download must fail cleanly when disabled.
                val streamItem = dlMgr.enqueueWebDownload(
                    url = "https://cdn.example.com/video.m3u8",
                    mimeType = "application/vnd.apple.mpegurl",
                    streamHint = DownloadStreamHint.MEDIA_GRABBER_HLS
                )
                val failedReason = withTimeout(10_000L) {
                    var reason: String? = null
                    while (reason == null) {
                        val fetched = repo.getById(streamItem.id)
                        if (fetched?.status == DownloadStatus.FAILED) {
                            reason = fetched.errorReason
                        } else {
                            delay(50)
                        }
                    }
                    reason
                }
                assertTrue(
                    "Expected disabled grabber failure message, got: $failedReason",
                    failedReason.contains("Media Grabber is disabled", ignoreCase = true)
                )
            } finally {
                dlMgr.release()
            }
        }

    @Test
    fun `expired link refresher retries once on HTTP 403 and completes without looping`() = runBlocking {
        val refreshCalls = AtomicInteger(0)
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                if (url.contains("expired=1")) {
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(403)
                        .message("Forbidden")
                        .body("expired".toResponseBody())
                        .build()
                } else {
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .header("Content-Type", "text/plain")
                        .body("fresh-content-payload".toResponseBody("text/plain".toMediaType()))
                        .build()
                }
            }
            .build()
        val dlMgr = BrowserDownloadManager(
            context = context,
            repository = repo,
            httpClient = client,
            onStatusNotice = {}
        ).apply {
            expiredLinkRefresher = {
                refreshCalls.incrementAndGet()
                "https://cdn.example.com/file.txt?fresh=1"
            }
        }
        try {
            val item = dlMgr.enqueueWebDownload(
                url = "https://cdn.example.com/file.txt?expired=1",
                overrideFileName = "file.txt",
                mimeType = "text/plain"
            )
            val finalItem = withTimeout(10_000L) {
                var result: DownloadItem? = null
                while (result == null) {
                    val fetched = repo.getById(item.id)
                    if (fetched?.status == DownloadStatus.COMPLETED || fetched?.status == DownloadStatus.FAILED) {
                        result = fetched
                    } else {
                        delay(50)
                    }
                }
                result
            }
            assertEquals(1, refreshCalls.get())
            assertEquals(DownloadStatus.COMPLETED, finalItem.status)
            assertEquals("https://cdn.example.com/file.txt?fresh=1", finalItem.url)
        } finally {
            dlMgr.release()
        }
    }
}
