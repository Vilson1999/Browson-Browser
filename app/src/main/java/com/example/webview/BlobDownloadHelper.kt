package com.example.webview

import android.util.Base64
import com.example.downloads.DownloadMetadataUtils
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class CompletedBlobTransfer(
    val tempFile: File,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val sourceUrl: String
)

object BlobDownloadHelper {
    const val MAX_CHUNKED_BLOB_BYTES = 256L * 1024L * 1024L
    const val MAX_SINGLE_DATA_URI_BYTES = 6L * 1024L * 1024L
    const val CHUNK_SLICE_BYTES = 192 * 1024 // 192 KB raw -> ~256 KB base64 per message
    internal const val STALE_TRANSFER_TTL_MS = 5L * 60L * 1000L
    private const val BLOB_CACHE_DIR_NAME = "blob_downloads"

    const val MSE_BLOB_ERROR_MESSAGE =
        "Streamed video blob URLs cannot be downloaded directly — use the .m3u8/.mpd stream link instead."
    const val GENERIC_BLOB_ERROR_MESSAGE =
        "Could not save this browser blob. If it is an image, long-press it and choose Download image."

    fun selectBestFallbackMedia(items: List<SniffedMediaItem>): SniffedMediaItem? {
        val candidates = items.filter { item ->
            val u = item.url.trim()
            (u.startsWith("http://", ignoreCase = true) || u.startsWith("https://", ignoreCase = true)) &&
                !item.isDrmProtected &&
                (item.kind == SniffedMediaKind.STREAM || item.kind == SniffedMediaKind.VIDEO)
        }
        if (candidates.isEmpty()) return null
        return candidates.firstOrNull { it.kind == SniffedMediaKind.STREAM && !it.isVariantPlaylist }
            ?: candidates.firstOrNull { it.kind == SniffedMediaKind.STREAM }
            ?: candidates.maxByOrNull { it.sizeBytes ?: 0L }
    }

    private val TRANSFER_ID_REGEX = Regex("^[A-Za-z0-9_-]{4,64}$")

    fun sanitizeTransferId(raw: String?): String? {
        val clean = raw?.trim().orEmpty()
        return clean.takeIf { TRANSFER_ID_REGEX.matches(it) }
    }

    fun blobDownloadsDir(cacheDir: File): File =
        File(cacheDir, BLOB_CACHE_DIR_NAME).apply { mkdirs() }

    fun isInsideBlobDownloadsDir(cacheDir: File, candidate: File): Boolean {
        val rootPath = runCatching { File(cacheDir, BLOB_CACHE_DIR_NAME).canonicalPath }.getOrNull() ?: return false
        val filePath = runCatching { candidate.canonicalPath }.getOrNull() ?: return false
        return filePath.startsWith(rootPath + File.separator)
    }

    fun safeDeleteTempFile(cacheDir: File, filePath: String?) {
        val clean = filePath?.trim().orEmpty()
        if (clean.isEmpty()) return
        val file = File(clean)
        if (isInsideBlobDownloadsDir(cacheDir, file)) {
            runCatching { file.delete() }
        }
    }

    fun detectMimeTypeFromMagicBytes(header: ByteArray, length: Int = header.size): String? {
        if (length < 4) return null
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (length >= 8 &&
            header[0] == 0x89.toByte() && header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() && header[3] == 0x47.toByte() &&
            header[4] == 0x0D.toByte() && header[5] == 0x0A.toByte() &&
            header[6] == 0x1A.toByte() && header[7] == 0x0A.toByte()
        ) return "image/png"
        // JPEG: FF D8 FF
        if (header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()) {
            return "image/jpeg"
        }
        // GIF: GIF87a / GIF89a
        if (length >= 6 &&
            header[0] == 'G'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == '8'.code.toByte() &&
            (header[4] == '7'.code.toByte() || header[4] == '9'.code.toByte()) &&
            header[5] == 'a'.code.toByte()
        ) return "image/gif"
        // WebP: RIFF....WEBP
        if (length >= 12 &&
            header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == 'F'.code.toByte() &&
            header[8] == 'W'.code.toByte() && header[9] == 'E'.code.toByte() &&
            header[10] == 'B'.code.toByte() && header[11] == 'P'.code.toByte()
        ) return "image/webp"
        // BMP: BM
        if (header[0] == 'B'.code.toByte() && header[1] == 'M'.code.toByte()) {
            return "image/bmp"
        }
        // PDF: %PDF-
        if (length >= 5 &&
            header[0] == '%'.code.toByte() && header[1] == 'P'.code.toByte() &&
            header[2] == 'D'.code.toByte() && header[3] == 'F'.code.toByte() &&
            header[4] == '-'.code.toByte()
        ) return "application/pdf"
        // ZIP / Office XML: PK 03 04
        if (header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte() &&
            header[2] == 0x03.toByte() && header[3] == 0x04.toByte()
        ) return "application/zip"
        // MP4 / MOV / HEIF / AVIF: ....ftyp
        if (length >= 12 &&
            header[4] == 'f'.code.toByte() && header[5] == 't'.code.toByte() &&
            header[6] == 'y'.code.toByte() && header[7] == 'p'.code.toByte()
        ) {
            val brand = String(header, 8, 4, Charsets.US_ASCII).lowercase(Locale.US)
            return when {
                brand.startsWith("avif") || brand.startsWith("avis") -> "image/avif"
                brand.startsWith("heic") || brand.startsWith("heix") || brand.startsWith("hevc") -> "image/heic"
                brand.startsWith("m4a") -> "audio/mp4"
                else -> "video/mp4"
            }
        }
        // WebM / MKV EBML: 1A 45 DF A3
        if (header[0] == 0x1A.toByte() && header[1] == 0x45.toByte() &&
            header[2] == 0xDF.toByte() && header[3] == 0xA3.toByte()
        ) return "video/webm"
        return null
    }

