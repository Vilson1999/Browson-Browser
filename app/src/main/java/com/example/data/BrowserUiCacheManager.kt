package com.example.data

import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.util.LruCache
import com.example.model.BookmarkFolder
import com.example.model.BookmarkItem
import com.example.model.BrowserTab
import com.example.model.HomeFolderSection
import com.example.model.HomeIconFolder
import com.example.model.SpeedDialItem
import com.example.model.UiDesignTier
import com.example.ui.BrowserUiState
import com.example.ui.ThemeMode
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Browser-managed persistent UI cache stored under [Context.filesDir]/ui_cache/.
 * Kept separate from cacheDir so Android's low-storage trimmer, weekly stale-cache
 * cleanup, and browsing-data clears never wipe UI assets or snapshots.
 */
object BrowserUiCacheManager {
    private const val ROOT_DIR_NAME = "ui_cache"
    private const val SNAPSHOT_FILE_NAME = "ui_snapshot.json"
    private const val SNAPSHOT_VERSION = 1
    private const val FAVICONS_DIR_NAME = "favicons"
    private const val TAB_PREVIEWS_DIR_NAME = "tab_previews"
    private const val WALLPAPER_WARM_DIR_NAME = "wallpaper_warm"

    private const val MAX_PINNED_FAVICON_PX = 96
    private const val MAX_MEMORY_FAVICON_BYTES = 4 * 1024 * 1024 // ~128 96x96 ARGB_8888 icons
    private const val MAX_TAB_PREVIEW_WIDTH_PX = 420
    private const val TAB_PREVIEW_WEBP_QUALITY = 72
    private const val WARM_WALLPAPER_QUALITY = 84

    private val faviconMemoryCache = object : LruCache<String, Bitmap>(MAX_MEMORY_FAVICON_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount.coerceAtLeast(1)
    }

