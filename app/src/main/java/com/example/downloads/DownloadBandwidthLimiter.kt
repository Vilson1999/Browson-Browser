package com.example.downloads

import kotlinx.coroutines.delay

/**
 * Shared token-bucket bandwidth pacer for downloads (0 bytes/sec = unlimited).
 * Enforces an aggregate speed cap across concurrent and multi-thread downloads
 * while yielding in short slices so pause/cancel and dynamic limit updates respond quickly.
 */
class DownloadBandwidthLimiter(
    initialKbps: Int = UNLIMITED_KBPS,
    private val nanoClock: () -> Long = { System.nanoTime() }
) {
    private val lock = Any()

    @Volatile
    private var bytesPerSecLimit: Long = kbpsToBytesPerSec(initialKbps)

    private var nextAvailableNanos: Long = nanoClock()

    fun setLimitKbps(kbps: Int) {
        val nextBytesPerSec = kbpsToBytesPerSec(kbps)
        synchronized(lock) {
            bytesPerSecLimit = nextBytesPerSec
            nextAvailableNanos = nanoClock()
        }
    }

    fun getLimitBytesPerSec(): Long = bytesPerSecLimit

    suspend fun acquire(bytes: Int) {
        if (bytes <= 0 || bytesPerSecLimit <= 0L) return
        val delayMs = reserveDelayMs(bytes)
        if (delayMs > 0L) {
            var remaining = delayMs
            while (remaining > 0L) {
                if (bytesPerSecLimit <= 0L) return
                val slice = minOf(remaining, 100L)
                delay(slice)
                remaining -= slice
            }
        }
    }

    internal fun reserveDelayMs(bytes: Int): Long {
        if (bytes <= 0) return 0L
        return synchronized(lock) {
            val rate = bytesPerSecLimit
            if (rate <= 0L) return@synchronized 0L
            val now = nanoClock()
            val minWindow = now - BURST_WINDOW_NANOS
            if (nextAvailableNanos < minWindow) {
                nextAvailableNanos = minWindow
            }
            val nanosForBytes = (bytes.toLong() * 1_000_000_000L) / rate
            val waitUntil = nextAvailableNanos
            nextAvailableNanos += nanosForBytes
            val waitNanos = waitUntil - now
            if (waitNanos > 1_000_000L) waitNanos / 1_000_000L else 0L
        }
    }

    companion object {
        const val UNLIMITED_KBPS = 0
        const val TURTLE_MODE_KBPS = 16
        const val MIN_SLIDER_LIMIT_KBPS = 64
        const val MAX_SLIDER_LIMIT_KBPS = 2048
        const val SLIDER_STEP_KBPS = 64
        const val DEFAULT_READ_CHUNK_BYTES = 64 * 1024
        const val FAST_READ_CHUNK_BYTES = 128 * 1024
        const val TURTLE_READ_CHUNK_BYTES = 2 * 1024
        private const val BURST_WINDOW_NANOS = 250_000_000L // 250 ms burst allowance
        val SPEED_LIMIT_OPTIONS_KBPS: List<Int> = listOf(0, 512, 1024, 2048, 5120, TURTLE_MODE_KBPS)
        val SETTINGS_SPEED_LIMIT_OPTIONS_KBPS: List<Int> = listOf(0, 64, 128, 256, 512, 1024, 2048)

        fun isTurtleModeKbps(kbps: Int): Boolean = kbps == TURTLE_MODE_KBPS

        fun readChunkBytes(turtleEnabled: Boolean): Int =
            if (turtleEnabled) TURTLE_READ_CHUNK_BYTES else DEFAULT_READ_CHUNK_BYTES

        fun readChunkBytes(turtleEnabled: Boolean, rateLimited: Boolean): Int = when {
            turtleEnabled -> TURTLE_READ_CHUNK_BYTES
            rateLimited -> DEFAULT_READ_CHUNK_BYTES
            else -> FAST_READ_CHUNK_BYTES
        }

        fun sanitizeKbps(kbps: Int): Int {
            if (kbps <= 0) return UNLIMITED_KBPS
            if (kbps == TURTLE_MODE_KBPS) return TURTLE_MODE_KBPS
            return kbps.coerceIn(MIN_SLIDER_LIMIT_KBPS, 102_400)
        }

        fun kbpsToBytesPerSec(kbps: Int): Long {
            val clean = sanitizeKbps(kbps)
            return if (clean <= 0) 0L else clean.toLong() * 1024L
        }

        fun formatLimitLabel(kbps: Int): String {
            val clean = sanitizeKbps(kbps)
            return when {
                clean <= 0 -> "Unlimited"
                clean == TURTLE_MODE_KBPS -> "Turtle Mode"
                clean >= 1024 && clean % 1024 == 0 -> "${clean / 1024} MB/s"
                clean >= 1024 -> String.format(java.util.Locale.US, "%.1f MB/s", clean / 1024.0)
                else -> "$clean KB/s"
            }
        }
    }
}