    fun detectMimeTypeFromFile(file: File): String? {
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        return runCatching {
            val buf = ByteArray(16)
            val read = FileInputStream(file).use { it.read(buf) }
            if (read > 0) detectMimeTypeFromMagicBytes(buf, read) else null
        }.getOrNull()
    }

    fun isGenericMimeType(mime: String?): Boolean {
        val clean = mime?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        return clean.isEmpty() ||
            clean == "*/*" ||
            clean == "application/octet-stream" ||
            clean == "binary/octet-stream"
    }

    fun resolveBlobMimeAndFileName(
        rawFileName: String?,
        declaredMime: String?,
        detectedMagicMime: String?
    ): Pair<String, String> {
        val resolvedMime = when {
            !isGenericMimeType(declaredMime) -> declaredMime!!.substringBefore(';').trim().lowercase(Locale.US)
            !detectedMagicMime.isNullOrBlank() -> detectedMagicMime
            else -> "application/octet-stream"
        }
        val expectedExt = DownloadMetadataUtils.extensionForMimeType(resolvedMime)
        val cleanedName = rawFileName?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.let(DownloadMetadataUtils::sanitizeDownloadFileName)
            ?.takeIf { it.isNotBlank() }

        val finalName = when {
            cleanedName == null -> {
                val ext = expectedExt?.let { ".$it" } ?: ".bin"
                "download_${System.currentTimeMillis()}$ext"
            }
            cleanedName.endsWith(".bin", ignoreCase = true) && !expectedExt.isNullOrBlank() -> {
                cleanedName.dropLast(4).ifBlank { "download_${System.currentTimeMillis()}" } + ".$expectedExt"
            }
            !cleanedName.contains('.') && !expectedExt.isNullOrBlank() -> {
                "$cleanedName.$expectedExt"
            }
            else -> cleanedName
        }
        return resolvedMime to finalName
    }

    fun decodeBase64Chunk(rawChunk: String): ByteArray {
        val clean = rawChunk.trim()
        if (clean.isEmpty()) return ByteArray(0)
        val commaIdx = clean.indexOf(',')
        val payload = if (clean.startsWith("data:", ignoreCase = true) && commaIdx >= 0) {
            clean.substring(commaIdx + 1)
        } else {
            clean
        }
        return Base64.decode(payload, Base64.DEFAULT)
    }

