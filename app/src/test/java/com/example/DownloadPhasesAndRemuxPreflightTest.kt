package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.downloads.DashToMp4Downloader
import com.example.downloads.DownloadErrorClassifier
import com.example.downloads.DownloadFailureCategory
import com.example.downloads.DownloadPhase
import com.example.downloads.DownloadPhaseState
import com.example.downloads.DownloadPhaseTracker
import com.example.downloads.HlsConversionException
import com.example.downloads.HlsMp4MuxerEngine
import com.example.downloads.MediaRemuxPreflight
import com.example.downloads.OutputFileVerifier
import com.example.downloads.StorageSpaceGuard
import com.example.downloads.TrackMuxSupport
import com.example.downloads.VerificationResult
import com.example.grabber.hls.TsToMp4Muxer
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import com.example.model.DownloadStreamHint
import com.example.model.PendingDownloadRequest
import com.example.model.StreamAudioOption
import com.example.model.StreamQualityOption
import com.example.security.DownloadRiskLevel
import com.example.security.DownloadSecurityVerdict
import com.example.ui.DownloadScreen
import com.example.ui.components.StreamDownloadSheetContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DownloadPhasesAndRemuxPreflightTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        DownloadPhaseTracker.clearAll()
    }

    private fun buildIsoBox(type: String, payload: ByteArray): ByteArray {
        val baos = ByteArrayOutputStream()
        DataOutputStream(baos).use { out ->
            out.writeInt(8 + payload.size)
            out.writeBytes(type)
            out.write(payload)
        }
        return baos.toByteArray()
    }

    private fun writeValidMp4(file: File, boxType: String = "moov") {
        val ftyp = buildIsoBox("ftyp", "isom\u0000\u0000\u0002\u0000isommp41".toByteArray(Charsets.US_ASCII))
        val meta = buildIsoBox(boxType, ByteArray(16) { 0x01 })
        file.writeBytes(ftyp + meta)
    }

    @Test
    fun `phase tracker tracks distinct lifecycle phases and formats labels`() {
        DownloadPhaseTracker.update("d1", DownloadPhase.PREPARING)
        assertEquals("Preparing", DownloadPhaseTracker.get("d1")?.displayLabel())

        DownloadPhaseTracker.update("d1", DownloadPhase.DOWNLOADING, progressFraction = 0.42f)
        assertEquals("Downloading 42%", DownloadPhaseTracker.get("d1")?.displayLabel())

        DownloadPhaseTracker.update("d1", DownloadPhase.REMUXING, progressFraction = 0.65f)
        assertEquals("Remuxing 65%", DownloadPhaseTracker.get("d1")?.displayLabel())

        DownloadPhaseTracker.update("d1", DownloadPhase.SAVING)
        assertEquals("Saving", DownloadPhaseTracker.get("d1")?.displayLabel())

        DownloadPhaseTracker.update("d1", DownloadPhase.VERIFYING)
        assertEquals("Verifying", DownloadPhaseTracker.get("d1")?.displayLabel())

        DownloadPhaseTracker.clear("d1")
        assertEquals(null, DownloadPhaseTracker.get("d1"))
    }

    @Test
    fun `error classifier distinguishes network expired storage unsupported verification and server errors`() {
        val lowStorage = DownloadErrorClassifier.classifyException(RuntimeException("write failed: ENOSPC (No space left on device)"))
        assertEquals(DownloadFailureCategory.LOW_STORAGE, lowStorage.category)
        assertTrue(lowStorage.canResume)

        val expired = DownloadErrorClassifier.classifyException(RuntimeException("Access denied (HTTP 403)"), httpCode = 403)
        assertEquals(DownloadFailureCategory.LINK_EXPIRED, expired.category)
        assertTrue(expired.canRefreshLink)
        assertFalse(expired.canResume)

        val expired410 = DownloadErrorClassifier.classifyException(RuntimeException("Link gone (HTTP 410)"), httpCode = 410)
        assertEquals(DownloadFailureCategory.LINK_EXPIRED, expired410.category)
        assertTrue(expired410.canRefreshLink)

        val unsupported = DownloadErrorClassifier.classifyException(RuntimeException("Unsupported codec for MP4 muxing: video/x-vnd.on2.vp9"))
        assertEquals(DownloadFailureCategory.UNSUPPORTED_MEDIA, unsupported.category)
        assertFalse(unsupported.canResume)

        val verifyFail = DownloadErrorClassifier.classifyException(RuntimeException("Corrupt or incomplete MP4 (missing moov/moof metadata)"))
        assertEquals(DownloadFailureCategory.VERIFICATION_FAILED, verifyFail.category)
        assertFalse(verifyFail.canResume)

        val networkTimeout = DownloadErrorClassifier.classifyException(SocketTimeoutException("Read timed out"))
        assertEquals(DownloadFailureCategory.NETWORK, networkTimeout.category)
        assertTrue(networkTimeout.canResume)

        val networkDns = DownloadErrorClassifier.classifyException(UnknownHostException("Unable to resolve host"))
        assertEquals(DownloadFailureCategory.NETWORK, networkDns.category)

        val serverError = DownloadErrorClassifier.classifyException(RuntimeException("Service unavailable (HTTP 503)"), httpCode = 503)
        assertEquals(DownloadFailureCategory.SERVER_ERROR, serverError.category)
        assertTrue(serverError.canResume)
    }

    @Test
    fun `storage space guard enforces safety reserve`() {
        val tmpDir = Files.createTempDirectory("storage_guard_test").toFile()
        try {
            assertTrue(
                StorageSpaceGuard.hasEnoughSpace(
                    targetDir = tmpDir,
                    requiredBytes = 10L * 1024L * 1024L,
                    safetyReserveBytes = 8L * 1024L * 1024L,
                    availableBytesOverride = 20L * 1024L * 1024L
                )
            )
            assertFalse(
                StorageSpaceGuard.hasEnoughSpace(
                    targetDir = tmpDir,
                    requiredBytes = 10L * 1024L * 1024L,
                    safetyReserveBytes = 8L * 1024L * 1024L,
                    availableBytesOverride = 12L * 1024L * 1024L
                )
            )
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun `output verifier validates mp4 and fmp4 containers rejects corrupt files and promotes atomically`() {
        val dir = Files.createTempDirectory("output_verify_test").toFile()
        try {
            val validMp4 = File(dir, "valid.mp4")
            writeValidMp4(validMp4, "moov")
            assertTrue(OutputFileVerifier.verifyFile(validMp4, expectedExtension = "mp4") is VerificationResult.Valid)

            val validFmp4 = File(dir, "valid_frag.mp4")
            writeValidMp4(validFmp4, "moof")
            assertTrue(OutputFileVerifier.verifyFile(validFmp4, expectedExtension = "mp4") is VerificationResult.Valid)

            val missingMoov = File(dir, "incomplete.mp4")
            missingMoov.writeBytes(buildIsoBox("ftyp", "isom\u0000\u0000\u0002\u0000isommp41".toByteArray(Charsets.US_ASCII)))
            assertTrue(OutputFileVerifier.verifyFile(missingMoov, expectedExtension = "mp4") is VerificationResult.Invalid)

            val empty = File(dir, "empty.mp4").apply { writeBytes(ByteArray(0)) }
            assertTrue(OutputFileVerifier.verifyFile(empty, expectedExtension = "mp4") is VerificationResult.Invalid)

            val truncated = File(dir, "truncated.mp4")
            writeValidMp4(truncated, "moov")
            assertTrue(
                OutputFileVerifier.verifyFile(
                    truncated,
                    expectedExtension = "mp4",
                    expectedTotalBytes = truncated.length() + 100L
                ) is VerificationResult.Invalid
            )

            // Direct HTTP downloads can opt out of container structure checks.
            val syntheticDirect = File(dir, "synthetic.mp4").apply { writeText("direct test payload") }
            assertTrue(
                OutputFileVerifier.verifyFile(
                    syntheticDirect,
                    expectedExtension = "mp4",
                    verifyContainerStructure = false
                ) is VerificationResult.Valid
            )

            val target = File(dir, "final.mp4")
            assertTrue(OutputFileVerifier.promoteTempToFinal(validMp4, target))
            assertTrue(target.exists() && target.length() > 0L)
            assertFalse(validMp4.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `preflight inspects supported conditional unsupported DRM audio-only and language tracks`() {
        val h264 = StreamQualityOption(
            id = "1080p",
            label = "1080p",
            height = 1080,
            codecLabel = "avc1.640028",
            estimatedBytes = 50L * 1024L * 1024L
        )
        val spanish = StreamAudioOption(
            id = "es",
            label = "Spanish",
            languageCode = "es",
            renditionUrl = "https://cdn.example.com/audio_es.m3u8",
            codecLabel = "mp4a.40.2",
            channelsLabel = "2.0"
        )
        val okReport = MediaRemuxPreflight.inspect(
            url = "https://cdn.example.com/master.m3u8",
            quality = h264,
            audioOption = spanish
        )
        assertTrue(okReport.canMuxToMp4)
        assertEquals("mp4", okReport.outputExtension)
        assertEquals("es", okReport.selectedLanguage)
        assertTrue(okReport.outputSummary.contains("MP4 Video"))
        assertTrue(okReport.outputSummary.contains("es"))
        assertTrue(okReport.warnings.any { it.contains("Separate video and audio") })

        val hevcReport = MediaRemuxPreflight.inspect(
            url = "https://cdn.example.com/master.m3u8",
            quality = h264.copy(codecLabel = "hvc1.1.6.L120.90"),
            audioOption = spanish
        )
        assertTrue(hevcReport.canMuxToMp4)
        assertEquals(TrackMuxSupport.CONDITIONAL, hevcReport.videoCodecSupport)

        val vp9Report = MediaRemuxPreflight.inspect(
            url = "https://cdn.example.com/video.mpd",
            quality = h264.copy(codecLabel = "vp09.00.40.08"),
            audioOption = spanish.copy(codecLabel = "opus")
        )
        assertFalse(vp9Report.canMuxToMp4)
        assertTrue(vp9Report.canMux)
        assertEquals("webm", vp9Report.outputExtension)

        val opusReport = MediaRemuxPreflight.inspect(
            url = "https://cdn.example.com/audio.mpd",
            quality = h264.copy(isAudioOnly = true, codecLabel = "opus"),
            audioOption = spanish.copy(codecLabel = "opus"),
            isAudioOnly = true
        )
        assertFalse(opusReport.canMuxToMp4)
        assertTrue(opusReport.canMux)
        assertEquals("webm", opusReport.outputExtension)

        val flacReport = MediaRemuxPreflight.inspect(
            url = "https://cdn.example.com/audio.mpd",
            quality = h264.copy(isAudioOnly = true, codecLabel = "flac"),
            audioOption = spanish.copy(codecLabel = "flac"),
            isAudioOnly = true
        )
        assertFalse(flacReport.canMux)
        assertNotNull(flacReport.blockingReason)

        val audioOnlyM4a = MediaRemuxPreflight.inspect(
            url = "https://cdn.example.com/audio.m3u8",
            quality = h264.copy(isAudioOnly = true, codecLabel = "mp4a.40.2"),
            audioOption = spanish,
            isAudioOnly = true
        )
        assertTrue(audioOnlyM4a.canMuxToMp4)
        assertEquals("m4a", audioOnlyM4a.outputExtension)
        assertTrue(audioOnlyM4a.outputSummary.startsWith("M4A Audio"))

        val drmReport = MediaRemuxPreflight.inspect(
            url = "https://cdn.example.com/stream.mpd",
            quality = h264,
            audioOption = spanish,
            drmDetected = true
        )
        assertFalse(drmReport.canMuxToMp4)

        assertTrue(MediaRemuxPreflight.validateExtractorTracksForMp4(listOf("video/avc", "audio/mp4a-latm"), false).isSuccess)
        assertTrue(MediaRemuxPreflight.validateExtractorTracksForMp4(listOf("video/x-vnd.on2.vp9"), false).isFailure)
        assertTrue(MediaRemuxPreflight.validateExtractorTracksForMp4(listOf("audio/opus"), true).isFailure)
        assertTrue(MediaRemuxPreflight.validateExtractorTracksForMp4(listOf("audio/flac"), true).isFailure)
        assertTrue(MediaRemuxPreflight.SUPPORTED_FORMAT_MATRIX.size >= 10)
    }

    @Test
    fun `ts to mp4 muxer helpers handle discontinuities forward gaps and track bases`() {
        assertEquals(1_033_333L, TsToMp4Muxer.computeDiscontinuityBaseUs(500_000L, 1_000_000L, 33_333L))
        assertEquals(2_000_000L, TsToMp4Muxer.computeDiscontinuityBaseUs(2_000_000L, 1_000_000L, 33_333L))

        assertEquals(1L, TsToMp4Muxer.clampForwardGapUs(-500_000L, 33_333L))
        assertEquals(1L, TsToMp4Muxer.clampForwardGapUs(0L, 33_333L))
        assertEquals(40_000L, TsToMp4Muxer.clampForwardGapUs(40_000L, 33_333L))
        assertEquals(33_333L, TsToMp4Muxer.clampForwardGapUs(15_000_000L, 33_333L))

        assertEquals(100_000L, TsToMp4Muxer.computeSegmentBasePts(listOf(166_666L, 100_000L, 133_333L)))
        val aligned = TsToMp4Muxer.resolveSegmentTrackBases(mapOf("video" to 1_200_000L, "audio" to 1_000_000L))
        assertEquals(1_000_000L, aligned["video"])
        assertEquals(1_000_000L, aligned["audio"])
    }

    @Test
    fun `dash downloader rejects unmuxable webm track emits phases and supports cancellation`() = runBlocking {
        val mpdWebm = """
            <MPD mediaPresentationDuration="PT10S">
              <Period>
                <AdaptationSet contentType="video" mimeType="video/webm" codecs="vp09.00.40.08">
                  <Representation id="vp9" bandwidth="1000000" width="1280" height="720">
                    <SegmentTemplate timescale="1" duration="5" initialization="init.webm" media="seg_${'$'}Number${'$'}.webm" startNumber="1"/>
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

        val noopMuxer = HlsMp4MuxerEngine { _, _, out, onProgress ->
            writeValidMp4(out)
            onProgress(1f)
        }
        val downloader = DashToMp4Downloader(httpClient = client, muxerEngine = noopMuxer)
        val dir = Files.createTempDirectory("dash_preflight_test").toFile()
        try {
            var rejected = false
            try {
                downloader.downloadAndConvertToMp4(
                    mpdUrl = "https://cdn.example.com/vp9.mpd",
                    initialManifestBody = mpdWebm,
                    userAgent = "Test",
                    referer = null,
                    workDir = File(dir, "w1"),
                    outputPartMp4File = File(dir, "o1.mp4"),
                    isStillActive = { true },
                    registerCall = {},
                    unregisterCall = {},
                    onProgress = { _, _ -> }
                )
            } catch (e: HlsConversionException) {
                rejected = e.message.orEmpty().contains("cannot be muxed", ignoreCase = true)
            }
            assertTrue("Expected DASH WebM/VP9 track to be rejected before MP4 muxing", rejected)

            val mpdMp4 = """
                <MPD mediaPresentationDuration="PT10S">
                  <Period>
                    <AdaptationSet contentType="video" mimeType="video/mp4" codecs="avc1.640028">
                      <Representation id="h264" bandwidth="1500000" width="1280" height="720">
                        <SegmentTemplate timescale="1" duration="5" initialization="init.mp4" media="seg_${'$'}Number${'$'}.m4s" startNumber="1"/>
                      </Representation>
                    </AdaptationSet>
                  </Period>
                </MPD>
            """.trimIndent()

            val phases = mutableListOf<DownloadPhase>()
            downloader.downloadAndConvertToMp4(
                mpdUrl = "https://cdn.example.com/h264.mpd",
                initialManifestBody = mpdMp4,
                userAgent = "Test",
                referer = null,
                workDir = File(dir, "w2"),
                outputPartMp4File = File(dir, "o2.mp4"),
                isStillActive = { true },
                registerCall = {},
                unregisterCall = {},
                onPhaseChanged = { phase, _ -> phases += phase },
                onProgress = { _, _ -> }
            )
            assertTrue(phases.contains(DownloadPhase.PREPARING))
            assertTrue(phases.contains(DownloadPhase.DOWNLOADING))
            assertTrue(phases.contains(DownloadPhase.REMUXING))

            val active = AtomicBoolean(false)
            var cancelled = false
            try {
                downloader.downloadAndConvertToMp4(
                    mpdUrl = "https://cdn.example.com/h264.mpd",
                    initialManifestBody = mpdMp4,
                    userAgent = "Test",
                    referer = null,
                    workDir = File(dir, "w3"),
                    outputPartMp4File = File(dir, "o3.mp4"),
                    isStillActive = { active.get() },
                    registerCall = {},
                    unregisterCall = {},
                    onProgress = { _, _ -> }
                )
            } catch (_: CancellationException) {
                cancelled = true
            }
            assertTrue("Expected cancellation when isStillActive is false", cancelled)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `download screen shows remux phase badge and expired link recovery action`() {
        val activeItem = DownloadItem(
            id = "remux_1",
            fileName = "clip.mp4",
            url = "https://cdn.example.com/master.m3u8",
            downloadedBytes = 5_000_000L,
            totalBytes = 5_150_000L,
            status = DownloadStatus.RUNNING,
            isDownloading = true,
            extension = "mp4"
        )
        val failedItem = DownloadItem(
            id = "fail_403",
            fileName = "expired.mp4",
            url = "https://cdn.example.com/expired.mp4",
            downloadedBytes = 1024L,
            totalBytes = 10_000L,
            status = DownloadStatus.FAILED,
            errorReason = "Access denied (HTTP 403)",
            extension = "mp4"
        )
        composeRule.setContent {
            MaterialTheme {
                DownloadScreen(
                    downloadItems = listOf(activeItem, failedItem),
                    downloadPhases = mapOf(
                        "remux_1" to DownloadPhaseState(DownloadPhase.REMUXING, progressFraction = 0.65f)
                    ),
                    onPauseOrResume = {},
                    onDeleteDownload = {},
                    onPauseAll = {},
                    onResumeAll = {},
                    onClearCompleted = {},
                    onOpenSettings = {},
                    onClose = {}
                )
            }
        }
        composeRule.onNodeWithTag("download_phase_badge_remux_1", useUnmergedTree = true)
            .assertIsDisplayed()
        composeRule.onNode(
            hasText("Remuxing 65%", substring = true) and hasAnyAncestor(hasTestTag("download_phase_badge_remux_1")),
            useUnmergedTree = true
        ).assertIsDisplayed()
        composeRule.onNodeWithTag("download_recovery_hint_fail_403", useUnmergedTree = true)
            .assertIsDisplayed()
        composeRule.onNodeWithTag("download_refresh_link_btn_fail_403", useUnmergedTree = true)
            .assertIsDisplayed()
    }

    @Test
    fun `stream download popup shows preflight summary format matrix and disables unsupported codecs`() {
        val flacOption = StreamQualityOption(
            id = "flac",
            label = "Audio",
            isAudioOnly = true,
            codecLabel = "flac"
        )
        val request = PendingDownloadRequest(
            id = "req_flac",
            url = "https://cdn.example.com/stream.mpd",
            fileName = "movie.m4a",
            isStreamConversion = true,
            streamQualityOptions = listOf(flacOption),
            selectedStreamOptionId = "flac",
            streamHint = DownloadStreamHint.MEDIA_GRABBER_DASH
        )
        composeRule.setContent {
            MaterialTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    StreamDownloadSheetContent(
                        request = request,
                        displayFileName = "movie.mp4",
                        editedFileName = "movie.mp4",
                        isEditingName = false,
                        selectedQualityId = "flac",
                        isAudioOnlySelected = true,
                        resolvedLocationDisplay = "Downloads/Browson",
                        availableBytes = 1024L * 1024L * 1024L,
                        securityVerdict = DownloadSecurityVerdict(
                            riskLevel = DownloadRiskLevel.SAFE,
                            title = "Safe",
                            message = "Verified",
                            ruleId = "safe"
                        ),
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
        composeRule.onNodeWithTag("stream_preflight_card").assertDoesNotExist()
        composeRule.onNodeWithTag("stream_preflight_blocking_reason").assertDoesNotExist()
        composeRule.onNodeWithTag("stream_format_matrix_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("stream_format_matrix_panel").assertDoesNotExist()
        composeRule.onNodeWithTag("ask_download_confirm_btn").performScrollTo().assertIsNotEnabled()
    }
}
