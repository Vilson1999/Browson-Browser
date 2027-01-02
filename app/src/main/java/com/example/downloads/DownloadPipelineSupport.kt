package com.example.downloads

import android.os.StatFs
import com.example.model.DownloadItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.io.RandomAccessFile
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import javax.net.ssl.SSLException

/** Distinct lifecycle stages shown in the Download Manager so conversion never appears stuck. */
enum class DownloadPhase(val label: String, val isIndeterminateWhenZero: Boolean) {
    PREPARING("Preparing", true),
    DOWNLOADING("Downloading", false),
    REMUXING("Remuxing", true),
    SAVING("Saving", true),
    VERIFYING("Verifying", true)
}

data class DownloadPhaseState(
    val phase: DownloadPhase,
    val detail: String = "",
    val progressFraction: Float? = null,
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    fun displayLabel(): String {
        val pct = progressFraction?.let { (it.coerceIn(0f, 1f) * 100f).toInt() }
        return buildString {
            append(phase.label)
            if (pct != null && (phase == DownloadPhase.REMUXING || phase == DownloadPhase.DOWNLOADING)) {
                append(" ")
                append(pct)
                append("%")
            }
            if (detail.isNotBlank()) {
                append(" • ")
                append(detail)
            }
        }
    }
}

/** Thread-safe in-memory phase tracker (avoids breaking Room v5 schema migrations). */
object DownloadPhaseTracker {
    private val _phases = MutableStateFlow<Map<String, DownloadPhaseState>>(emptyMap())
    val phases: StateFlow<Map<String, DownloadPhaseState>> = _phases.asStateFlow()

    fun update(id: String, phase: DownloadPhase, detail: String = "", progressFraction: Float? = null) {
        _phases.update { current ->
            current + (id to DownloadPhaseState(phase = phase, detail = detail, progressFraction = progressFraction))
        }
    }

    fun get(id: String): DownloadPhaseState? = _phases.value[id]

    fun clear(id: String) {
        _phases.update { current -> if (id in current) current - id else current }
    }

    fun clearAll() {
        _phases.value = emptyMap()
    }
}

enum class DownloadFailureCategory {
    NETWORK,
    LINK_EXPIRED,
    LOW_STORAGE,
    UNSUPPORTED_MEDIA,
    VERIFICATION_FAILED,
    SERVER_ERROR,
    UNKNOWN
}

data class ClassifiedDownloadError(
    val category: DownloadFailureCategory,
    val summary: String,
    val recoveryHint: String,
    val canRefreshLink: Boolean = false,
    val canResume: Boolean = true
)

object DownloadErrorClassifier {
    fun classifyException(error: Throwable, httpCode: Int? = null): ClassifiedDownloadError {
        val raw = error.message.orEmpty()
        val lower = raw.lowercase(Locale.US)
        return when {
            lower.contains("enospc") ||
                lower.contains("no space") ||
                lower.contains("not enough storage") ||
                lower.contains("insufficient storage") ||
                lower.contains("disk full") -> ClassifiedDownloadError(
                category = DownloadFailureCategory.LOW_STORAGE,
                summary = raw.ifBlank { "Not enough storage space" }.take(80),
                recoveryHint = "Free up device storage space and retry.",
                canResume = true
            )
            httpCode in listOf(401, 403, 410) ||
                lower.contains("http 401") ||
                lower.contains("http 403") ||
                lower.contains("http 410") ||
                lower.contains("access denied") ||
                lower.contains("expired") ||
                lower.contains("signature") ||
                lower.contains("token") -> ClassifiedDownloadError(
                category = DownloadFailureCategory.LINK_EXPIRED,
                summary = raw.ifBlank { "Link expired or access denied" }.take(80),
                recoveryHint = "Refresh the download link from the source page to resume.",
                canRefreshLink = true,
                canResume = false
            )
            lower.contains("unsupported") ||
                lower.contains("cannot be muxed") ||
                lower.contains("drm") ||
                lower.contains("widevine") ||
                lower.contains("playready") ||
                lower.contains("fairplay") ||
                lower.contains("no supported video or audio") ||
                lower.contains("no playable media") ||
                lower.contains("codec") -> ClassifiedDownloadError(
                category = DownloadFailureCategory.UNSUPPORTED_MEDIA,
                summary = raw.ifBlank { "Unsupported media format or DRM" }.take(80),
                recoveryHint = "Try another quality option (H.264/AAC) or stream directly.",
                canResume = false
            )
            lower.contains("verification failed") ||
                lower.contains("corrupt") ||
                lower.contains("truncated") ||
                lower.contains("invalid mp4") ||
                lower.contains("missing moov") -> ClassifiedDownloadError(
                category = DownloadFailureCategory.VERIFICATION_FAILED,
                summary = raw.ifBlank { "File verification failed" }.take(80),
                recoveryHint = "Output file was incomplete or invalid. Retry the download.",
                canResume = false
            )
            error is UnknownHostException ||
                error is SocketTimeoutException ||
                error is ConnectException ||
                error is SSLException ||
                error is java.io.EOFException ||
                lower.contains("no internet") ||
                lower.contains("timed out") ||
                lower.contains("network") ||
                lower.contains("connection reset") ||
                lower.contains("connection aborted") ||
                lower.contains("unable to resolve host") -> ClassifiedDownloadError(
                category = DownloadFailureCategory.NETWORK,
                summary = raw.ifBlank { "Network connection interrupted" }.take(80),
                recoveryHint = "Check your internet connection and tap Retry to resume.",
                canResume = true
            )
            httpCode == 429 || (httpCode != null && httpCode in 500..599) ||
                lower.contains("http 429") ||
                lower.contains("http 50") ||
                lower.contains("gateway error") ||
                lower.contains("too many requests") -> ClassifiedDownloadError(
                category = DownloadFailureCategory.SERVER_ERROR,
                summary = raw.ifBlank { "Server temporarily unavailable" }.take(80),
                recoveryHint = "Wait a moment and retry; the server is busy or unreachable.",
                canResume = true
            )
            else -> ClassifiedDownloadError(
                category = DownloadFailureCategory.UNKNOWN,
                summary = raw.ifBlank { "Download failed" }.take(80),
                recoveryHint = "Tap Retry to resume, or refresh the link if it expired.",
                canResume = true
            )
        }
    }