    fun buildDocumentStartBlobHookJs(): String = """
        (function() {
            if (window.__browsonBlobHookInstalled) return;
            window.__browsonBlobHookInstalled = true;
            var MAX_ENTRIES = 32;
            var MAX_AGE_MS = 10 * 60 * 1000;
            var REVOKE_GRACE_MS = 90 * 1000;
            var cache = Object.create(null);
            var order = [];
            var mseUrls = Object.create(null);
            var activeDownloads = Object.create(null);

            function pruneCache() {
                var now = Date.now();
                while (order.length > MAX_ENTRIES) {
                    var oldest = order.shift();
                    if (oldest && (!cache[oldest] || !cache[oldest].pinned)) {
                        delete cache[oldest];
                    }
                }
                for (var i = order.length - 1; i >= 0; i--) {
                    var key = order[i];
                    var entry = cache[key];
                    if (!entry || (!entry.pinned && (now - entry.createdAt > MAX_AGE_MS))) {
                        delete cache[key];
                        order.splice(i, 1);
                    }
                }
            }

            function recordBlob(url, obj) {
                if (typeof url !== 'string' || url.indexOf('blob:') !== 0) return;
                try {
                    if (typeof MediaSource !== 'undefined' && obj instanceof MediaSource) {
                        mseUrls[url] = true;
                        return;
                    }
                } catch (_) {}
                try {
                    var isBlob = (typeof Blob !== 'undefined' && obj instanceof Blob);
                    if (!isBlob) return;
                    if (!cache[url]) {
                        order.push(url);
                    }
                    cache[url] = {
                        blob: obj,
                        mime: String(obj.type || ''),
                        name: (typeof File !== 'undefined' && obj instanceof File && obj.name) ? String(obj.name) : '',
                        size: Number(obj.size || 0),
                        createdAt: Date.now(),
                        pinned: false,
                        revoked: false
                    };
                    pruneCache();
                } catch (_) {}
            }

            function recordAnchorMeta(anchor) {
                try {
                    if (!anchor) return;
                    var href = anchor.href || (anchor.getAttribute && anchor.getAttribute('href')) || '';
                    if (typeof href !== 'string' || href.indexOf('blob:') !== 0) return;
                    var dlName = anchor.getAttribute ? (anchor.getAttribute('download') || anchor.download || '') : (anchor.download || '');
                    if (!cache[href]) {
                        cache[href] = {
                            blob: null,
                            mime: '',
                            name: '',
                            size: 0,
                            createdAt: Date.now(),
                            pinned: true,
                            revoked: false
                        };
                        order.push(href);
                    } else {
                        cache[href].pinned = true;
                        cache[href].createdAt = Date.now();
                    }
                    if (dlName && typeof dlName === 'string') {
                        cache[href].name = dlName.trim();
                    }
                } catch (_) {}
            }

            window.__browsonBlobCache = cache;
            window.__browsonMseBlobs = mseUrls;
            window.__browsonActiveBlobDownloads = activeDownloads;

            window.__browsonResolveBlobEntry = function(blobUrl) {
                var entry = cache[blobUrl];
                if (entry) return entry;
                return null;
            };

            try {
                if (window.URL && typeof window.URL.createObjectURL === 'function') {
                    var origCreate = window.URL.createObjectURL;
                    window.URL.createObjectURL = function(obj) {
                        var url = origCreate.apply(this, arguments);
                        recordBlob(url, obj);
                        return url;
                    };
                }
            } catch (_) {}

            try {
                if (window.URL && typeof window.URL.revokeObjectURL === 'function') {
                    var origRevoke = window.URL.revokeObjectURL;
                    window.URL.revokeObjectURL = function(url) {
                        try {
                            if (typeof url === 'string' && cache[url]) {
                                cache[url].revoked = true;
                                var capturedUrl = url;
                                var capturedEntry = cache[capturedUrl];
                                setTimeout(function() {
                                    if (cache[capturedUrl] === capturedEntry && !activeDownloads[capturedUrl]) {
                                        delete cache[capturedUrl];
                                    }
                                }, REVOKE_GRACE_MS);
                            }
                        } catch (_) {}
                        return origRevoke.apply(this, arguments);
                    };
                }
            } catch (_) {}

            try {
                if (typeof HTMLAnchorElement !== 'undefined' && HTMLAnchorElement.prototype && typeof HTMLAnchorElement.prototype.click === 'function') {
                    var origClick = HTMLAnchorElement.prototype.click;
                    HTMLAnchorElement.prototype.click = function() {
                        recordAnchorMeta(this);
                        return origClick.apply(this, arguments);
                    };
                }
            } catch (_) {}

            try {
                document.addEventListener('click', function(ev) {
                    var el = ev && ev.target;
                    while (el && el.tagName !== 'A') {
                        el = el.parentElement;
                    }
                    if (el && el.tagName === 'A') {
                        recordAnchorMeta(el);
                    }
                }, true);
            } catch (_) {}
        })();
    """.trimIndent()

