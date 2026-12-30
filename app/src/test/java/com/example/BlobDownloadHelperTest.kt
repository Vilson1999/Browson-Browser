package com.example

import android.content.Context
import android.util.Base64
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.downloads.DownloadRepository
import com.example.data.history.BrowsonDatabase
import com.example.downloads.BrowserDownloadManager
import com.example.model.DownloadStatus
import com.example.webview.BlobDownloadHelper
import com.example.webview.BlobTransferStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BlobDownloadHelperTest {
    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var context: Context
    private lateinit var database: BrowsonDatabase
    private lateinit var repository: DownloadRepository
    private lateinit var manager: BrowserDownloadManager
    private lateinit var tempCacheDir: File

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, BrowsonDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = DownloadRepository(database.downloadDao())
        manager = BrowserDownloadManager(context, repository)
        tempCacheDir = File(context.cacheDir, "blob_test_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        manager.release()
        database.close()
        tempCacheDir.deleteRecursively()
        Dispatchers.resetMain()
    }

    @Test
    fun detectMagicBytes_identifiesCommonFormats() {
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0)
        val jpg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val webp = "RIFF\u0000\u0000\u0000\u0000WEBP".toByteArray(Charsets.ISO_8859_1)
        val gif = "GIF89a\u0001\u0000".toByteArray(Charsets.ISO_8859_1)
        val pdf = "%PDF-1.7".toByteArray(Charsets.ISO_8859_1)

        assertEquals("image/png", BlobDownloadHelper.detectMimeTypeFromMagicBytes(png))
        assertEquals("image/jpeg", BlobDownloadHelper.detectMimeTypeFromMagicBytes(jpg))
        assertEquals("image/webp", BlobDownloadHelper.detectMimeTypeFromMagicBytes(webp))
        assertEquals("image/gif", BlobDownloadHelper.detectMimeTypeFromMagicBytes(gif))
        assertEquals("application/pdf", BlobDownloadHelper.detectMimeTypeFromMagicBytes(pdf))
    }

    @Test
    fun resolveBlobMimeAndFileName_replacesBinWithDetectedImageExtension() {
        val (mime, name) = BlobDownloadHelper.resolveBlobMimeAndFileName(
            rawFileName = "Gemini_Image.bin",
            declaredMime = "application/octet-stream",
            detectedMagicMime = "image/png"
        )
        assertEquals("image/png", mime)
        assertEquals("Gemini_Image.png", name)

        val (mime2, name2) = BlobDownloadHelper.resolveBlobMimeAndFileName(
            rawFileName = "generated_moon",
            declaredMime = null,
            detectedMagicMime = "image/jpeg"
        )
        assertEquals("image/jpeg", mime2)
        assertTrue(name2.endsWith(".jpg") || name2.endsWith(".jpeg"))
    }

    @Test
    fun sanitizeTransferId_rejectsPathTraversal() {
        assertNull(BlobDownloadHelper.sanitizeTransferId("../evil"))
        assertNull(BlobDownloadHelper.sanitizeTransferId("a/b/c"))
        assertNull(BlobDownloadHelper.sanitizeTransferId("ab"))
        assertEquals("b_abc123_xyz", BlobDownloadHelper.sanitizeTransferId("b_abc123_xyz"))
    }

    @Test
    fun chunkedTransferStore_reconstructsExactBinaryAcrossChunks() {
        val store = BlobTransferStore(tempCacheDir)
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val payload = pngHeader + ByteArray(5000) { (it % 251).toByte() }
        val chunk1 = Base64.encodeToString(payload.copyOfRange(0, 2000), Base64.NO_WRAP)
        val chunk2 = Base64.encodeToString(payload.copyOfRange(2000, payload.size), Base64.NO_WRAP)

        assertNotNull(
            store.start(
                transferId = "b_test_001",
                fileName = "gemini_moon.bin",
                mimeType = "application/octet-stream",
                sourceUrl = "https://gemini.google.com/app/test",
                expectedBytes = payload.size.toLong()
            )
        )
        assertTrue(store.appendChunk("b_test_001", chunk1))
        assertTrue(store.appendChunk("b_test_001", chunk2))

        val completed = store.finish("b_test_001")
        assertNotNull(completed)
        completed!!
        assertEquals("image/png", completed.mimeType)
        assertEquals("gemini_moon.png", completed.fileName)
        assertEquals(payload.size.toLong(), completed.sizeBytes)
        assertArrayEquals(payload, completed.tempFile.readBytes())
        completed.tempFile.delete()
    }

    @Test
    fun enqueueLocalFileDownload_savesAndCleansUpTempFile() = runBlocking {
        val store = BlobTransferStore(context.cacheDir)
        val pngBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) +
            ByteArray(128) { 42 }
        val b64 = Base64.encodeToString(pngBytes, Base64.NO_WRAP)
        assertNotNull(store.start("b_mgr_001", "moon_output.bin", "", "https://gemini.google.com/app/1", pngBytes.size.toLong()))
        assertTrue(store.appendChunk("b_mgr_001", b64))
        val completedBlob = store.finish("b_mgr_001")!!

        val item = manager.enqueueLocalFileDownload(
            tempFile = completedBlob.tempFile,
            fileName = completedBlob.fileName,
            mimeType = completedBlob.mimeType,
            sourceUrl = completedBlob.sourceUrl
        )

        assertEquals(DownloadStatus.COMPLETED, item.status)
        assertEquals("image/png", item.mimeType)
        assertTrue(item.fileName.endsWith(".png"))
        assertEquals(pngBytes.size.toLong(), item.downloadedBytes)
        assertFalse(completedBlob.tempFile.exists())
    }

    @Test
    fun enqueueLocalFileDownload_emptyFileFailsGracefully() = runBlocking {
        val emptyFile = File(BlobDownloadHelper.blobDownloadsDir(context.cacheDir), "empty_test.tmp").apply {
            writeBytes(ByteArray(0))
        }
        val item = manager.enqueueLocalFileDownload(
            tempFile = emptyFile,
            fileName = "empty.png",
            mimeType = "image/png",
            sourceUrl = "https://gemini.google.com/app/1"
        )
        assertEquals(DownloadStatus.FAILED, item.status)
        assertFalse(emptyFile.exists())
    }

    @Test
    fun scripts_includeRevokeProtectionAndChunkedFallbacks() {
        val hook = BlobDownloadHelper.buildDocumentStartBlobHookJs()
        assertTrue(hook.contains("createObjectURL"))
        assertTrue(hook.contains("revokeObjectURL"))
        assertTrue(hook.contains("HTMLAnchorElement"))
        assertTrue(hook.contains("MediaSource"))

        val dlJs = BlobDownloadHelper.buildBlobDownloadJs("blob:https://gemini.google.com/123", "Gemini.png", "image/png")
        assertTrue(dlJs.contains("blob_start"))
        assertTrue(dlJs.contains("blob_chunk"))
        assertTrue(dlJs.contains("blob_end"))
        assertTrue(dlJs.contains("XMLHttpRequest"))
        assertTrue(dlJs.contains("toBlob"))
        assertTrue(dlJs.contains("googleusercontent"))
        assertTrue(dlJs.contains("blob_fallback_url"))
        assertTrue(dlJs.contains("tryVideoFallback"))
        assertTrue(dlJs.contains("performance.getEntriesByType"))
        assertTrue(dlJs.contains("isMse"))
    }

    @Test
    fun selectBestFallbackMedia_prefersMasterNonDrmStreamOverVariantAndVideo() {
        assertEquals(256L * 1024L * 1024L, BlobDownloadHelper.MAX_CHUNKED_BLOB_BYTES)
        val drmStream = com.example.webview.SniffedMediaItem(
            url = "https://cdn.example.com/drm/master.m3u8",
            title = "DRM",
            kind = com.example.webview.SniffedMediaKind.STREAM,
            isDrmProtected = true
        )
        val variantStream = com.example.webview.SniffedMediaItem(
            url = "https://cdn.example.com/ep1/360p/index.m3u8",
            title = "360p",
            kind = com.example.webview.SniffedMediaKind.STREAM,
            isVariantPlaylist = true
        )
        val masterStream = com.example.webview.SniffedMediaItem(
            url = "https://cdn.example.com/ep1/master.m3u8",
            title = "Master",
            kind = com.example.webview.SniffedMediaKind.STREAM,
            isVariantPlaylist = false
        )
        val directVideo = com.example.webview.SniffedMediaItem(
            url = "https://cdn.example.com/ep1.mp4",
            title = "MP4",
            kind = com.example.webview.SniffedMediaKind.VIDEO,
            sizeBytes = 50_000_000L
        )
        val blobOnly = com.example.webview.SniffedMediaItem(
            url = "blob:https://example.com/123",
            title = "Blob",
            kind = com.example.webview.SniffedMediaKind.VIDEO
        )
        assertEquals(
            masterStream.url,
            BlobDownloadHelper.selectBestFallbackMedia(listOf(blobOnly, drmStream, variantStream, directVideo, masterStream))?.url
        )
        assertEquals(
            directVideo.url,
            BlobDownloadHelper.selectBestFallbackMedia(listOf(blobOnly, drmStream, directVideo))?.url
        )
        assertNull(BlobDownloadHelper.selectBestFallbackMedia(listOf(blobOnly, drmStream)))
    }

    @Test
    fun blobFallbackAndNonStreamDetection_doNotTreatNormalFilesAsHlsOrDash() {
        val dlJs = BlobDownloadHelper.buildBlobDownloadJs(
            blobUrl = "blob:https://example.com/archive",
            fileName = "backup.zip",
            mimeType = "application/zip"
        )
        assertTrue(dlJs.contains("if (!isMseBlob() && !isVideoHint()) return false;"))
        assertTrue(dlJs.contains("if ((isMseBlob() || isVideoHint()) && tryVideoFallback(entry)) return;"))
        assertTrue(dlJs.contains("if ((isMseBlob() || isVideoHint()) && tryVideoFallback(entry)) return true;"))

        assertTrue(
            com.example.downloads.DownloadMetadataUtils.isDefiniteNonStreamFile(
                mimeType = "application/octet-stream",
                fileName = "app-release.apk",
                contentDisposition = null
            )
        )
        assertTrue(
            com.example.downloads.DownloadMetadataUtils.isDefiniteNonStreamFile(
                mimeType = "application/zip",
                fileName = "download.bin",
                contentDisposition = "attachment; filename=\"archive.zip\""
            )
        )
        assertFalse(
            com.example.downloads.DownloadMetadataUtils.isDefiniteNonStreamFile(
                mimeType = "application/vnd.apple.mpegurl",
                fileName = "master.m3u8",
                contentDisposition = null
            )
        )
    }
}
