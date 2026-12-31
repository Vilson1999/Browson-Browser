package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.annotation.Keep
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

@Keep
data class HomeWallpaperItem(
    val id: String,
    val fileName: String,
    val displayName: String,
    val dominantColorHex: Long,
    val addedAtMillis: Long = System.currentTimeMillis(),
    val isPinned: Boolean = false,
    val isBuiltIn: Boolean = false
)

object HomeWallpaperStore {
    const val WALLPAPER_DIR_NAME = "home_wallpapers"
    private const val MAX_IMPORT_DIMENSION = 1920
    private const val MAX_IMPORT_BYTES = 25L * 1024L * 1024L
    private const val DEFAULT_FALLBACK_COLOR = 0xFF1F2937L

    val SUPPORTED_MIME_TYPES = arrayOf("image/jpeg", "image/png")

    val BUILT_IN_WALLPAPERS: List<HomeWallpaperItem>
        get() = BuiltInWallpapers.ALL

    fun isBuiltIn(item: HomeWallpaperItem): Boolean = BuiltInWallpapers.isBuiltIn(item)

    fun findBuiltIn(id: String?): HomeWallpaperItem? = BuiltInWallpapers.findById(id)

    private val ALLOWED_EXTENSIONS = setOf("jpg", "jpeg", "png")
    private val cacheLock = Any()

    @Volatile
    private var activeWallpaperCacheKey: String? = null

    @Volatile
    private var activeWallpaperBitmap: Bitmap? = null

    private const val THUMBNAIL_CACHE_MAX_BYTES = 8 * 1024 * 1024
    private class CachedThumbnail(val bitmap: Bitmap, val byteSize: Int)
    private val thumbnailCache = LinkedHashMap<String, CachedThumbnail>(16, 0.75f, true)
    private var thumbnailCacheBytes: Int = 0

    private fun trimThumbnailCacheLocked(maxBytes: Int) {
        val target = maxBytes.coerceAtLeast(0)
        val iterator = thumbnailCache.entries.iterator()
        while (thumbnailCacheBytes > target && iterator.hasNext()) {
            val entry = iterator.next()
            thumbnailCacheBytes = (thumbnailCacheBytes - entry.value.byteSize).coerceAtLeast(0)
            iterator.remove()
        }
    }

    private fun putThumbnailLocked(key: String, bitmap: Bitmap) {
        val byteSize = bitmap.allocationByteCount.coerceAtLeast(1)
        thumbnailCache.remove(key)?.let { previous ->
            thumbnailCacheBytes = (thumbnailCacheBytes - previous.byteSize).coerceAtLeast(0)
        }
        if (byteSize <= THUMBNAIL_CACHE_MAX_BYTES) {
            thumbnailCache[key] = CachedThumbnail(bitmap, byteSize)
            thumbnailCacheBytes += byteSize
            trimThumbnailCacheLocked(THUMBNAIL_CACHE_MAX_BYTES)
        }
    }

    private fun wallpaperCacheKey(item: HomeWallpaperItem, maxDimension: Int): String =
        "${item.id}|${item.fileName}|$maxDimension"

    fun getCachedWallpaperBitmap(item: HomeWallpaperItem?, maxDimension: Int = 1600): Bitmap? {
        if (item == null) return null
        val targetKey = wallpaperCacheKey(item, maxDimension)
        val cachedKey = activeWallpaperCacheKey
        val cachedBitmap = activeWallpaperBitmap
        return if (cachedKey == targetKey && cachedBitmap != null && !cachedBitmap.isRecycled) {
            cachedBitmap
        } else {
            null
        }
    }

    fun getOrLoadWallpaperBitmapSync(
        context: Context,
        item: HomeWallpaperItem,
        maxDimension: Int = 1600
    ): Bitmap? = loadWallpaperBitmap(context, item, maxDimension)

    fun clearActiveWallpaperCache() {
        synchronized(cacheLock) {
            activeWallpaperCacheKey = null
            activeWallpaperBitmap = null
        }
    }

    fun trimMemory(aggressive: Boolean = false) {
        synchronized(cacheLock) {
            if (aggressive) {
                activeWallpaperCacheKey = null
                activeWallpaperBitmap = null
                thumbnailCache.clear()
                thumbnailCacheBytes = 0
            } else {
                trimThumbnailCacheLocked(THUMBNAIL_CACHE_MAX_BYTES / 4)
            }
        }
    }