    fun buildBlobDownloadJs(
        blobUrl: String,
        fileName: String,
        mimeType: String
    ): String {
        val escapedUrl = JSONObject.quote(blobUrl)
        val escapedName = JSONObject.quote(fileName)
        val escapedMime = JSONObject.quote(mimeType)
        val maxBytes = MAX_CHUNKED_BLOB_BYTES
        val chunkBytes = CHUNK_SLICE_BYTES
        return """
            (function() {
                var targetUrl = $escapedUrl;
                var defaultName = $escapedName;
                var defaultMime = $escapedMime;
                var MAX_BYTES = $maxBytes;
                var CHUNK_BYTES = $chunkBytes;
                var mseErrorMsg = ${JSONObject.quote(MSE_BLOB_ERROR_MESSAGE)};
                var genericErrorMsg = ${JSONObject.quote(GENERIC_BLOB_ERROR_MESSAGE)};

                var activeMap = window.__browsonActiveBlobDownloads || Object.create(null);
                window.__browsonActiveBlobDownloads = activeMap;
                var nowTs = Date.now();
                if (activeMap[targetUrl] && (nowTs - activeMap[targetUrl]) < 1200) {
                    return;
                }
                activeMap[targetUrl] = nowTs;

                function cleanupActive() {
                    try { delete activeMap[targetUrl]; } catch (_) {}
                }

                function postBridge(obj) {
                    if (window.BrowsonSecureBridge && typeof window.BrowsonSecureBridge.postMessage === 'function') {
                        window.BrowsonSecureBridge.postMessage(JSON.stringify(obj));
                        return true;
                    }
                    return false;
                }

                function sendStart(transferId, name, mime, totalSize, totalChunks) {
                    if (postBridge({
                        type: 'blob_start',
                        transferId: transferId,
                        fileName: name,
                        mimeType: mime,
                        totalSize: totalSize,
                        totalChunks: totalChunks
                    })) return true;
                    if (window.BrowsonBlobBridge && typeof window.BrowsonBlobBridge.onBlobStart === 'function') {
                        window.BrowsonBlobBridge.onBlobStart(transferId, name, mime, totalSize);
                        return true;
                    }
                    return false;
                }

                function sendChunk(transferId, index, base64Chunk) {
                    if (postBridge({
                        type: 'blob_chunk',
                        transferId: transferId,
                        index: index,
                        chunk: base64Chunk
                    })) return true;
                    if (window.BrowsonBlobBridge && typeof window.BrowsonBlobBridge.onBlobChunk === 'function') {
                        window.BrowsonBlobBridge.onBlobChunk(transferId, index, base64Chunk);
                        return true;
                    }
                    return false;
                }

                function sendEnd(transferId, name, mime) {
                    if (postBridge({
                        type: 'blob_end',
                        transferId: transferId,
                        fileName: name,
                        mimeType: mime
                    })) return true;
                    if (window.BrowsonBlobBridge && typeof window.BrowsonBlobBridge.onBlobEnd === 'function') {
                        window.BrowsonBlobBridge.onBlobEnd(transferId, name, mime);
                        return true;
                    }
                    return false;
                }

                function sendAbort(transferId, reason) {
                    if (postBridge({
                        type: 'blob_abort',
                        transferId: transferId,
                        reason: reason || ''
                    })) return;
                    if (window.BrowsonBlobBridge && typeof window.BrowsonBlobBridge.onBlobAbort === 'function') {
                        window.BrowsonBlobBridge.onBlobAbort(transferId, reason || '');
                    }
                }

                function isVideoHint() {
                    try {
                        var m = String(defaultMime || '').toLowerCase();
                        if (m.indexOf('video/') === 0 || m.indexOf('mpegurl') >= 0 || m.indexOf('dash+xml') >= 0) return true;
                        var n = String(defaultName || '').toLowerCase();
                        if (/\.(mp4|webm|mkv|mov|m4v|ts|m3u8|mpd)(\?|$)/.test(n)) return true;
                        var vids = document.querySelectorAll('video');
                        for (var i = 0; i < vids.length; i++) {
                            if (vids[i].currentSrc === targetUrl || vids[i].src === targetUrl) return true;
                        }
                    } catch (_) {}
                    return false;
                }

                function sendErr(msg) {
                    cleanupActive();
                    var mseFlag = isMseBlob();
                    var videoFlag = mseFlag || isVideoHint();
                    if (postBridge({ type: 'blob_error', message: msg, isMse: mseFlag, isVideo: videoFlag })) return;
                    if (window.BrowsonBlobBridge && typeof window.BrowsonBlobBridge.onBlobError === 'function') {
                        window.BrowsonBlobBridge.onBlobError(msg);
                    }
                }

                function sendFallbackUrl(url, name, mime) {
                    cleanupActive();
                    if (postBridge({
                        type: 'blob_fallback_url',
                        url: url,
                        fileName: name,
                        mimeType: mime
                    })) return true;
                    if (window.BrowsonBlobBridge && typeof window.BrowsonBlobBridge.onBlobFallbackUrl === 'function') {
                        window.BrowsonBlobBridge.onBlobFallbackUrl(url, name, mime);
                        return true;
                    }
                    return false;
                }

                function cachedEntry() {
                    try {
                        if (typeof window.__browsonResolveBlobEntry === 'function') {
                            return window.__browsonResolveBlobEntry(targetUrl);
                        }
                        if (window.__browsonBlobCache && window.__browsonBlobCache[targetUrl]) {
                            return window.__browsonBlobCache[targetUrl];
                        }
                    } catch (_) {}
                    return null;
                }

                function isMseBlob() {
                    try {
                        return !!(window.__browsonMseBlobs && window.__browsonMseBlobs[targetUrl]);
                    } catch (_) {
                        return false;
                    }
                }

                function resolveFinalName(entry, blobMime) {
                    var capturedName = (entry && entry.name) ? String(entry.name).trim() : '';
                    if (capturedName) return capturedName;
                    return defaultName;
                }

                function resolveFinalMime(entry, blob) {
                    var bType = (blob && blob.type) ? String(blob.type).trim() : '';
                    if (bType && bType !== 'application/octet-stream') return bType;
                    if (entry && entry.mime && entry.mime !== 'application/octet-stream') return String(entry.mime).trim();
                    if (defaultMime && defaultMime !== 'application/octet-stream') return defaultMime;
                    return bType || defaultMime || '';
                }

                function transferBlob(blob, entry) {
                    if (!blob || !blob.size || blob.size <= 0) {
                        sendErr(isMseBlob() ? mseErrorMsg : genericErrorMsg);
                        return;
                    }
                    if (blob.size > MAX_BYTES) {
                        if ((isMseBlob() || isVideoHint()) && tryVideoFallback(entry)) return;
                        sendErr('File exceeds ' + Math.round(MAX_BYTES / (1024 * 1024)) + ' MB browser export limit.');
                        return;
                    }
                    var resolvedName = resolveFinalName(entry, blob);
                    var resolvedMime = resolveFinalMime(entry, blob);
                    var totalSize = blob.size;
                    var totalChunks = Math.ceil(totalSize / CHUNK_BYTES);
                    var transferId = 'b_' + Date.now().toString(36) + '_' + Math.random().toString(36).slice(2, 10);

                    if (!sendStart(transferId, resolvedName, resolvedMime, totalSize, totalChunks)) {
                        // Legacy single-shot fallback if chunk methods are absent
                        var singleReader = new FileReader();
                        singleReader.onerror = function() {
                            sendErr(genericErrorMsg);
                        };
                        singleReader.onloadend = function() {
                            cleanupActive();
                            if (typeof singleReader.result === 'string' &&
                                window.BrowsonBlobBridge &&
                                typeof window.BrowsonBlobBridge.onBlobData === 'function') {
                                window.BrowsonBlobBridge.onBlobData(singleReader.result, resolvedName, resolvedMime);
                            } else {
                                sendErr(genericErrorMsg);
                            }
                        };
                        singleReader.readAsDataURL(blob);
                        return;
                    }

                    var chunkIndex = 0;
                    function sendNext() {
                        var offset = chunkIndex * CHUNK_BYTES;
                        if (offset >= totalSize) {
                            cleanupActive();
                            if (!sendEnd(transferId, resolvedName, resolvedMime)) {
                                sendErr(genericErrorMsg);
                            }
                            return;
                        }
                        var end = Math.min(offset + CHUNK_BYTES, totalSize);
                        var slice = blob.slice(offset, end);
                        var reader = new FileReader();
                        reader.onerror = function() {
                            sendAbort(transferId, 'read_error');
                            sendErr(genericErrorMsg);
                        };
                        reader.onloadend = function() {
                            var res = reader.result;
                            if (typeof res !== 'string') {
                                sendAbort(transferId, 'invalid_chunk');
                                sendErr(genericErrorMsg);
                                return;
                            }
                            var comma = res.indexOf(',');
                            var b64 = comma >= 0 ? res.slice(comma + 1) : res;
                            if (!sendChunk(transferId, chunkIndex, b64)) {
                                sendAbort(transferId, 'bridge_missing');
                                sendErr(genericErrorMsg);
                                return;
                            }
                            chunkIndex++;
                            if (chunkIndex < totalChunks) {
                                setTimeout(sendNext, 0);
                            } else {
                                cleanupActive();
                                sendEnd(transferId, resolvedName, resolvedMime);
                            }
                        };
                        reader.readAsDataURL(slice);
                    }
                    sendNext();
                }

                function tryCanvasFromImg(entry) {
                    try {
                        var imgs = document.querySelectorAll('img');
                        var matchedImg = null;
                        for (var i = 0; i < imgs.length; i++) {
                            var img = imgs[i];
                            if ((img.currentSrc === targetUrl || img.src === targetUrl) &&
                                img.complete && img.naturalWidth > 0 && img.naturalHeight > 0) {
                                matchedImg = img;
                                break;
                            }
                        }
                        if (!matchedImg) return false;
                        var canvas = document.createElement('canvas');
                        canvas.width = matchedImg.naturalWidth;
                        canvas.height = matchedImg.naturalHeight;
                        var ctx = canvas.getContext('2d');
                        if (!ctx) return false;
                        ctx.drawImage(matchedImg, 0, 0);
                        canvas.toBlob(function(pngBlob) {
                            if (pngBlob && pngBlob.size > 0) {
                                transferBlob(pngBlob, entry);
                            } else {
                                tryHttpImageFallback(entry);
                            }
                        }, 'image/png');
                        return true;
                    } catch (_) {
                        return false;
                    }
                }

                function inferVideoMime(url) {
                    var low = String(url || '').toLowerCase();
                    if (/\.m3u8(\?|$)/.test(low)) return 'application/vnd.apple.mpegurl';
                    if (/\.mpd(\?|$)/.test(low)) return 'application/dash+xml';
                    if (/\.webm(\?|$)/.test(low)) return 'video/webm';
                    if (/\.mkv(\?|$)/.test(low)) return 'video/x-matroska';
                    if (/\.mov(\?|$)/.test(low)) return 'video/quicktime';
                    return 'video/mp4';
                }

                function isDirectVideoOrManifestUrl(url) {
                    if (!url || typeof url !== 'string' || !/^https?:\/\//i.test(url)) return false;
                    var low = url.toLowerCase();
                    if (/(\/seg[-_]|\/chunk[-_]|\/frag[-_]|\.m4s(\?|$)|\.ts(\?|$))/i.test(low)) return false;
                    return /\.(m3u8|mpd|mp4|webm|mkv|mov)(\?|#|$)/i.test(low);
                }

                function tryVideoFallback(entry) {
                    if (!isMseBlob() && !isVideoHint()) return false;
                    try {
                        var vids = document.querySelectorAll('video');
                        var matched = null;
                        for (var i = 0; i < vids.length; i++) {
                            var v = vids[i];
                            if (v.currentSrc === targetUrl || v.src === targetUrl) {
                                matched = v;
                                break;
                            }
                        }
                        if (!matched && (isMseBlob() || isVideoHint()) && vids.length === 1) {
                            matched = vids[0];
                        }
                        if (matched) {
                            var sources = matched.querySelectorAll ? matched.querySelectorAll('source') : [];
                            for (var s = 0; s < sources.length; s++) {
                                var srcAttr = String(sources[s].getAttribute('src') || sources[s].src || '').trim();
                                if (/^https?:\/\//i.test(srcAttr)) {
                                    var sName = resolveFinalName(entry, null);
                                    if (sendFallbackUrl(srcAttr, sName, inferVideoMime(srcAttr))) return true;
                                }
                            }
                            var attrs = ['data-src', 'data-url', 'data-file', 'data-video-url', 'data-hls'];
                            var targets = [matched, matched.parentElement];
                            for (var t = 0; t < targets.length; t++) {
                                var node = targets[t];
                                if (!node || !node.getAttribute) continue;
                                for (var a = 0; a < attrs.length; a++) {
                                    var val = String(node.getAttribute(attrs[a]) || '').trim();
                                    if (/^https?:\/\//i.test(val)) {
                                        var dName = resolveFinalName(entry, null);
                                        if (sendFallbackUrl(val, dName, inferVideoMime(val))) return true;
                                    }
                                }
                            }
                        }
                        if (window.performance && typeof window.performance.getEntriesByType === 'function') {
                            var perfEntries = window.performance.getEntriesByType('resource') || [];
                            var manifestUrl = '';
                            var directVideoUrl = '';
                            for (var p = perfEntries.length - 1; p >= 0; p--) {
                                var rUrl = String((perfEntries[p] && perfEntries[p].name) || '').trim();
                                if (!isDirectVideoOrManifestUrl(rUrl)) continue;
                                if (!manifestUrl && /\.(m3u8|mpd)(\?|#|$)/i.test(rUrl)) {
                                    manifestUrl = rUrl;
                                    break;
                                }
                                if (!directVideoUrl) {
                                    directVideoUrl = rUrl;
                                }
                            }
                            var bestUrl = manifestUrl || directVideoUrl;
                            if (bestUrl) {
                                var pName = resolveFinalName(entry, null);
                                if (sendFallbackUrl(bestUrl, pName, inferVideoMime(bestUrl))) return true;
                            }
                        }
                    } catch (_) {}
                    return false;
                }

                function tryHttpImageFallback(entry) {
                    if ((isMseBlob() || isVideoHint()) && tryVideoFallback(entry)) return true;
                    try {
                        var host = String(location.hostname || '').toLowerCase();
                        var isGemini = host === 'gemini.google.com' || host.endsWith('.gemini.google.com');
                        var imgs = document.querySelectorAll('img');
                        var bestImg = null;
                        var bestArea = 0;
                        for (var i = 0; i < imgs.length; i++) {
                            var img = imgs[i];
                            var src = String(img.currentSrc || img.src || '').trim();
                            if (!src || src.indexOf('http') !== 0) continue;
                            var w = img.naturalWidth || 0;
                            var h = img.naturalHeight || 0;
                            if (isGemini && /googleusercontent\.com|ggpht\.com/i.test(src) && w >= 256 && h >= 256) {
                                var area = w * h;
                                if (area > bestArea) {
                                    bestArea = area;
                                    bestImg = img;
                                }
                            }
                        }
                        if (bestImg) {
                            var fallbackUrl = String(bestImg.currentSrc || bestImg.src || '').trim();
                            var name = resolveFinalName(entry, null);
                            if (sendFallbackUrl(fallbackUrl, name, 'image/png')) {
                                return true;
                            }
                        }
                    } catch (_) {}
                    sendErr(isMseBlob() ? mseErrorMsg : genericErrorMsg);
                    return false;
                }

                function tryXhr(entry) {
                    try {
                        var xhr = new XMLHttpRequest();
                        xhr.open('GET', targetUrl, true);
                        xhr.responseType = 'blob';
                        xhr.onload = function() {
                            if ((xhr.status === 0 || (xhr.status >= 200 && xhr.status < 300)) &&
                                xhr.response && xhr.response.size > 0) {
                                transferBlob(xhr.response, entry);
                            } else if (!tryCanvasFromImg(entry)) {
                                tryHttpImageFallback(entry);
                            }
                        };
                        xhr.onerror = function() {
                            if (!tryCanvasFromImg(entry)) {
                                tryHttpImageFallback(entry);
                            }
                        };
                        xhr.send();
                    } catch (_) {
                        if (!tryCanvasFromImg(entry)) {
                            tryHttpImageFallback(entry);
                        }
                    }
                }

                var entry = cachedEntry();
                if (entry && entry.blob && entry.blob.size > 0) {
                    transferBlob(entry.blob, entry);
                    return;
                }

                if (isMseBlob()) {
                    if (!tryVideoFallback(entry)) {
                        sendErr(mseErrorMsg);
                    }
                    return;
                }

                try {
                    fetch(targetUrl).then(function(r) {
                        if (!r || !r.ok) {
                            throw new Error('fetch_status_' + (r ? r.status : 'none'));
                        }
                        return r.blob();
                    }).then(function(blob) {
                        if (blob && blob.size > 0) {
                            transferBlob(blob, entry);
                        } else {
                            tryXhr(entry);
                        }
                    }).catch(function() {
                        tryXhr(entry);
                    });
                } catch (_) {
                    tryXhr(entry);
                }
            })();
        """.trimIndent()
    }
}