    fun classifyItem(item: DownloadItem): ClassifiedDownloadError {
        val reason = item.errorReason.orEmpty()
        val classified = classifyException(RuntimeException(reason))
        return if (!item.recoveryHint.isNullOrBlank()) {
            classified.copy(recoveryHint = item.recoveryHint)
        } else {
            classified
        }
    }

    fun isLowStorageError(error: Throwable): Boolean =
        classifyException(error).category == DownloadFailureCategory.LOW_STORAGE
}

object StorageSpaceGuard {
    const val DEFAULT_SAFETY_RESERVE_BYTES: Long = 8L * 1024L * 1024L

    fun availableBytes(dir: File?): Long {
        if (dir == null) return Long.MAX_VALUE
        val probeDir = generateSequence(dir) { it.parentFile }.firstOrNull { it.exists() } ?: return Long.MAX_VALUE
        val statFsBytes = runCatching {
            val stat = StatFs(probeDir.absolutePath)
            stat.availableBytes
        }.getOrNull()
        if (statFsBytes != null && statFsBytes > 0L) return statFsBytes
        return runCatching { probeDir.usableSpace }.getOrDefault(Long.MAX_VALUE).let {
            if (it <= 0L) Long.MAX_VALUE else it
        }
    }

    fun hasEnoughSpace(
        targetDir: File?,
        requiredBytes: Long,
        safetyReserveBytes: Long = DEFAULT_SAFETY_RESERVE_BYTES,
        availableBytesOverride: Long? = null
    ): Boolean {
        if (requiredBytes <= 0L) return true
        val available = availableBytesOverride ?: availableBytes(targetDir)
        if (available == Long.MAX_VALUE) return true
        return available >= requiredBytes + safetyReserveBytes
    }
}

sealed class VerificationResult {
    data class Valid(val verifiedBytes: Long) : VerificationResult()
    data class Invalid(val reason: String, val category: DownloadFailureCategory = DownloadFailureCategory.VERIFICATION_FAILED) :
        VerificationResult()
}

object OutputFileVerifier {
    private const val MAX_HEADER_SCAN_BYTES = 1024 * 1024

    fun verifyFile(
        file: File,
        expectedMinBytes: Long = 1L,
        expectedExtension: String = "",
        expectedTotalBytes: Long = -1L,
        verifyContainerStructure: Boolean = true
    ): VerificationResult {
        if (!file.exists()) {
            return VerificationResult.Invalid("Output file is missing after saving")
        }
        val length = file.length()
        if (length < expectedMinBytes.coerceAtLeast(1L)) {
            return VerificationResult.Invalid("Output file is empty or incomplete ($length bytes)")
        }
        if (expectedTotalBytes > 0L && length < expectedTotalBytes) {
            return VerificationResult.Invalid(
                "File appears truncated (got $length of $expectedTotalBytes bytes)"
            )
        }
        val ext = expectedExtension.ifBlank { file.extension }.lowercase(Locale.US)
        if (verifyContainerStructure && (ext == "mp4" || ext == "m4a" || ext == "m4v" || ext == "mov")) {
            return verifyIsoBmff(file, length)
        }
        if (verifyContainerStructure && (ext == "webm" || ext == "mkv")) {
            return verifyWebm(file, length)
        }
        return VerificationResult.Valid(length)
    }