    private val ioExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "browson-ui-cache").apply { isDaemon = true }
    }

    @Volatile
    private var lastSnapshotSignature: Int = 0

    @Volatile
    private var hasSavedSnapshotInProcess: Boolean = false

    private fun rootDir(context: Context): File =
        File(context.filesDir, ROOT_DIR_NAME).apply { if (!exists()) mkdirs() }

    private fun snapshotFile(context: Context): File =
        File(rootDir(context), SNAPSHOT_FILE_NAME)

    private fun faviconsDir(context: Context): File =
        File(rootDir(context), FAVICONS_DIR_NAME).apply { if (!exists()) mkdirs() }

    private fun tabPreviewsDir(context: Context): File =
        File(rootDir(context), TAB_PREVIEWS_DIR_NAME).apply { if (!exists()) mkdirs() }

    private fun warmWallpaperDir(context: Context): File =
        File(rootDir(context), WALLPAPER_WARM_DIR_NAME).apply { if (!exists()) mkdirs() }

    internal fun flushPendingWrites() {
        runCatching { ioExecutor.submit { }.get() }
    }

    internal fun resetInMemoryStateForTests() {
        flushPendingWrites()
        lastSnapshotSignature = 0
        hasSavedSnapshotInProcess = false
        faviconMemoryCache.evictAll()
    }

    // -------------------------------------------------------------------------
    // 1. Single Versioned UI Snapshot
    // -------------------------------------------------------------------------

    private fun computeSnapshotSignature(state: BrowserUiState, selectedHomePill: Int): Int {
        var h = 17
        h = 31 * h + SNAPSHOT_VERSION
        h = 31 * h + state.themeMode.hashCode()
        h = 31 * h + state.amoledMode.hashCode()
        h = 31 * h + state.materialDesignUi.hashCode()
        h = 31 * h + state.uiDesignTier.hashCode()
        h = 31 * h + state.blurUiEnabled.hashCode()
        h = 31 * h + state.floatingToolbarEnabled.hashCode()
        h = 31 * h + state.pillAddressBarEnabled.hashCode()
        h = 31 * h + state.floatingAddressBarEnabled.hashCode()
        h = 31 * h + state.addressBarPosition.hashCode()
        h = 31 * h + state.narrowBarsEnabled.hashCode()
        h = 31 * h + (state.customPrimaryHex?.hashCode() ?: 0)
        h = 31 * h + state.uiGradientEnabled.hashCode()
        h = 31 * h + (state.uiGradientId?.hashCode() ?: 0)
        h = 31 * h + state.homeWallpaperEnabled.hashCode()
        h = 31 * h + (state.selectedHomeWallpaperId?.hashCode() ?: 0)
        h = 31 * h + state.showSpeedDialsOnHome.hashCode()
        h = 31 * h + state.showBookmarksOnHome.hashCode()
        h = 31 * h + state.showRecentOnHome.hashCode()
        h = 31 * h + selectedHomePill
        h = 31 * h + state.activeToolMenuIds.hashCode()
        h = 31 * h + state.availableToolMenuIds.hashCode()
        h = 31 * h + state.activeBottomToolMenuIds.hashCode()
        h = 31 * h + state.availableBottomToolMenuIds.hashCode()
        h = 31 * h + state.activeToolbarToolIds.hashCode()
        h = 31 * h + state.availableToolbarToolIds.hashCode()
        h = 31 * h + state.speedDials.hashCode()
        h = 31 * h + state.speedDialFolders.hashCode()
        h = 31 * h + state.homeBookmarkFolders.hashCode()
        h = 31 * h + state.homeRecentFolders.hashCode()
        h = 31 * h + state.homeBookmarkOrder.hashCode()
        h = 31 * h + state.homeRecentOrder.hashCode()
        h = 31 * h + state.bookmarks.hashCode()
        h = 31 * h + state.bookmarkFolders.hashCode()
        h = 31 * h + state.tabs.hashCode()
        h = 31 * h + state.activeTabId.hashCode()
        return h
    }

    /**
     * Writes the unified UI snapshot only if its content signature differs from the last save.
     */
    fun saveSnapshotIfChanged(
        context: Context,
        state: BrowserUiState,
        selectedHomePill: Int = BrowserPreferencesStore.loadSelectedHomePill(),
        async: Boolean = true
    ): Boolean {
        val signature = computeSnapshotSignature(state, selectedHomePill)
        val file = snapshotFile(context)
        if (hasSavedSnapshotInProcess && signature == lastSnapshotSignature && file.exists()) {
            return false
        }
        val writeBlock = {
            runCatching {
                val json = encodeSnapshot(state, selectedHomePill).toString()
                writeTextAtomically(file, json)
                lastSnapshotSignature = signature
                hasSavedSnapshotInProcess = true
            }
            Unit
        }
        if (async) {
            ioExecutor.execute(writeBlock)
        } else {
            writeBlock()
        }
        return true
    }

    /**
     * Reads the unified UI snapshot in a single disk read and applies it to [base].
     * Returns null when missing, corrupt, or schema version mismatched.
     */
    fun loadSnapshot(context: Context, base: BrowserUiState): BrowserUiState? {
        val file = snapshotFile(context)
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        return runCatching {
            val obj = JSONObject(file.readText(Charsets.UTF_8))
            if (obj.optInt("version", -1) != SNAPSHOT_VERSION) return null

            val themeMode = obj.optString("themeMode", base.themeMode.name)
                .let { raw -> runCatching { ThemeMode.valueOf(raw) }.getOrNull() }
                ?: base.themeMode
            val uiDesignTier = obj.optString("uiDesignTier", base.uiDesignTier.name)
                .let { raw -> runCatching { UiDesignTier.valueOf(raw) }.getOrNull() }
                ?: base.uiDesignTier
            val customPrimaryHex = if (obj.has("customPrimaryHex") && !obj.isNull("customPrimaryHex")) {
                obj.optLong("customPrimaryHex")
            } else {
                null
            }
            val uiGradientId = if (obj.has("uiGradientId") && !obj.isNull("uiGradientId")) {
                obj.optString("uiGradientId").takeIf { it.isNotBlank() }
            } else {
                null
            }
            val selectedWallpaperId = if (obj.has("selectedHomeWallpaperId") && !obj.isNull("selectedHomeWallpaperId")) {
                obj.optString("selectedHomeWallpaperId").takeIf { it.isNotBlank() }
            } else {
                null
            }

            val speedDials = decodeSpeedDials(obj.optJSONArray("speedDials")) ?: base.speedDials
            val bookmarks = decodeBookmarks(obj.optJSONArray("bookmarks")) ?: base.bookmarks
            val bookmarkFolders = decodeBookmarkFolders(obj.optJSONArray("bookmarkFolders")) ?: base.bookmarkFolders
            val tabs = decodeTabs(obj.optJSONArray("tabs"))?.takeIf { it.isNotEmpty() } ?: base.tabs
            val rawActiveTabId = obj.optString("activeTabId", base.activeTabId)
            val resolvedActiveTab = tabs.firstOrNull { it.id == rawActiveTabId } ?: tabs.first()

            val applied = base.copy(
                themeMode = themeMode,
                amoledMode = obj.optBoolean("amoledMode", base.amoledMode),
                materialDesignUi = obj.optBoolean("materialDesignUi", base.materialDesignUi),
                uiDesignTier = uiDesignTier,
                blurUiEnabled = obj.optBoolean("blurUiEnabled", base.blurUiEnabled),
                floatingToolbarEnabled = obj.optBoolean("floatingToolbarEnabled", base.floatingToolbarEnabled),
                pillAddressBarEnabled = obj.optBoolean("pillAddressBarEnabled", base.pillAddressBarEnabled),
                floatingAddressBarEnabled = obj.optBoolean("floatingAddressBarEnabled", base.floatingAddressBarEnabled),
                addressBarPosition = com.example.model.AddressBarPosition.fromStorageName(
                    obj.optString("addressBarPosition", base.addressBarPosition.name)
                ),
                narrowBarsEnabled = obj.optBoolean("narrowBarsEnabled", base.narrowBarsEnabled),
                customPrimaryHex = customPrimaryHex,
                uiGradientEnabled = obj.optBoolean("uiGradientEnabled", base.uiGradientEnabled),
                uiGradientId = uiGradientId,
                homeWallpaperEnabled = obj.optBoolean("homeWallpaperEnabled", base.homeWallpaperEnabled),
                selectedHomeWallpaperId = selectedWallpaperId,
                showSpeedDialsOnHome = obj.optBoolean("showSpeedDialsOnHome", base.showSpeedDialsOnHome),
                showBookmarksOnHome = obj.optBoolean("showBookmarksOnHome", base.showBookmarksOnHome),
                showRecentOnHome = obj.optBoolean("showRecentOnHome", base.showRecentOnHome),
                activeToolMenuIds = decodeStringList(obj.optJSONArray("activeToolMenuIds")) ?: base.activeToolMenuIds,
                availableToolMenuIds = decodeStringList(obj.optJSONArray("availableToolMenuIds")) ?: base.availableToolMenuIds,
                activeBottomToolMenuIds = decodeStringList(obj.optJSONArray("activeBottomToolMenuIds"))
                    ?.filter { it in com.example.model.BrowserToolCatalog.ALLOWED_BOTTOM_TOOL_MENU_ID_SET }
                    ?.distinct()
                    ?.take(3)
                    ?: base.activeBottomToolMenuIds,
                availableBottomToolMenuIds = decodeStringList(obj.optJSONArray("availableBottomToolMenuIds"))
                    ?.filter { it in com.example.model.BrowserToolCatalog.ALLOWED_BOTTOM_TOOL_MENU_ID_SET }
                    ?.distinct()
                    ?: base.availableBottomToolMenuIds,
                activeToolbarToolIds = decodeStringList(obj.optJSONArray("activeToolbarToolIds")) ?: base.activeToolbarToolIds,
                availableToolbarToolIds = decodeStringList(obj.optJSONArray("availableToolbarToolIds")) ?: base.availableToolbarToolIds,
                speedDials = speedDials,
                speedDialFolders = decodeHomeFolders(obj.optJSONArray("speedDialFolders"), HomeFolderSection.SPEED_DIAL)
                    ?: base.speedDialFolders,
                homeBookmarkFolders = decodeHomeFolders(obj.optJSONArray("homeBookmarkFolders"), HomeFolderSection.BOOKMARK)
                    ?: base.homeBookmarkFolders,
                homeRecentFolders = decodeHomeFolders(obj.optJSONArray("homeRecentFolders"), HomeFolderSection.RECENT)
                    ?: base.homeRecentFolders,
                homeBookmarkOrder = decodeStringList(obj.optJSONArray("homeBookmarkOrder")) ?: base.homeBookmarkOrder,
                homeRecentOrder = decodeStringList(obj.optJSONArray("homeRecentOrder")) ?: base.homeRecentOrder,
                bookmarks = bookmarks,
                bookmarkFolders = bookmarkFolders,
                tabs = tabs,
                activeTabId = resolvedActiveTab.id
            )
            lastSnapshotSignature = computeSnapshotSignature(
                applied,
                obj.optInt("selectedHomePill", 0).coerceIn(0, 2)
            )
            hasSavedSnapshotInProcess = true
            applied
        }.getOrNull()
    }

    // -------------------------------------------------------------------------
    // 2. Offline Favicon Pinning (by domain)
    // -------------------------------------------------------------------------

    internal fun domainKeyForUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        val extracted = runCatching {
            val uri = Uri.parse(trimmed)
            val s2Domain = uri.getQueryParameter("domain_url")
            if (!s2Domain.isNullOrBlank()) {
                val inner = Uri.parse(if (s2Domain.contains("://")) s2Domain else "https://$s2Domain")
                inner.host ?: s2Domain
            } else {
                uri.host ?: trimmed
            }
        }.getOrDefault(trimmed)
        return extracted.lowercase(Locale.ROOT)
            .removePrefix("www.")
            .substringBefore('/')
            .substringBefore(':')
            .trim()
    }

    internal fun isGoogleFaviconUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        return runCatching {
            val uri = Uri.parse(trimmed)
            val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
            (host == "www.google.com" || host == "google.com") && uri.path == "/s2/favicons"
        }.getOrDefault(false)
    }

    private fun faviconFileForDomain(context: Context, domainKey: String): File {
        val digest = sha256Short(domainKey)
        return File(faviconsDir(context), "$digest.png")
    }

    private fun putCachedFavicon(domainKey: String, bitmap: Bitmap) {
        if (domainKey.isEmpty() || bitmap.isRecycled) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) return
        faviconMemoryCache.put(domainKey, bitmap)
    }

    fun getCachedFaviconBitmap(context: Context, url: String): Bitmap? {
        val domainKey = domainKeyForUrl(url)
        if (domainKey.isEmpty()) return null
        val cached = faviconMemoryCache.get(domainKey)
        if (cached != null && !cached.isRecycled) return cached
        if (cached != null && cached.isRecycled) {
            faviconMemoryCache.remove(domainKey)
        }
        return null
    }

    fun cacheFaviconDrawableInMemory(url: String, drawable: Drawable) {
        val domainKey = domainKeyForUrl(url)
        if (domainKey.isEmpty()) return
        val existing = faviconMemoryCache.get(domainKey)
        if (existing != null && !existing.isRecycled) return
        val bmp = drawableToBitmap(drawable, MAX_PINNED_FAVICON_PX) ?: return
        putCachedFavicon(domainKey, bmp)
    }

    fun warmPinnedFaviconsSync(context: Context, urls: List<String>, maxCount: Int = 24) {
        if (urls.isEmpty() || maxCount <= 0) return
        var warmed = 0
        for (rawUrl in urls) {
            if (warmed >= maxCount) break
            val domainKey = domainKeyForUrl(rawUrl)
            if (domainKey.isEmpty()) continue
            val existing = faviconMemoryCache.get(domainKey)
            if (existing != null && !existing.isRecycled) continue
            val file = faviconFileForDomain(context, domainKey)
            if (!file.exists() || !file.isFile || file.length() <= 0L) continue
            val decoded = runCatching {
                BitmapFactory.decodeFile(file.absolutePath)
            }.getOrNull()
            if (decoded != null && !decoded.isRecycled) {
                putCachedFavicon(domainKey, decoded)
                warmed++
            }
        }
    }

    @Suppress("DEPRECATION")
    fun trimFaviconMemoryCache(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        ) {
            faviconMemoryCache.evictAll()
        } else if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE) {
            faviconMemoryCache.trimToSize(MAX_MEMORY_FAVICON_BYTES / 2)
        }
    }

    fun resolvePinnedFaviconFile(context: Context, url: String): File? {
        val domainKey = domainKeyForUrl(url)
        if (domainKey.isEmpty()) return null
        val file = faviconFileForDomain(context, domainKey)
        return file.takeIf { it.exists() && it.isFile && it.length() > 0L }
    }

    fun pinFaviconDrawableAsync(context: Context, url: String, drawable: Drawable) {
        val domainKey = domainKeyForUrl(url)
        if (domainKey.isEmpty()) return
        val bitmap = drawableToBitmap(drawable, MAX_PINNED_FAVICON_PX) ?: return
        putCachedFavicon(domainKey, bitmap)
        val file = faviconFileForDomain(context, domainKey)
        if (file.exists() && file.length() > 0L) return
        val appContext = context.applicationContext
        ioExecutor.execute {
            pinFaviconBitmapInternal(appContext, domainKey, bitmap, ownsSource = true)
        }
    }

    fun pinFaviconBitmap(context: Context, url: String, bitmap: Bitmap): File? {
        val domainKey = domainKeyForUrl(url)
        if (domainKey.isEmpty() || bitmap.isRecycled) return null
        return pinFaviconBitmapInternal(context, domainKey, bitmap, ownsSource = false)
    }

    private fun pinFaviconBitmapInternal(
        context: Context,
        domainKey: String,
        source: Bitmap,
        ownsSource: Boolean
    ): File? {
        if (source.isRecycled) return null
        return runCatching {
            val software = toSoftwareBitmap(source) ?: return null
            val target = faviconFileForDomain(context, domainKey)
            val tmp = File(target.parentFile, "${target.name}.tmp")
            val scaled = scaleDownIfNeeded(software, MAX_PINNED_FAVICON_PX)
            FileOutputStream(tmp).use { out ->
                scaled.compress(Bitmap.CompressFormat.PNG, 92, out)
                out.flush()
            }
            if (software !== source && software !== scaled && !software.isRecycled) {
                software.recycle()
            }
            if (tmp.length() > 0L) {
                if (target.exists()) target.delete()
                tmp.renameTo(target)
                val cacheEntry = if (!ownsSource && scaled === source) {
                    runCatching { scaled.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
                } else {
                    scaled
                }
                if (cacheEntry != null) {
                    putCachedFavicon(domainKey, cacheEntry)
                }
                target
            } else {
                if (!ownsSource && scaled !== source && !scaled.isRecycled) {
                    scaled.recycle()
                }
                tmp.delete()
                null
            }
        }.getOrNull()
    }

    private fun toSoftwareBitmap(src: Bitmap): Bitmap? {
        if (src.isRecycled) return null
        return runCatching {
            if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && src.config == Bitmap.Config.HARDWARE) ||
                src.config == null
            ) {
                src.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                src
            }
        }.getOrNull()
    }

    private fun drawableToBitmap(drawable: Drawable, maxPx: Int): Bitmap? {
        return runCatching {
            if (drawable is BitmapDrawable && drawable.bitmap != null && !drawable.bitmap.isRecycled) {
                val src = drawable.bitmap
                val software = toSoftwareBitmap(src) ?: return null
                val scaled = scaleDownIfNeeded(software, maxPx)
                val result = if (scaled === src) {
                    software.copy(Bitmap.Config.ARGB_8888, false)
                } else {
                    scaled
                }
                if (software !== src && software !== result && !software.isRecycled) {
                    software.recycle()
                }
                return result
            }
            val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: maxPx
            val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: maxPx
            val scale = max(1f, max(w, h).toFloat() / maxPx.toFloat())
            val outW = (w / scale).roundToInt().coerceIn(1, maxPx)
            val outH = (h / scale).roundToInt().coerceIn(1, maxPx)
            val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable.setBounds(0, 0, outW, outH)
            drawable.draw(canvas)
            bmp
        }.getOrNull()
    }

    // -------------------------------------------------------------------------
    // 3. Compressed Tab Preview Thumbnails on Disk (WebP)
    // -------------------------------------------------------------------------

    private fun tabPreviewFile(context: Context, tabId: String): File {
        val safe = sha256Short(tabId)
        return File(tabPreviewsDir(context), "$safe.webp")
    }

    fun saveTabPreviewAsync(context: Context, tabId: String, bitmap: Bitmap) {
        if (tabId.isBlank() || bitmap.isRecycled) return
        val copy = runCatching {
            val scaled = scaleDownWidthIfNeeded(bitmap, MAX_TAB_PREVIEW_WIDTH_PX)
            if (scaled === bitmap) bitmap.copy(Bitmap.Config.RGB_565, false) else scaled
        }.getOrNull() ?: return
        val appContext = context.applicationContext
        ioExecutor.execute {
            saveTabPreviewBitmapInternal(appContext, tabId, copy)
            if (!copy.isRecycled) copy.recycle()
        }
    }

    fun saveTabPreviewSync(context: Context, tabId: String, bitmap: Bitmap): File? {
        if (tabId.isBlank() || bitmap.isRecycled) return null
        return saveTabPreviewBitmapInternal(context, tabId, bitmap)
    }

    private fun saveTabPreviewBitmapInternal(context: Context, tabId: String, bitmap: Bitmap): File? {
        return runCatching {
            val target = tabPreviewFile(context, tabId)
            val tmp = File(target.parentFile, "${target.name}.tmp")
            val scaled = scaleDownWidthIfNeeded(bitmap, MAX_TAB_PREVIEW_WIDTH_PX)
            @Suppress("DEPRECATION")
            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                Bitmap.CompressFormat.WEBP
            }
            FileOutputStream(tmp).use { out ->
                scaled.compress(format, TAB_PREVIEW_WEBP_QUALITY, out)
                out.flush()
            }
            if (scaled !== bitmap && !scaled.isRecycled) {
                scaled.recycle()
            }
            if (tmp.length() > 0L) {
                if (target.exists()) target.delete()
                tmp.renameTo(target)
                target
            } else {
                tmp.delete()
                null
            }
        }.getOrNull()
    }

    fun loadTabPreview(context: Context, tabId: String): Bitmap? {
        if (tabId.isBlank()) return null
        val file = tabPreviewFile(context, tabId)
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        return runCatching {
            val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    fun deleteTabPreviewAsync(context: Context, tabId: String) {
        if (tabId.isBlank()) return
        val appContext = context.applicationContext
        ioExecutor.execute {
            runCatching { tabPreviewFile(appContext, tabId).delete() }
        }
    }

    fun retainTabPreviews(context: Context, keepTabIds: Set<String>) {
        val dir = tabPreviewsDir(context)
        val allowedNames = keepTabIds.map { "${sha256Short(it)}.webp" }.toSet()
        runCatching {
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.name !in allowedNames) {
                    file.delete()
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // 4. Warm Pre-Decoded Wallpaper Cache
    // -------------------------------------------------------------------------

    private fun warmWallpaperFile(context: Context, wallpaperId: String, maxDimension: Int): File {
        val safeId = sha256Short(wallpaperId)
        return File(warmWallpaperDir(context), "${safeId}_$maxDimension.jpg")
    }

    fun loadWarmWallpaperBitmap(context: Context, wallpaperId: String, maxDimension: Int): Bitmap? {
        if (wallpaperId.isBlank()) return null
        val file = warmWallpaperFile(context, wallpaperId, maxDimension)
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        return runCatching {
            val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    fun saveWarmWallpaperAsync(context: Context, wallpaperId: String, maxDimension: Int, bitmap: Bitmap) {
        if (wallpaperId.isBlank() || bitmap.isRecycled) return
        val copy = runCatching {
            val scaled = scaleDownIfNeeded(bitmap, maxDimension)
            if (scaled === bitmap) bitmap.copy(Bitmap.Config.RGB_565, false) else scaled
        }.getOrNull() ?: return
        val appContext = context.applicationContext
        ioExecutor.execute {
            saveWarmWallpaperInternal(appContext, wallpaperId, maxDimension, copy)
            if (!copy.isRecycled) copy.recycle()
        }
    }

    fun saveWarmWallpaperSync(context: Context, wallpaperId: String, maxDimension: Int, bitmap: Bitmap): File? {
        if (wallpaperId.isBlank() || bitmap.isRecycled) return null
        return saveWarmWallpaperInternal(context, wallpaperId, maxDimension, bitmap)
    }

    private fun saveWarmWallpaperInternal(
        context: Context,
        wallpaperId: String,
        maxDimension: Int,
        bitmap: Bitmap
    ): File? {
        return runCatching {
            val target = warmWallpaperFile(context, wallpaperId, maxDimension)
            val tmp = File(target.parentFile, "${target.name}.tmp")
            FileOutputStream(tmp).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, WARM_WALLPAPER_QUALITY, out)
                out.flush()
            }
            if (tmp.length() > 0L) {
                if (target.exists()) target.delete()
                tmp.renameTo(target)
                target
            } else {
                tmp.delete()
                null
            }
        }.getOrNull()
    }

    fun deleteWarmWallpaper(context: Context, wallpaperId: String) {
        val prefix = "${sha256Short(wallpaperId)}_"
        runCatching {
            warmWallpaperDir(context).listFiles()?.forEach { file ->
                if (file.isFile && file.name.startsWith(prefix)) {
                    file.delete()
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private fun writeTextAtomically(target: File, text: String) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(text, Charsets.UTF_8)
        if (target.exists()) target.delete()
        tmp.renameTo(target)
    }

    private fun sha256Short(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return buildString(24) {
            for (i in 0 until 12) {
                append("%02x".format(bytes[i]))
            }
        }
    }

    private fun scaleDownIfNeeded(src: Bitmap, maxDim: Int): Bitmap {
        val w = src.width
        val h = src.height
        val longest = max(w, h)
        if (longest <= maxDim || maxDim <= 0) return src
        val ratio = maxDim.toFloat() / longest.toFloat()
        val targetW = (w * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (h * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, targetW, targetH, true)
    }

    private fun scaleDownWidthIfNeeded(src: Bitmap, maxWidth: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= maxWidth || maxWidth <= 0) return src
        val ratio = maxWidth.toFloat() / w.toFloat()
        val targetH = (h * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, maxWidth, targetH, true)
    }

    private fun encodeSnapshot(state: BrowserUiState, selectedHomePill: Int): JSONObject {
        return JSONObject()
            .put("version", SNAPSHOT_VERSION)
            .put("themeMode", state.themeMode.name)
            .put("amoledMode", state.amoledMode)
            .put("materialDesignUi", state.materialDesignUi)
            .put("uiDesignTier", state.uiDesignTier.name)
            .put("blurUiEnabled", state.blurUiEnabled)
            .put("floatingToolbarEnabled", state.floatingToolbarEnabled)
            .put("pillAddressBarEnabled", state.pillAddressBarEnabled)
            .put("floatingAddressBarEnabled", state.floatingAddressBarEnabled)
            .put("addressBarPosition", state.addressBarPosition.name)
            .put("narrowBarsEnabled", state.narrowBarsEnabled)
            .put("uiGradientEnabled", state.uiGradientEnabled)
            .apply {
                if (state.customPrimaryHex != null) put("customPrimaryHex", state.customPrimaryHex)
                if (state.uiGradientId != null) put("uiGradientId", state.uiGradientId)
                if (state.selectedHomeWallpaperId != null) put("selectedHomeWallpaperId", state.selectedHomeWallpaperId)
            }
            .put("homeWallpaperEnabled", state.homeWallpaperEnabled)
            .put("showSpeedDialsOnHome", state.showSpeedDialsOnHome)
            .put("showBookmarksOnHome", state.showBookmarksOnHome)
            .put("showRecentOnHome", state.showRecentOnHome)
            .put("selectedHomePill", selectedHomePill.coerceIn(0, 2))
            .put("activeToolMenuIds", JSONArray(state.activeToolMenuIds))
            .put("availableToolMenuIds", JSONArray(state.availableToolMenuIds))
            .put("activeBottomToolMenuIds", JSONArray(state.activeBottomToolMenuIds))
            .put("availableBottomToolMenuIds", JSONArray(state.availableBottomToolMenuIds))
            .put("activeToolbarToolIds", JSONArray(state.activeToolbarToolIds))
            .put("availableToolbarToolIds", JSONArray(state.availableToolbarToolIds))
            .put("speedDials", encodeSpeedDials(state.speedDials))
            .put("speedDialFolders", encodeHomeFolders(state.speedDialFolders))
            .put("homeBookmarkFolders", encodeHomeFolders(state.homeBookmarkFolders))
            .put("homeRecentFolders", encodeHomeFolders(state.homeRecentFolders))
            .put("homeBookmarkOrder", JSONArray(state.homeBookmarkOrder))
            .put("homeRecentOrder", JSONArray(state.homeRecentOrder))
            .put("bookmarks", encodeBookmarks(state.bookmarks))
            .put("bookmarkFolders", encodeBookmarkFolders(state.bookmarkFolders))
            .put("tabs", encodeTabs(state.tabs))
            .put("activeTabId", state.activeTabId)
    }

    private fun encodeSpeedDials(items: List<SpeedDialItem>): JSONArray {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("url", item.url)
                    .put("initial", item.initial)
                    .put("colorHex", item.colorHex)
                    .apply { if (item.customIconUrl != null) put("customIconUrl", item.customIconUrl) }
            )
        }
        return arr
    }

    private fun decodeSpeedDials(arr: JSONArray?): List<SpeedDialItem>? {
        if (arr == null) return null
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val url = obj.optString("url")
                if (id.isBlank() || url.isBlank()) continue
                add(
                    SpeedDialItem(
                        id = id,
                        title = obj.optString("title").ifBlank { url },
                        url = url,
                        initial = obj.optString("initial"),
                        colorHex = obj.optLong("colorHex", 0xFF4285F4),
                        customIconUrl = obj.optString("customIconUrl").takeIf { it.isNotBlank() && obj.has("customIconUrl") && !obj.isNull("customIconUrl") }
                    )
                )
            }
        }
    }

    private fun encodeBookmarks(items: List<BookmarkItem>): JSONArray {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("url", item.url)
                    .put("initial", item.initial)
                    .put("colorHex", item.colorHex)
                    .put("showOnHomeScreen", item.showOnHomeScreen)
                    .put("folderId", item.folderId)
                    .put("folderName", item.folderName)
                    .put("timestamp", item.timestamp)
                    .apply {
                        if (item.customIconUrl != null) put("customIconUrl", item.customIconUrl)
                        if (item.posterUrl != null) put("posterUrl", item.posterUrl)
                    }
            )
        }
        return arr
    }

    private fun decodeBookmarks(arr: JSONArray?): List<BookmarkItem>? {
        if (arr == null) return null
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val url = obj.optString("url")
                if (id.isBlank() || url.isBlank()) continue
                add(
                    BookmarkItem(
                        id = id,
                        title = obj.optString("title").ifBlank { url },
                        url = url,
                        initial = obj.optString("initial"),
                        colorHex = obj.optLong("colorHex", 0xFF10B981),
                        customIconUrl = if (obj.has("customIconUrl") && !obj.isNull("customIconUrl")) obj.optString("customIconUrl") else null,
                        posterUrl = if (obj.has("posterUrl") && !obj.isNull("posterUrl")) obj.optString("posterUrl") else null,
                        showOnHomeScreen = obj.optBoolean("showOnHomeScreen", true),
                        folderId = obj.optString("folderId", "folder-mobile"),
                        folderName = obj.optString("folderName", "Mobile Bookmarks"),
                        timestamp = obj.optLong("timestamp", 0L)
                    )
                )
            }
        }
    }

    private fun encodeBookmarkFolders(folders: List<BookmarkFolder>): JSONArray {
        val arr = JSONArray()
        folders.forEach { folder ->
            arr.put(
                JSONObject()
                    .put("id", folder.id)
                    .put("name", folder.name)
                    .put("colorHex", folder.colorHex)
                    .put("isDefault", folder.isDefault)
                    .apply {
                        if (!folder.parentFolderId.isNullOrBlank()) {
                            put("parentFolderId", folder.parentFolderId)
                        }
                    }
            )
        }
        return arr
    }

    private fun decodeBookmarkFolders(arr: JSONArray?): List<BookmarkFolder>? {
        if (arr == null) return null
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val name = obj.optString("name")
                if (id.isBlank() || name.isBlank()) continue
                add(
                    BookmarkFolder(
                        id = id,
                        name = name,
                        colorHex = obj.optLong("colorHex", 0xFF10B981),
                        isDefault = obj.optBoolean("isDefault", false),
                        parentFolderId = obj.optString("parentFolderId").takeIf { it.isNotBlank() }
                    )
                )
            }
        }
    }

    private fun encodeHomeFolders(folders: List<HomeIconFolder>): JSONArray {
        val arr = JSONArray()
        folders.forEach { folder ->
            arr.put(
                JSONObject()
                    .put("id", folder.id)
                    .put("name", folder.name)
                    .put("itemIds", JSONArray(folder.itemIds.distinct()))
            )
        }
        return arr
    }

    private fun decodeHomeFolders(arr: JSONArray?, section: HomeFolderSection): List<HomeIconFolder>? {
        if (arr == null) return null
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val name = obj.optString("name").trim().ifBlank { "Folder" }
                val ids = decodeStringList(obj.optJSONArray("itemIds"))?.distinct().orEmpty()
                val minItems = if (com.example.model.isSyncedHomeFolderId(id)) 1 else 2
                if (id.isNotBlank() && ids.size >= minItems) {
                    add(HomeIconFolder(id = id, name = name, itemIds = ids, section = section))
                }
            }
        }.distinctBy { it.id }
    }

    private fun encodeTabs(tabs: List<BrowserTab>): JSONArray {
        val arr = JSONArray()
        tabs.filterNot { it.isIncognito }.forEach { tab ->
            arr.put(
                JSONObject()
                    .put("id", tab.id)
                    .put("title", tab.title)
                    .put("url", tab.url)
                    .put("isHome", tab.isHome)
                    .put("isPinned", tab.isPinned)
                    .apply {
                        if (tab.groupName != null) put("groupName", tab.groupName)
                        if (tab.groupColorHex != null) put("groupColorHex", tab.groupColorHex)
                    }
            )
        }
        return arr
    }

    private fun decodeTabs(arr: JSONArray?): List<BrowserTab>? {
        if (arr == null) return null
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                if (id.isBlank()) continue
                val url = obj.optString("url").trim()
                add(
                    BrowserTab(
                        id = id,
                        title = obj.optString("title").ifBlank { if (url.isBlank()) "New Tab" else url },
                        url = url,
                        isHome = obj.optBoolean("isHome", url.isBlank()),
                        isIncognito = false,
                        isPinned = obj.optBoolean("isPinned", false),
                        groupName = if (obj.has("groupName") && !obj.isNull("groupName")) obj.optString("groupName") else null,
                        groupColorHex = if (obj.has("groupColorHex") && !obj.isNull("groupColorHex")) obj.optLong("groupColorHex") else null
                    )
                )
            }
        }
    }

    private fun decodeStringList(arr: JSONArray?): List<String>? {
        if (arr == null) return null
        return buildList {
            for (i in 0 until arr.length()) {
                val v = arr.optString(i).trim()
                if (v.isNotEmpty()) add(v)
            }
        }
    }
}
