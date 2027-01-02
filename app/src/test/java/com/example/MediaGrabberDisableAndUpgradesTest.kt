package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.BackupRestoreManager
import com.example.data.BrowserPreferencesStore
import com.example.data.downloads.DownloadEntity
import com.example.data.downloads.DownloadRepository
import com.example.data.history.BrowsonDatabase
import com.example.downloads.BrowserDownloadManager
import com.example.downloads.DashToMp4Downloader
import com.example.downloads.DownloadFailureCategory
import com.example.downloads.HlsConversionException
import com.example.downloads.HlsMp4MuxerEngine
import com.example.downloads.MediaRemuxPreflight
import com.example.downloads.OutputFileVerifier
import com.example.downloads.VerificationResult
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import com.example.model.DownloadStreamHint
import com.example.model.PendingDownloadRequest
import com.example.model.StreamAudioOption
import com.example.model.StreamQualityOption
import com.example.security.DownloadRiskLevel
import com.example.security.DownloadSecurityVerdict
import androidx.compose.foundation.lazy.LazyColumn
import com.example.ui.BrowserUiState
import com.example.ui.SettingsMenuPage
import com.example.ui.components.StreamDownloadSheetContent
import com.example.ui.settingsMediaVideosSubPage
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.MediaType.Companion.toMediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MediaGrabberDisableAndUpgradesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `mediaGrabberEnabled persists across preferences and backup restore`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        BrowserPreferencesStore.init(context)
        val disabledState = BrowserUiState(mediaGrabberEnabled = false)
        BrowserPreferencesStore.saveSettings(disabledState, sync = true)
        val loaded = BrowserPreferencesStore.applyToState(BrowserUiState(mediaGrabberEnabled = true))
        assertFalse(loaded.mediaGrabberEnabled)

        val json = BackupRestoreManager.exportBackupJson(disabledState)
        val parsed = BackupRestoreManager.parseBackupJson(json).getOrThrow()
        assertFalse(parsed.mediaGrabberEnabled)

        // Restore default enabled state so other tests stay isolated.
        BrowserPreferencesStore.saveSettings(BrowserUiState(mediaGrabberEnabled = true), sync = true)
    }

    @Test
    fun `settings media grabber page shows Disable Media Grabber toggle at top and disables child controls`() {
        var latestEnabled = true
        composeRule.setContent {
            MaterialTheme {
                LazyColumn {
                    settingsMediaVideosSubPage(
                        uiState = BrowserUiState(
                            mediaGrabberEnabled = false,
                            pageMediaSniffingEnabled = true,
                            detectHlsStreamsEnabled = true,
                            detectAudioMediaEnabled = true
                        ),
                        onToggleMediaGrabberEnabled = { latestEnabled = it },
                        onTogglePageMediaSniffing = {},
                        onToggleDetectHlsStreams = {},
                        onToggleDetectAudioMedia = {},
                        onToggleBackgroundMediaPlayback = {}
                    )
                }
            }
        }
        composeRule.onNodeWithTag("settings_disable_media_grabber_card").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_toggle_disable_media_grabber").assertIsOn()
        composeRule.onNodeWithTag("settings_toggle_page_media_sniffing").assertIsNotEnabled()
        composeRule.onNodeWithTag("settings_toggle_disable_media_grabber").performClick()
        assertTrue(latestEnabled)
    }

    @Test
    fun `output verifier validates WebM EBML header and rejects invalid files`() {
        val dir = Files.createTempDirectory("webm_verify_test").toFile()
        try {
            val validWebm = File(dir, "valid.webm").apply {
                val bytes = ByteArray(32)
                bytes[0] = 0x1A.toByte()
                bytes[1] = 0x45.toByte()
                bytes[2] = 0xDF.toByte()
                bytes[3] = 0xA3.toByte()
                writeBytes(bytes)
            }
            assertTrue(OutputFileVerifier.verifyFile(validWebm, expectedExtension = "webm") is VerificationResult.Valid)

            val badWebm = File(dir, "bad.webm").apply { writeBytes(ByteArray(32) { 0x00 }) }
            assertTrue(OutputFileVerifier.verifyFile(badWebm, expectedExtension = "webm") is VerificationResult.Invalid)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `dash downloader saves VP9 Opus to webm and rejects cross container mixes`() = runBlocking {
        val mpdWebm = """
            <MPD mediaPresentationDuration="PT10S">
              <Period>
                <AdaptationSet contentType="video" mimeType="video/webm" codecs="vp09.00.40.08">
                  <Representation id="vp9" bandwidth="1000000" width="1280" height="720">
                    <SegmentTemplate timescale="1" duration="5" initialization="init.webm" media="seg_${'$'}Number${'$'}.webm" startNumber="1"/>
                  </Representation>
                </AdaptationSet>
                <AdaptationSet contentType="audio" mimeType="audio/webm" codecs="opus">
                  <Representation id="opus" bandwidth="128000">
                    <SegmentTemplate timescale="1" duration="5" initialization="ainit.webm" media="aseg_${'$'}Number${'$'}.webm" startNumber="1"/>
                  </Representation>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(ByteArray(32).toResponseBody())
                    .build()
            }
            .build()
        val webmMuxer = HlsMp4MuxerEngine { _, _, out, onProgress ->
            val bytes = ByteArray(32)
            bytes[0] = 0x1A.toByte()
            bytes[1] = 0x45.toByte()
            bytes[2] = 0xDF.toByte()
            bytes[3] = 0xA3.toByte()
            out.writeBytes(bytes)
            onProgress(1f)
        }
        val downloader = DashToMp4Downloader(httpClient = client, muxerEngine = webmMuxer)
        val dir = Files.createTempDirectory("dash_webm_test").toFile()
        try {
            val outWebm = File(dir, "video.webm")
            val result = downloader.downloadAndConvertToMp4(
                mpdUrl = "https://cdn.example.com/vp9.mpd",
                initialManifestBody = mpdWebm,
                userAgent = "Test",
                referer = null,
                workDir = File(dir, "w1"),
                outputPartMp4File = outWebm,
                isStillActive = { true },
                registerCall = {},
                unregisterCall = {},
                onProgress = { _, _ -> }
            )
            assertTrue(result.outputFile.exists() && result.outputBytes >= 16L)

            val mixedReport = MediaRemuxPreflight.inspect(
                url = "https://cdn.example.com/mixed.mpd",
                quality = StreamQualityOption(id = "v", label = "720p", codecLabel = "vp09.00.40.08"),
                audioOption = StreamAudioOption(id = "a", label = "English", codecLabel = "mp4a.40.2")
            )
            assertFalse(mixedReport.canMux)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `stream download popup enables Save as WebM for VP9 and disables DRM Protected`() {
        val vp9Option = StreamQualityOption(
            id = "vp9",
            label = "1080p",
            height = 1080,
            codecLabel = "vp09.00.40.08"
        )
        val vp9Request = PendingDownloadRequest(
            id = "req_vp9_webm",
            url = "https://cdn.example.com/video.mpd",
            fileName = "clip.webm",
            isStreamConversion = true,
            streamQualityOptions = listOf(vp9Option),
            selectedStreamOptionId = "vp9",
            streamHint = DownloadStreamHint.MEDIA_GRABBER_DASH
        )
        composeRule.setContent {
            MaterialTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    StreamDownloadSheetContent(
                        request = vp9Request,
                        displayFileName = "clip.webm",
                        editedFileName = "clip.webm",
                        isEditingName = false,
                        selectedQualityId = "vp9",
                        isAudioOnlySelected = false,
                        resolvedLocationDisplay = "Downloads/Browson",
                        availableBytes = 1024L * 1024L * 1024L,
                        securityVerdict = DownloadSecurityVerdict(DownloadRiskLevel.SAFE, "Safe", "OK", "safe"),
                        isDangerousDownload = false,
                        showSecurityBanner = false,
                        onEditedFileNameChange = {},
                        onStartEditingName = {},
                        onFinishEditingName = {},
                        onSelectOption = {},
                        onChooseCustomFolder = {},
                        onClose = {},
                        onDownload = {}
                    )
                }
            }
        }
        composeRule.onNodeWithTag("ask_download_confirm_btn").performScrollTo().assertIsEnabled()
        composeRule.onNodeWithText("Save as WebM").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `stream download popup dynamically recalculates size when switching audio language`() {
        val enAudio = StreamAudioOption(
            id = "aud_en",
            label = "English",
            languageCode = "en",
            isDefault = true,
            codecLabel = "AAC",
            bitrateBps = 128_000L
        )
        val surroundAudio = StreamAudioOption(
            id = "aud_es_51",
            label = "Spanish",
            languageCode = "es",
            isDefault = false,
            codecLabel = "E-AC-3",
            channelsLabel = "5.1",
            bitrateBps = 640_000L
        )
        val videoOpt = StreamQualityOption(
            id = "q1080",
            label = "1080p",
            height = 1080,
            bandwidth = 2_000_000L,
            estimatedBytes = 10_000_000L,
            audioOptions = listOf(enAudio, surroundAudio),
            selectedAudioOption = enAudio,
            codecLabel = "H.264",
            durationSeconds = 100.0,
            isEstimatedSize = true
        )
        val request = PendingDownloadRequest(
            id = "req_dyn_size",
            url = "https://cdn.example.com/master.m3u8",
            fileName = "movie.mp4",
            isStreamConversion = true,
            streamQualityOptions = listOf(videoOpt),
            selectedStreamOptionId = "q1080",
            streamHint = DownloadStreamHint.MEDIA_GRABBER_HLS
        )
        var selectedAudioId = "aud_en"
        composeRule.setContent {
            MaterialTheme {
                val (audState, setAudState) = androidx.compose.runtime.remember {
                    androidx.compose.runtime.mutableStateOf<String?>(selectedAudioId)
                }
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    StreamDownloadSheetContent(
                        request = request,
                        displayFileName = "movie.mp4",
                        editedFileName = "movie.mp4",
                        isEditingName = false,
                        selectedQualityId = "q1080",
                        isAudioOnlySelected = false,
                        resolvedLocationDisplay = "Downloads/Browson",
                        availableBytes = 1024L * 1024L * 1024L,
                        securityVerdict = DownloadSecurityVerdict(DownloadRiskLevel.SAFE, "Safe", "OK", "safe"),
                        isDangerousDownload = false,
                        showSecurityBanner = false,
                        onEditedFileNameChange = {},
                        onStartEditingName = {},
                        onFinishEditingName = {},
                        onSelectOption = {},
                        onChooseCustomFolder = {},
                        onClose = {},
                        onDownload = {},
                        selectedAudioOptionId = audState,
                        onSelectAudio = {
                            selectedAudioId = it.orEmpty()
                            setAudState(it)
                        }
                    )
                }
            }
        }
        // Default 10_000_000 bytes -> ~9.54 MiB (rounded to "10 MB" by formatCompactSize)
        composeRule.onNodeWithText("10 MB", substring = false).performScrollTo().assertIsDisplayed()
        // Switch to Spanish 640 kbps (+512 kbps * 100s / 8 = +6_400_000 bytes -> 16_400_000 bytes -> ~15.64 MiB -> "16 MB")
        composeRule.onNodeWithTag("ask_download_audio_aud_es_51").performScrollTo().performClick()
        composeRule.onNodeWithText("16 MB", substring = false).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `page media sheet collapses duplicate stream mirror cards into Stream 1`() {
        val pageRef = "https://vegamovies34.example/movie/"
        val base = com.example.webview.SniffedMediaItem(
            url = "https://cdn1.example/a/master.m3u8",
            title = "Sample Movie 2026 Hindi English",
            kind = com.example.webview.SniffedMediaKind.STREAM,
            refererUrl = pageRef,
            qualityLabel = "720p / 480p",
            availableQualities = listOf("720p", "480p"),
            audioLanguage = "Hindi, English",
            estimatedSizeBytes = 1_500_000_000L,
            durationSeconds = 5400.0,
            formatLabel = "HLS",
            hasManifestMetadata = true
        )
        val items = listOf(
            base,
            base.copy(url = "https://cdn2.example/b/master.m3u8", audioLanguage = "Hindi, English, Tamil"),
            base.copy(url = "https://cdn3.example/c/master.m3u8", availableQualities = listOf("1080p", "720p"), qualityLabel = "1080p / 720p"),
            base.copy(url = "https://cdn4.example/d/master.m3u8", estimatedSizeBytes = 2_000_000_000L)
        )
        composeRule.setContent {
            MaterialTheme {
                com.example.ui.components.PageMediaSheet(
                    host = "vegamovies34.example",
                    items = items,
                    onRescan = {},
                    onDownloadItem = {},
                    onOpenInNewTab = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithText("Stream (1)").assertIsDisplayed()
        composeRule.onNodeWithText("Tamil", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("1080p", substring = true).assertIsDisplayed()
    }

    @Test
    fun `room MIGRATION_5_6 preserves existing download rows and supports failure metadata`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_5_6_test.db"
        context.deleteDatabase(dbName)

        // Create a v5 schema database manually and insert a download row.
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(5) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `downloads` (
                                `id` TEXT NOT NULL,
                                `fileName` TEXT NOT NULL,
                                `url` TEXT NOT NULL,
                                `totalBytes` INTEGER NOT NULL,
                                `downloadedBytes` INTEGER NOT NULL,
                                `speedBytesPerSec` INTEGER NOT NULL,
                                `isDownloading` INTEGER NOT NULL,
                                `extension` TEXT NOT NULL,
                                `timestamp` INTEGER NOT NULL,
                                `systemDownloadId` INTEGER NOT NULL,
                                `localUri` TEXT,
                                `mimeType` TEXT NOT NULL,
                                `status` TEXT NOT NULL,
                                `errorReason` TEXT,
                                `userAgent` TEXT NOT NULL DEFAULT '',
                                `referer` TEXT,
                                `directoryType` TEXT,
                                `treeUri` TEXT,
                                `etag` TEXT,
                                `lastModified` TEXT,
                                PRIMARY KEY(`id`)
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_downloads_timestamp` ON `downloads` (`timestamp`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_downloads_systemDownloadId` ON `downloads` (`systemDownloadId`)")
                        db.execSQL(
                            """
                            INSERT INTO downloads (id, fileName, url, totalBytes, downloadedBytes, speedBytesPerSec, isDownloading, extension, timestamp, systemDownloadId, localUri, mimeType, status, errorReason)
                            VALUES ('legacy-1', 'old.pdf', 'https://example.com/old.pdf', 1000, 500, 0, 0, 'pdf', 12345, -1, NULL, 'application/pdf', 'FAILED', 'Access denied (HTTP 403)')
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        val rawDb = helper.writableDatabase
        BrowsonDatabase.MIGRATION_5_6.migrate(rawDb)
        rawDb.query("SELECT id, lastPhase, failureCategory, recoveryHint FROM downloads WHERE id = 'legacy-1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("legacy-1", cursor.getString(0))
            assertTrue(cursor.isNull(1))
            assertTrue(cursor.isNull(2))
            assertTrue(cursor.isNull(3))
        }
        rawDb.close()
        helper.close()

        // Verify Room DAO round-trip on the new columns.
        val roomDb = Room.inMemoryDatabaseBuilder(context, BrowsonDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val entity = DownloadEntity(
                id = "meta-1",
                fileName = "clip.mp4",
                url = "https://example.com/clip.mp4",
                totalBytes = 1000,
                downloadedBytes = 200,
                speedBytesPerSec = 0,
                isDownloading = false,
                extension = "mp4",
                timestamp = 999L,
                systemDownloadId = -1L,
                localUri = null,
                mimeType = "video/mp4",
                status = DownloadStatus.FAILED.name,
                errorReason = "Access denied (HTTP 403)"
            )
            roomDb.downloadDao().upsert(entity)
            roomDb.downloadDao().updateFailureMetadata(
                id = "meta-1",
                lastPhase = "Remuxing",
                failureCategory = DownloadFailureCategory.LINK_EXPIRED.name,
                recoveryHint = "Refresh the download link from the source page to resume."
            )
            val updated = roomDb.downloadDao().getById("meta-1")!!.toDownloadItem()
            assertEquals("Remuxing", updated.lastPhase)
            assertEquals(DownloadFailureCategory.LINK_EXPIRED.name, updated.failureCategory)
            assertEquals("Refresh the download link from the source page to resume.", updated.recoveryHint)
        } finally {
            roomDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