    fun getCachedThumbnail(item: HomeWallpaperItem, maxDimension: Int = 360): Bitmap? {
        val key = wallpaperCacheKey(item, maxDimension)
        return synchronized(cacheLock) {
            val entry = thumbnailCache[key] ?: return@synchronized null
            if (entry.bitmap.isRecycled) {
                thumbnailCache.remove(key)
                thumbnailCacheBytes = (thumbnailCacheBytes - entry.byteSize).coerceAtLeast(0)
                null
            } else {
                entry.bitmap
            }
        }
    }

    private fun evictWallpaperFromCaches(itemId: String) {
        val prefix = "$itemId|"
        synchronized(cacheLock) {
            if (activeWallpaperCacheKey?.startsWith(prefix) == true) {
                activeWallpaperCacheKey = null
                activeWallpaperBitmap = null
            }
            val iterator = thumbnailCache.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                if (entry.key.startsWith(prefix)) {
                    thumbnailCacheBytes = (thumbnailCacheBytes - entry.value.byteSize).coerceAtLeast(0)
                    iterator.remove()
                }
            }
        }
    }

    fun resolveSupportedExtension(mimeType: String?, displayName: String?): String? {
        val normalizedMime = mimeType?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (normalizedMime.isNotEmpty() && normalizedMime != "application/octet-stream") {
            return when (normalizedMime) {
                "image/jpeg", "image/jpg" -> "jpg"
                "image/png" -> "png"
                else -> null
            }
        }
        val ext = displayName
            ?.substringAfterLast('.', missingDelimiterValue = "")
            ?.trim()
            ?.lowercase(Locale.ROOT)
            .orEmpty()
        return when {
            ext == "jpg" || ext == "jpeg" -> "jpg"
            ext == "png" -> "png"
            else -> null
        }
    }

    fun isSupportedFormat(mimeType: String?, displayName: String?): Boolean =
        resolveSupportedExtension(mimeType, displayName) != null

    internal fun detectMagicByteExtension(header: ByteArray, bytesRead: Int): String? {
        if (bytesRead >= 3 &&
            (header[0].toInt() and 0xFF) == 0xFF &&
            (header[1].toInt() and 0xFF) == 0xD8 &&
            (header[2].toInt() and 0xFF) == 0xFF
        ) {
            return "jpg"
        }
        if (bytesRead >= 8 &&
            (header[0].toInt() and 0xFF) == 0x89 &&
            (header[1].toInt() and 0xFF) == 0x50 &&
            (header[2].toInt() and 0xFF) == 0x4E &&
            (header[3].toInt() and 0xFF) == 0x47 &&
            (header[4].toInt() and 0xFF) == 0x0D &&
            (header[5].toInt() and 0xFF) == 0x0A &&
            (header[6].toInt() and 0xFF) == 0x1A &&
            (header[7].toInt() and 0xFF) == 0x0A
        ) {
            return "png"
        }
        return null
    }

    fun computeDominantColorHex(pixels: IntArray): Long {
        if (pixels.isEmpty()) return DEFAULT_FALLBACK_COLOR
        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var count = 0L
        for (pixel in pixels) {
            val alpha = (pixel ushr 24) and 0xFF
            if (alpha < 128) continue
            sumR += (pixel ushr 16) and 0xFF
            sumG += (pixel ushr 8) and 0xFF
            sumB += pixel and 0xFF
            count++
        }
        if (count == 0L) return DEFAULT_FALLBACK_COLOR
        val avgR = (sumR / count).coerceIn(0L, 255L)
        val avgG = (sumG / count).coerceIn(0L, 255L)
        val avgB = (sumB / count).coerceIn(0L, 255L)
        return (0xFFL shl 24) or (avgR shl 16) or (avgG shl 8) or avgB
    }

    fun computeColorLuminance(argb: Long): Double {
        val r = ((argb ushr 16) and 0xFFL).toDouble() / 255.0
        val g = ((argb ushr 8) and 0xFFL).toDouble() / 255.0
        val b = (argb and 0xFFL).toDouble() / 255.0
        fun channel(v: Double): Double =
            if (v <= 0.03928) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
        return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b)
    }

    fun isLightColor(argb: Long): Boolean = computeColorLuminance(argb) > 0.45

    fun getWallpaperDir(context: Context): File {
        val dir = File(context.filesDir, WALLPAPER_DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun resolveWallpaperFile(context: Context, item: HomeWallpaperItem): File? {
        if (item.fileName.isBlank() || item.fileName.contains('/') || item.fileName.contains('\\') || item.fileName.contains("..")) {
            return null
        }
        val dir = getWallpaperDir(context).canonicalFile
        val target = File(dir, item.fileName).canonicalFile
        if (target.parentFile != dir) return null
        return target.takeIf { it.exists() && it.isFile && it.length() > 0L }
    }

    fun deleteWallpaperFile(context: Context, item: HomeWallpaperItem) {
        if (isBuiltIn(item)) return
        evictWallpaperFromCaches(item.id)
        BrowserUiCacheManager.deleteWarmWallpaper(context, item.id)
        runCatching {
            val dir = getWallpaperDir(context).canonicalFile
            val target = File(dir, item.fileName).canonicalFile
            if (target.parentFile == dir && target.exists()) {
                target.delete()
            }
        }
    }

    fun pruneMissingWallpapers(context: Context, items: List<HomeWallpaperItem>): List<HomeWallpaperItem> =
        items.filter { resolveWallpaperFile(context, it) != null }

    fun importWallpaperFromUri(context: Context, uri: Uri): Result<HomeWallpaperItem> = runCatching {
        val resolver = context.contentResolver
        val mimeType = runCatching { resolver.getType(uri) }.getOrNull()
        val displayName = queryDisplayName(context, uri)
        val extFromMeta = resolveSupportedExtension(mimeType, displayName)
            ?: throw IllegalArgumentException("Only JPEG, JPG, and PNG images are supported.")

        val dir = getWallpaperDir(context)
        val tempFile = File(dir, "tmp_${UUID.randomUUID()}.bin")
        try {
            val input: InputStream = resolver.openInputStream(uri)
                ?: throw IllegalStateException("Could not open the selected image.")
            var bytesCopied = 0L
            val header = ByteArray(16)
            var headerRead = 0
            input.use { src ->
                FileOutputStream(tempFile).use { out ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = src.read(buffer)
                        if (read <= 0) break
                        if (headerRead < header.size) {
                            val toCopy = minOf(read, header.size - headerRead)
                            System.arraycopy(buffer, 0, header, headerRead, toCopy)
                            headerRead += toCopy
                        }
                        bytesCopied += read
                        if (bytesCopied > MAX_IMPORT_BYTES) {
                            throw IllegalArgumentException("Image is too large (max 25 MB).")
                        }
                        out.write(buffer, 0, read)
                    }
                }
            }
            if (bytesCopied <= 0L) {
                throw IllegalArgumentException("The selected image file is empty.")
            }
            val verifiedExt = detectMagicByteExtension(header, headerRead)
                ?: throw IllegalArgumentException("Only JPEG, JPG, and PNG images are supported.")
            val finalExt = if (verifiedExt in ALLOWED_EXTENSIONS) verifiedExt else extFromMeta

            val decoded = decodeSampledBitmap(tempFile, MAX_IMPORT_DIMENSION)
                ?: throw IllegalArgumentException("Could not read the selected image.")
            val rotated = try {
                applyExifOrientation(tempFile, decoded)
            } catch (_: Throwable) {
                decoded
            }
            try {
                val id = UUID.randomUUID().toString()
                val fileName = "wp_${id}.${finalExt}"
                val destFile = File(dir, fileName)
                FileOutputStream(destFile).use { out ->
                    val format = if (finalExt == "png") {
                        Bitmap.CompressFormat.PNG
                    } else {
                        Bitmap.CompressFormat.JPEG
                    }
                    val quality = if (finalExt == "png") 100 else 92
                    if (!rotated.compress(format, quality, out)) {
                        throw IllegalStateException("Could not save wallpaper image.")
                    }
                }
                val dominantColor = extractDominantColorFromBitmap(rotated)
                val cleanDisplayName = displayName
                    ?.substringBeforeLast('.')
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: "Wallpaper"
                HomeWallpaperItem(
                    id = id,
                    fileName = fileName,
                    displayName = cleanDisplayName.take(40),
                    dominantColorHex = dominantColor,
                    addedAtMillis = System.currentTimeMillis()
                )
            } finally {
                if (rotated !== decoded) {
                    rotated.recycle()
                }
                decoded.recycle()
            }
        } finally {
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
    }

    fun loadWallpaperBitmap(context: Context, item: HomeWallpaperItem, maxDimension: Int = 1600): Bitmap? {
        getCachedWallpaperBitmap(item, maxDimension)?.let { return it }
        BrowserUiCacheManager.loadWarmWallpaperBitmap(context, item.id, maxDimension)?.let { warm ->
            if (!warm.isRecycled) {
                val key = wallpaperCacheKey(item, maxDimension)
                synchronized(cacheLock) {
                    activeWallpaperCacheKey = key
                    activeWallpaperBitmap = warm
                }
                return warm
            }
        }
        val loaded = if (isBuiltIn(item)) {
            val h = maxDimension.coerceIn(256, 1600)
            val w = (h * 9f / 16f).roundToInt().coerceAtLeast(144)
            runCatching { BuiltInWallpapers.renderBitmap(item.id, w, h) }.getOrNull()
        } else {
            val file = resolveWallpaperFile(context, item) ?: return null
            runCatching { decodeSampledBitmap(file, maxDimension) }.getOrNull()
        }
        if (loaded != null && !loaded.isRecycled) {
            val key = wallpaperCacheKey(item, maxDimension)
            synchronized(cacheLock) {
                activeWallpaperCacheKey = key
                activeWallpaperBitmap = loaded
            }
            BrowserUiCacheManager.saveWarmWallpaperAsync(context, item.id, maxDimension, loaded)
        }
        return loaded
    }

    fun loadWallpaperThumbnail(context: Context, item: HomeWallpaperItem, maxDimension: Int = 360): Bitmap? {
        getCachedThumbnail(item, maxDimension)?.let { return it }
        val loaded = if (isBuiltIn(item)) {
            val h = maxDimension.coerceIn(160, 480)
            val w = (h * 0.76f).roundToInt().coerceAtLeast(120)
            runCatching { BuiltInWallpapers.renderBitmap(item.id, w, h) }.getOrNull()
        } else {
            val file = resolveWallpaperFile(context, item) ?: return null
            runCatching { decodeSampledBitmap(file, maxDimension) }.getOrNull()
        }
        if (loaded != null && !loaded.isRecycled) {
            val key = wallpaperCacheKey(item, maxDimension)
            synchronized(cacheLock) {
                putThumbnailLocked(key, loaded)
            }
        }
        return loaded
    }

    fun createBlurredEdgeStrip(source: Bitmap, isTop: Boolean): Bitmap {
        val srcW = source.width.coerceAtLeast(1)
        val srcH = source.height.coerceAtLeast(1)
        val stripHeight = (srcH * 0.14f).roundToInt().coerceIn(1, srcH)
        val startY = if (isTop) 0 else (srcH - stripHeight).coerceAtLeast(0)
        val crop = runCatching {
            Bitmap.createBitmap(source, 0, startY, srcW, stripHeight)
        }.getOrElse { source }
        val smallW = 48
        val smallH = 20
        val scaled = Bitmap.createScaledBitmap(crop, smallW, smallH, true)
        if (crop !== source && crop !== scaled) {
            crop.recycle()
        }
        val blurred = boxBlurBitmap(scaled, radius = 4, passes = 2)
        if (blurred !== scaled) {
            scaled.recycle()
        }
        return blurred
    }

    fun extractDominantColorFromBitmap(bitmap: Bitmap): Long {
        val sample = Bitmap.createScaledBitmap(bitmap, 28, 28, true)
        return try {
            val pixels = IntArray(sample.width * sample.height)
            sample.getPixels(pixels, 0, sample.width, 0, 0, sample.width, sample.height)
            computeDominantColorHex(pixels)
        } finally {
            if (sample !== bitmap) {
                sample.recycle()
            }
        }
    }

    fun boxBlurBitmap(src: Bitmap, radius: Int = 4, passes: Int = 2): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= 1 || h <= 1 || radius <= 0) return src
        val pixels = IntArray(w * h)
        val temp = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val div = radius * 2 + 1
        repeat(passes.coerceAtLeast(1)) {
            // Horizontal pass
            for (y in 0 until h) {
                var sumA = 0
                var sumR = 0
                var sumG = 0
                var sumB = 0
                val rowOffset = y * w
                for (dx in -radius..radius) {
                    val x = dx.coerceIn(0, w - 1)
                    val p = pixels[rowOffset + x]
                    sumA += (p ushr 24) and 0xFF
                    sumR += (p ushr 16) and 0xFF
                    sumG += (p ushr 8) and 0xFF
                    sumB += p and 0xFF
                }
                for (x in 0 until w) {
                    temp[rowOffset + x] = ((sumA / div) shl 24) or
                        ((sumR / div) shl 16) or
                        ((sumG / div) shl 8) or
                        (sumB / div)
                    val removeX = (x - radius).coerceIn(0, w - 1)
                    val addX = (x + radius + 1).coerceIn(0, w - 1)
                    val pRemove = pixels[rowOffset + removeX]
                    val pAdd = pixels[rowOffset + addX]
                    sumA += ((pAdd ushr 24) and 0xFF) - ((pRemove ushr 24) and 0xFF)
                    sumR += ((pAdd ushr 16) and 0xFF) - ((pRemove ushr 16) and 0xFF)
                    sumG += ((pAdd ushr 8) and 0xFF) - ((pRemove ushr 8) and 0xFF)
                    sumB += (pAdd and 0xFF) - (pRemove and 0xFF)
                }
            }
            // Vertical pass
            for (x in 0 until w) {
                var sumA = 0
                var sumR = 0
                var sumG = 0
                var sumB = 0
                for (dy in -radius..radius) {
                    val y = dy.coerceIn(0, h - 1)
                    val p = temp[y * w + x]
                    sumA += (p ushr 24) and 0xFF
                    sumR += (p ushr 16) and 0xFF
                    sumG += (p ushr 8) and 0xFF
                    sumB += p and 0xFF
                }
                for (y in 0 until h) {
                    pixels[y * w + x] = ((sumA / div) shl 24) or
                        ((sumR / div) shl 16) or
                        ((sumG / div) shl 8) or
                        (sumB / div)
                    val removeY = (y - radius).coerceIn(0, h - 1)
                    val addY = (y + radius + 1).coerceIn(0, h - 1)
                    val pRemove = temp[removeY * w + x]
                    val pAdd = temp[addY * w + x]
                    sumA += ((pAdd ushr 24) and 0xFF) - ((pRemove ushr 24) and 0xFF)
                    sumR += ((pAdd ushr 16) and 0xFF) - ((pRemove ushr 16) and 0xFF)
                    sumG += ((pAdd ushr 8) and 0xFF) - ((pRemove ushr 8) and 0xFF)
                    sumB += (pAdd and 0xFF) - (pRemove and 0xFF)
                }
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun decodeSampledBitmap(file: File, maxDimension: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val largest = max(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (largest / sampleSize > maxDimension) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }

    private fun applyExifOrientation(file: File, bitmap: Bitmap): Bitmap {
        val exif = ExifInterface(file.absolutePath)
        val orientation = exif.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else {
                null
            }
        }
    }.getOrNull() ?: uri.lastPathSegment

    fun sortWallpapersWithPinnedFirst(items: List<HomeWallpaperItem>): List<HomeWallpaperItem> =
        items.sortedWith(
            compareByDescending<HomeWallpaperItem> { it.isPinned }
                .thenByDescending { it.addedAtMillis }
        )

    fun encodeWallpapers(items: List<HomeWallpaperItem>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("fileName", item.fileName)
                    .put("displayName", item.displayName)
                    .put("dominantColorHex", item.dominantColorHex)
                    .put("addedAtMillis", item.addedAtMillis)
                    .put("isPinned", item.isPinned)
            )
        }
        return arr.toString()
    }

    fun decodeWallpapers(raw: String?): List<HomeWallpaperItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val fileName = obj.optString("fileName").trim()
                    if (id.isEmpty() || fileName.isEmpty()) continue
                    add(
                        HomeWallpaperItem(
                            id = id,
                            fileName = fileName,
                            displayName = obj.optString("displayName").trim().ifBlank { "Wallpaper" },
                            dominantColorHex = obj.optLong("dominantColorHex", DEFAULT_FALLBACK_COLOR),
                            addedAtMillis = obj.optLong("addedAtMillis", 0L),
                            isPinned = obj.optBoolean("isPinned", false)
                        )
                    )
                }
            }.distinctBy { it.id }
        }.getOrDefault(emptyList())
    }
}