    /**
     * Verifies the 4-byte EBML magic header (`1A 45 DF A3`) for WebM/MKV containers
     * before marking a stream download DONE.
     */
    fun verifyWebm(file: File, fileLength: Long = file.length()): VerificationResult {
        if (fileLength < 16L) {
            return VerificationResult.Invalid(
                "Invalid WebM output (file too small: $fileLength bytes)",
                DownloadFailureCategory.UNSUPPORTED_MEDIA
            )
        }
        return runCatching {
            val magic = ByteArray(4)
            RandomAccessFile(file, "r").use { raf ->
                if (raf.read(magic) < 4) {
                    return@use VerificationResult.Invalid("Truncated WebM header")
                }
                val isEbml = (magic[0].toInt() and 0xFF) == 0x1A &&
                    (magic[1].toInt() and 0xFF) == 0x45 &&
                    (magic[2].toInt() and 0xFF) == 0xDF &&
                    (magic[3].toInt() and 0xFF) == 0xA3
                if (!isEbml) {
                    VerificationResult.Invalid(
                        "Invalid WebM header (missing EBML signature)",
                        DownloadFailureCategory.UNSUPPORTED_MEDIA
                    )
                } else {
                    VerificationResult.Valid(fileLength)
                }
            }
        }.getOrElse { err ->
            VerificationResult.Invalid("File verification failed: ${err.message ?: "I/O error"}")
        }
    }

    /**
     * Walks top-level ISO BMFF boxes to verify an `ftyp` header and at least one
     * `moov` (standard MP4) or `moof` (fragmented MP4) atom before marking DONE.
     */
    fun verifyIsoBmff(file: File, fileLength: Long = file.length()): VerificationResult {
        if (fileLength < 16L) {
            return VerificationResult.Invalid(
                "Invalid MP4 output (file too small: $fileLength bytes)",
                DownloadFailureCategory.UNSUPPORTED_MEDIA
            )
        }
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                var pos = 0L
                var sawFtyp = false
                var sawMoovOrMoof = false
                val header = ByteArray(8)
                var boxesChecked = 0
                while (pos + 8L <= fileLength && boxesChecked < 512) {
                    raf.seek(pos)
                    val read = raf.read(header)
                    if (read < 8) break
                    val size32 = ((header[0].toLong() and 0xFFL) shl 24) or
                        ((header[1].toLong() and 0xFFL) shl 16) or
                        ((header[2].toLong() and 0xFFL) shl 8) or
                        (header[3].toLong() and 0xFFL)
                    val boxType = String(header, 4, 4, Charsets.US_ASCII)
                    val boxSize = when {
                        size32 == 1L -> {
                            if (pos + 16L > fileLength) break
                            raf.readLong()
                        }
                        size32 == 0L -> fileLength - pos
                        else -> size32
                    }
                    if (boxSize < 8L || pos + boxSize > fileLength) {
                        if (sawFtyp && sawMoovOrMoof) break
                        return@use VerificationResult.Invalid("Truncated MP4 box '$boxType'")
                    }
                    when (boxType) {
                        "ftyp" -> sawFtyp = true
                        "moov", "moof" -> sawMoovOrMoof = true
                    }
                    if (sawFtyp && sawMoovOrMoof) break
                    pos += boxSize
                    boxesChecked++
                }
                when {
                    !sawFtyp -> VerificationResult.Invalid(
                        "Invalid MP4 header (missing ftyp box)",
                        DownloadFailureCategory.UNSUPPORTED_MEDIA
                    )
                    !sawMoovOrMoof -> VerificationResult.Invalid(
                        "Corrupt or incomplete MP4 (missing moov/moof metadata)"
                    )
                    else -> VerificationResult.Valid(fileLength)
                }
            }
        }.getOrElse { err ->
            VerificationResult.Invalid("File verification failed: ${err.message ?: "I/O error"}")
        }
    }

    /**
     * Atomically promotes [tempFile] to [targetFile] by writing to a sibling `.tmp` file
     * only when cross-filesystem copy is required, verifying size, and renaming into place.
     */
    fun promoteTempToFinal(tempFile: File, targetFile: File): Boolean {
        if (!tempFile.exists() || tempFile.length() <= 0L) return false
        val parent = targetFile.parentFile
        if (parent != null && !parent.exists() && !parent.mkdirs()) return false
        if (targetFile.exists()) {
            targetFile.delete()
        }
        if (tempFile.renameTo(targetFile)) {
            return targetFile.exists() && targetFile.length() > 0L
        }
        val staging = File(parent ?: tempFile.parentFile, "${targetFile.name}.saving.tmp")
        return try {
            if (staging.exists()) staging.delete()
            tempFile.inputStream().use { input ->
                staging.outputStream().use { output ->
                    val buf = ByteArray(128 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                    }
                    output.flush()
                }
            }
            if (staging.length() != tempFile.length()) {
                staging.delete()
                return false
            }
            val renamed = staging.renameTo(targetFile)
            if (!renamed) {
                staging.delete()
                return false
            }
            runCatching { tempFile.delete() }
            true
        } catch (_: Exception) {
            runCatching { staging.delete() }
            false
        }
    }

    /** Helper retained for quick MIME/magic inspection during diagnostics. */
    fun hasMp4Signature(file: File): Boolean {
        if (!file.exists() || file.length() < 12L) return false
        return runCatching {
            val buf = ByteArray(minOf(file.length(), MAX_HEADER_SCAN_BYTES.toLong()).toInt().coerceAtLeast(12))
            RandomAccessFile(file, "r").use { it.read(buf, 0, 12) }
            String(buf, 4, 4, Charsets.US_ASCII) == "ftyp"
        }.getOrDefault(false)
    }
}