class BlobTransferStore(
    private val cacheDir: File,
    private val maxBytes: Long = BlobDownloadHelper.MAX_CHUNKED_BLOB_BYTES
) {
    private class ActiveTransfer(
        val id: String,
        val tempFile: File,
        val output: BufferedOutputStream,
        var fileName: String,
        var mimeType: String,
        val sourceUrl: String,
        val expectedBytes: Long,
        var writtenBytes: Long = 0L,
        val createdAtMs: Long = System.currentTimeMillis()
    )

    private val lock = Any()
    private val transfers = ConcurrentHashMap<String, ActiveTransfer>()

    fun start(
        transferId: String?,
        fileName: String?,
        mimeType: String?,
        sourceUrl: String?,
        expectedBytes: Long
    ): String? {
        cleanupStale()
        val id = BlobDownloadHelper.sanitizeTransferId(transferId) ?: return null
        if (expectedBytes > maxBytes) return null
        val dir = BlobDownloadHelper.blobDownloadsDir(cacheDir)
        val tempFile = File(dir, "$id.tmp")
        return synchronized(lock) {
            abortLocked(id)
            runCatching {
                val out = BufferedOutputStream(FileOutputStream(tempFile, false), 64 * 1024)
                transfers[id] = ActiveTransfer(
                    id = id,
                    tempFile = tempFile,
                    output = out,
                    fileName = fileName?.trim()?.take(180).orEmpty(),
                    mimeType = mimeType?.trim()?.take(96).orEmpty(),
                    sourceUrl = sourceUrl?.trim()?.take(512).orEmpty(),
                    expectedBytes = expectedBytes.coerceAtLeast(0L)
                )
                id
            }.getOrNull()
        }
    }

    fun appendChunk(transferId: String?, rawBase64Chunk: String?): Boolean {
        val id = BlobDownloadHelper.sanitizeTransferId(transferId) ?: return false
        val chunkStr = rawBase64Chunk ?: return false
        if (chunkStr.isEmpty()) return true
        val bytes = runCatching { BlobDownloadHelper.decodeBase64Chunk(chunkStr) }.getOrNull()
            ?: run {
                abort(id)
                return false
            }
        return synchronized(lock) {
            val active = transfers[id] ?: return@synchronized false
            val nextTotal = active.writtenBytes + bytes.size.toLong()
            if (nextTotal > maxBytes) {
                abortLocked(id)
                return@synchronized false
            }
            runCatching {
                active.output.write(bytes)
                active.writtenBytes = nextTotal
                true
            }.getOrElse {
                abortLocked(id)
                false
            }
        }
    }

    fun finish(
        transferId: String?,
        overrideFileName: String? = null,
        overrideMimeType: String? = null
    ): CompletedBlobTransfer? {
        val id = BlobDownloadHelper.sanitizeTransferId(transferId) ?: return null
        val active = synchronized(lock) { transfers.remove(id) } ?: return null
        return runCatching {
            active.output.flush()
            active.output.close()
            val finalSize = active.tempFile.length()
            if (finalSize <= 0L) {
                runCatching { active.tempFile.delete() }
                return@runCatching null
            }
            val detectedMime = BlobDownloadHelper.detectMimeTypeFromFile(active.tempFile)
            val declaredMime = overrideMimeType?.trim()?.takeIf { it.isNotBlank() }
                ?: active.mimeType.takeIf { it.isNotBlank() }
            val rawName = overrideFileName?.trim()?.takeIf { it.isNotBlank() }
                ?: active.fileName.takeIf { it.isNotBlank() }
            val (resolvedMime, resolvedName) = BlobDownloadHelper.resolveBlobMimeAndFileName(
                rawFileName = rawName,
                declaredMime = declaredMime,
                detectedMagicMime = detectedMime
            )
            CompletedBlobTransfer(
                tempFile = active.tempFile,
                fileName = resolvedName,
                mimeType = resolvedMime,
                sizeBytes = finalSize,
                sourceUrl = active.sourceUrl
            )
        }.getOrElse {
            runCatching { active.output.close() }
            runCatching { active.tempFile.delete() }
            null
        }
    }

    fun saveSingleDataUri(
        dataUrl: String,
        fileName: String?,
        mimeType: String?,
        sourceUrl: String?
    ): CompletedBlobTransfer? {
        val clean = dataUrl.trim()
        if (!clean.startsWith("data:", ignoreCase = true)) return null
        val commaIdx = clean.indexOf(',')
        if (commaIdx <= 5) return null
        val meta = clean.substring(5, commaIdx)
        val payload = clean.substring(commaIdx + 1)
        val dataUriMime = DownloadMetadataUtils.parseMimeFromDataUri(clean)
        val bytes = runCatching {
            if (meta.contains(";base64", ignoreCase = true)) {
                Base64.decode(payload, Base64.DEFAULT)
            } else {
                java.net.URLDecoder.decode(payload, "UTF-8").toByteArray(Charsets.UTF_8)
            }
        }.getOrNull() ?: return null
        if (bytes.isEmpty() || bytes.size.toLong() > maxBytes) return null
        val id = "d_${System.currentTimeMillis().toString(36)}_${java.util.UUID.randomUUID().toString().take(8)}"
        val tempFile = File(BlobDownloadHelper.blobDownloadsDir(cacheDir), "$id.tmp")
        return runCatching {
            FileOutputStream(tempFile).use { out ->
                out.write(bytes)
                out.flush()
            }
            val detectedMime = BlobDownloadHelper.detectMimeTypeFromMagicBytes(bytes, bytes.size.coerceAtMost(16))
            val declaredMime = mimeType?.trim()?.takeIf { !BlobDownloadHelper.isGenericMimeType(it) }
                ?: dataUriMime
            val (resolvedMime, resolvedName) = BlobDownloadHelper.resolveBlobMimeAndFileName(
                rawFileName = fileName,
                declaredMime = declaredMime,
                detectedMagicMime = detectedMime
            )
            CompletedBlobTransfer(
                tempFile = tempFile,
                fileName = resolvedName,
                mimeType = resolvedMime,
                sizeBytes = bytes.size.toLong(),
                sourceUrl = sourceUrl?.trim()?.take(512).orEmpty()
            )
        }.getOrElse {
            runCatching { tempFile.delete() }
            null
        }
    }

    fun abort(transferId: String?) {
        val id = BlobDownloadHelper.sanitizeTransferId(transferId) ?: return
        synchronized(lock) {
            abortLocked(id)
        }
    }

    private fun abortLocked(id: String) {
        val existing = transfers.remove(id) ?: return
        runCatching { existing.output.close() }
        runCatching { existing.tempFile.delete() }
    }

    fun abortAllInFlight() {
        synchronized(lock) {
            val keys = transfers.keys.toList()
            keys.forEach(::abortLocked)
        }
    }

    fun cleanupStale(nowMs: Long = System.currentTimeMillis()) {
        synchronized(lock) {
            val staleIds = transfers.values
                .filter { nowMs - it.createdAtMs > BlobDownloadHelper.STALE_TRANSFER_TTL_MS }
                .map { it.id }
            staleIds.forEach(::abortLocked)
        }
        runCatching {
            val dir = BlobDownloadHelper.blobDownloadsDir(cacheDir)
            val activeFiles = transfers.values.map { it.tempFile.name }.toSet()
            dir.listFiles()?.forEach { file ->
                if (file.isFile &&
                    file.name !in activeFiles &&
                    (nowMs - file.lastModified()) > BlobDownloadHelper.STALE_TRANSFER_TTL_MS
                ) {
                    runCatching { file.delete() }
                }
            }
        }
    }
}
