package com.example.grabber.hls

import com.example.downloads.BrowserDownloadManager
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

object Aes128 {
    private val defaultClient by lazy {
        BrowserDownloadManager.defaultHttpClient().newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private const val MAX_CACHE_ENTRIES = 64
    private val keyCache = object : LinkedHashMap<String, ByteArray>(MAX_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ByteArray>?): Boolean =
            size > MAX_CACHE_ENTRIES
    }

    fun fetchKey(
        keyUrl: String,
        referer: String,
        userAgent: String,
        client: OkHttpClient = defaultClient,
        cookie: String? = null
    ): ByteArray {
        synchronized(keyCache) { keyCache[keyUrl] }?.let { return it }
        val reqBuilder = Request.Builder()
            .url(keyUrl)
            .header("User-Agent", userAgent)
        if (referer.isNotBlank()) {
            reqBuilder.header("Referer", referer)
        }
        if (!cookie.isNullOrBlank()) {
            reqBuilder.header("Cookie", cookie)
        }
        val fetched = client.newCall(reqBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("AES-128 key request failed (HTTP ${response.code})")
            }
            val bodyBytes = response.body?.bytes()
                ?: throw IOException("Empty AES-128 key response")
            if (bodyBytes.size != 16) {
                throw IOException("Invalid AES-128 key length (${bodyBytes.size} bytes)")
            }
            bodyBytes
        }
        synchronized(keyCache) {
            keyCache[keyUrl] = fetched
        }
        return fetched
    }

    /** IV: explicit EXT-X-KEY IV, else media sequence number as 128-bit big-endian. */
    fun ivFor(segment: HlsSegment): ByteArray {
        val explicit = segment.key?.iv
        if (explicit != null && explicit.isNotEmpty()) {
            if (explicit.size == 16) return explicit
            val padded = ByteArray(16)
            val copyLen = minOf(explicit.size, 16)
            System.arraycopy(explicit, explicit.size - copyLen, padded, 16 - copyLen, copyLen)
            return padded
        }
        return ByteArray(16).also { out ->
            var v = segment.sequence
            for (i in 15 downTo 8) {
                out[i] = (v and 0xFFL).toByte()
                v = v ushr 8
            }
        }
    }

    fun decrypt(data: ByteArray, key: ByteArray, iv: ByteArray): ByteArray {
        if (data.isEmpty()) return data
        val keySpec = SecretKeySpec(key, "AES")
        val ivSpec = IvParameterSpec(iv)
        return runCatching {
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding") // == PKCS7
            cipher.init(Cipher.DECRYPT_MODE, keySpec, ivSpec)
            cipher.doFinal(data)
        }.getOrElse {
            val cipher = Cipher.getInstance("AES/CBC/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, keySpec, ivSpec)
            val alignedLen = (data.size / 16) * 16
            if (alignedLen <= 0) data else cipher.doFinal(data, 0, alignedLen)
        }
    }

    fun clearCache() {
        synchronized(keyCache) {
            keyCache.clear()
        }
    }
}
