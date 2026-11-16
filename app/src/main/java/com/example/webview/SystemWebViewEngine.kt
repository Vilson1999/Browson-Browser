package com.example.webview

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.MediaStore
import android.util.Log
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase
import androidx.core.content.FileProvider
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.webkit.WebViewStartUpConfig
import androidx.webkit.WebViewStartUpResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.Executors

data class WebViewEngineInfo(
    val packageName: String = "com.google.android.webview",
    val versionName: String = "System Default",
    val isGoogleWebView: Boolean = true,
    val isWarmedUp: Boolean = false,
    val supportsAlgorithmicDarkening: Boolean = false,
    val supportsSafeBrowsing: Boolean = false,
    val supportsRenderProcessClient: Boolean = false
)

data class WebViewRuntimeConfig(
    val isDesktopSite: Boolean = false,
    val isDarkWeb: Boolean = false,
    val textZoomPercent: Int = 100,
    val javaScriptEnabled: Boolean = true,
    val acceptCookies: Boolean = true,
    val blockThirdPartyCookies: Boolean = true,
    val safeBrowsingEnabled: Boolean = true,
    val isIncognito: Boolean = false,
    val privateBrowsingEnabled: Boolean = isIncognito,
    val forceEnableZoom: Boolean = true
) {
    val isPrivateSession: Boolean
        get() = isIncognito || privateBrowsingEnabled
}

data class ReaderArticle(
    val title: String,
    val byline: String,
    val siteName: String,
    val url: String,
    val paragraphs: List<String>,
    val wordCount: Int,
    val readMinutes: Int
)

data class OfflinePageItem(
    val id: String,
    val title: String,
    val url: String,
    val filePath: String,
    val sizeBytes: Long,
    val savedAt: Long
)

data class ScreenshotResult(
    val bitmap: Bitmap,
    val shareUri: Uri?,
    val displayLocation: String
)

data class TranslateLanguageOption(
    val code: String,
    val name: String
)

sealed interface WebViewCommand {
    data object GoBack : WebViewCommand
    data object GoForward : WebViewCommand
    data object Reload : WebViewCommand
    data object StopLoading : WebViewCommand
    data object CaptureTabPreview : WebViewCommand
    data object SaveAsPdf : WebViewCommand
    data object CaptureScreenshot : WebViewCommand
    data object ExtractReaderContent : WebViewCommand
    data object ExtractHtmlSource : WebViewCommand
    data object SaveOfflineArchive : WebViewCommand
    data class ClearWebData(
        val clearCache: Boolean,
        val clearCookies: Boolean
    ) : WebViewCommand
    data object ClearPrivateSession : WebViewCommand
}

object SystemWebViewEngine {
    private const val TAG = "SystemWebViewEngine"
    private const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val _engineInfo = MutableStateFlow(WebViewEngineInfo())
    val engineInfo: StateFlow<WebViewEngineInfo> = _engineInfo.asStateFlow()

    @Volatile
    private var cachedDefaultMobileUserAgent: String? = null

    val SUPPORTED_TRANSLATE_LANGUAGES = listOf(
        TranslateLanguageOption("en", "English"),
        TranslateLanguageOption("es", "Spanish"),
        TranslateLanguageOption("fr", "French"),
        TranslateLanguageOption("de", "German"),
        TranslateLanguageOption("hi", "Hindi"),
        TranslateLanguageOption("ar", "Arabic"),
        TranslateLanguageOption("pt", "Portuguese"),
        TranslateLanguageOption("ja", "Japanese"),
        TranslateLanguageOption("ko", "Korean"),
        TranslateLanguageOption("zh-CN", "Chinese (Simplified)"),
        TranslateLanguageOption("ru", "Russian"),
        TranslateLanguageOption("it", "Italian")
    )

    fun warmUpSystemWebView(context: Context) {
        val appContext = context.applicationContext
        val pkg = runCatching { WebViewCompat.getCurrentWebViewPackage(appContext) }.getOrNull()
        val pkgName = pkg?.packageName ?: "com.google.android.webview"
        val versionName = pkg?.versionName ?: "System WebView"

        val supportsDark = runCatching {
            WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING) ||
                WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)
        }.getOrDefault(false)
        val supportsSafe = runCatching {
            WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)
        }.getOrDefault(false)
        val supportsRender = runCatching {
            WebViewFeature.isFeatureSupported(WebViewFeature.WEB_VIEW_RENDERER_CLIENT_BASIC_USAGE)
        }.getOrDefault(false)

        _engineInfo.value = WebViewEngineInfo(
            packageName = pkgName,
            versionName = versionName,
            isGoogleWebView = pkgName.contains("google", ignoreCase = true) ||
                pkgName.contains("chrome", ignoreCase = true) ||
                pkgName.contains("webview", ignoreCase = true),
            isWarmedUp = _engineInfo.value.isWarmedUp,
            supportsAlgorithmicDarkening = supportsDark,
            supportsSafeBrowsing = supportsSafe,
            supportsRenderProcessClient = supportsRender
        )

        runCatching {
            val config = WebViewStartUpConfig.Builder(Executors.newSingleThreadExecutor()).build()
            WebViewCompat.startUpWebView(
                appContext,
                config,
                WebViewCompat.WebViewStartUpCallback { result ->
                    if (result != null) {
                        _engineInfo.value = _engineInfo.value.copy(isWarmedUp = true)
                    }
                }
            )
        }.onFailure {
            Log.d(TAG, "startUpWebView not supported on host runtime: ${it.message}")
        }
    }

    fun applySettings(webView: WebView, config: WebViewRuntimeConfig) {
        val settings = webView.settings
        if (cachedDefaultMobileUserAgent == null) {
            cachedDefaultMobileUserAgent = runCatching {
                WebSettings.getDefaultUserAgent(webView.context)
            }.getOrNull() ?: settings.userAgentString
        }

        val isPrivate = config.isPrivateSession
        settings.javaScriptEnabled = config.javaScriptEnabled
        applyPrivateBrowsingFlags(webView, settings, isPrivate)
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.setSupportZoom(config.forceEnableZoom)
        settings.builtInZoomControls = config.forceEnableZoom
        settings.displayZoomControls = false
        settings.textZoom = config.textZoomPercent.coerceIn(50, 250)
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        settings.mediaPlaybackRequiresUserGesture = false
        settings.javaScriptCanOpenWindowsAutomatically = false
        settings.allowFileAccess = true
        settings.allowContentAccess = true

        settings.layoutAlgorithm = if (config.isDesktopSite) {
            WebSettings.LayoutAlgorithm.NORMAL
        } else {
            WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING
        }

        val desiredUa = if (config.isDesktopSite) {
            DESKTOP_USER_AGENT
        } else {
            cachedDefaultMobileUserAgent ?: settings.userAgentString
        }
        if (settings.userAgentString != desiredUa) {
            settings.userAgentString = desiredUa
        }

        // Hardware acceleration and smooth scrolling
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        webView.isVerticalScrollBarEnabled = true
        webView.isHorizontalScrollBarEnabled = true

        // Jetpack Webkit optimizations
        runCatching {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.OFF_SCREEN_PRERASTER)) {
                WebSettingsCompat.setOffscreenPreRaster(settings, true)
            }
        }

        runCatching {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
                WebSettingsCompat.setSafeBrowsingEnabled(settings, config.safeBrowsingEnabled)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                settings.safeBrowsingEnabled = config.safeBrowsingEnabled
            }
        }

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)
            ) {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, config.isDarkWeb)
            } else if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
                @Suppress("DEPRECATION")
                WebSettingsCompat.setForceDark(
                    settings,
                    if (config.isDarkWeb) WebSettingsCompat.FORCE_DARK_ON else WebSettingsCompat.FORCE_DARK_OFF
                )
            }
        }

        runCatching {
            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(config.acceptCookies)
            cookieManager.setAcceptThirdPartyCookies(
                webView,
                config.acceptCookies && !config.blockThirdPartyCookies && !isPrivate
            )
        }
    }

    /**
     * Configures WebSettings and WebView Autofill flags for Private Browsing (Incognito) mode.
     * Disables DOM storage, Web SQL database, form-data persistence, geolocation tracking,
     * Android Autofill exposure, and switches cache to LOAD_NO_CACHE.
     */
    fun applyPrivateBrowsingFlags(
        webView: WebView,
        settings: WebSettings,
        privateBrowsingEnabled: Boolean
    ) {
        settings.domStorageEnabled = !privateBrowsingEnabled
        settings.databaseEnabled = !privateBrowsingEnabled
        settings.cacheMode = if (privateBrowsingEnabled) {
            WebSettings.LOAD_NO_CACHE
        } else {
            WebSettings.LOAD_DEFAULT
        }
        @Suppress("DEPRECATION")
        runCatching {
            settings.saveFormData = !privateBrowsingEnabled
            settings.setGeolocationEnabled(!privateBrowsingEnabled)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            webView.importantForAutofill = if (privateBrowsingEnabled) {
                View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            } else {
                View.IMPORTANT_FOR_AUTOFILL_AUTO
            }
        }
    }

    fun buildSearchUrl(query: String, engineName: String): String {
        val trimmed = query.trim()
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        return when {
            engineName.equals("DuckDuckGo", ignoreCase = true) ->
                "https://duckduckgo.com/?q=$encoded"
            engineName.equals("Bing", ignoreCase = true) ->
                "https://www.bing.com/search?q=$encoded"
            engineName.equals("Brave Search", ignoreCase = true) ->
                "https://search.brave.com/search?q=$encoded"
            engineName.equals("Yahoo", ignoreCase = true) ->
                "https://search.yahoo.com/search?p=$encoded"
            engineName.equals("Ecosia", ignoreCase = true) ->
                "https://www.ecosia.org/search?q=$encoded"
            else ->
                "https://www.google.com/search?q=$encoded"
        }
    }

    fun isValidWebsite(input: String): Boolean =
        resolveValidWebsiteUrl(input, httpsOnly = false) != null

    fun resolveValidWebsiteUrl(input: String, httpsOnly: Boolean = true): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return null

        val lower = trimmed.lowercase()
        if (lower.startsWith("about:") && trimmed.length > "about:".length) {
            return trimmed
        }
        if (lower.startsWith("file://") && trimmed.length > "file://".length) {
            return trimmed
        }

        val hasHttpScheme = lower.startsWith("http://") || lower.startsWith("https://")
        if (!hasHttpScheme && trimmed.contains("://")) {
            return null
        }

        val scheme = when {
            lower.startsWith("https://") -> "https"
            lower.startsWith("http://") -> "http"
            else -> null
        }
        val withoutScheme = when (scheme) {
            "https" -> trimmed.substring(8)
            "http" -> trimmed.substring(7)
            else -> trimmed
        }
        if (withoutScheme.isEmpty()) return null

        val authority = withoutScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        if (authority.isEmpty() || authority.contains("..")) return null

        val hostPort = authority.substringAfterLast('@')
        if (hostPort.isEmpty()) return null

        val host: String
        val portStr: String?
        if (hostPort.startsWith("[")) {
            val closeIdx = hostPort.indexOf(']')
            if (closeIdx <= 1) return null
            host = hostPort.substring(1, closeIdx)
            val rest = hostPort.substring(closeIdx + 1)
            portStr = if (rest.startsWith(":")) rest.substring(1) else if (rest.isEmpty()) null else return null
        } else {
            val colonCount = hostPort.count { it == ':' }
            if (colonCount > 1) return null
            host = hostPort.substringBefore(':')
            portStr = if (colonCount == 1) hostPort.substringAfter(':') else null
        }

        if (portStr != null) {
            val port = portStr.toIntOrNull() ?: return null
            if (port !in 1..65535) return null
        }

        if (!isValidHostName(host)) return null

        val isLocal = host.equals("localhost", ignoreCase = true) ||
            host == "127.0.0.1" ||
            host == "10.0.2.2" ||
            host == "::1"

        val finalScheme = when {
            scheme == "https" -> "https"
            scheme == "http" -> if (httpsOnly && !isLocal) "https" else "http"
            else -> if (isLocal) "http" else "https"
        }

        return "$finalScheme://$withoutScheme"
    }

    fun resolveDesktopUrlIfMobileSubdomain(url: String): String? {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return null
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        val host = uri.host?.lowercase() ?: return null
        val desktopHost = when {
            host == "m.facebook.com" -> "www.facebook.com"
            host == "m.youtube.com" -> "www.youtube.com"
            host.startsWith("m.") && host.count { it == '.' } >= 2 -> {
                val remainder = host.removePrefix("m.")
                if (remainder.startsWith("www.")) remainder else "www.$remainder"
            }
            host.startsWith("mobile.") && host.count { it == '.' } >= 2 -> {
                "www.${host.removePrefix("mobile.")}"
            }
            host.contains(".m.") -> host.replaceFirst(".m.", ".")
            else -> return null
        }
        return uri.buildUpon().authority(
            if (uri.port != -1) "$desktopHost:${uri.port}" else desktopHost
        ).build().toString()
    }

    fun isMalformedWebsiteInput(input: String): Boolean {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return false
        if (resolveValidWebsiteUrl(trimmed, httpsOnly = false) != null) return false

        val lower = trimmed.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            return true
        }
        if (!trimmed.any { it.isWhitespace() } && (trimmed.contains("..") || trimmed.contains("://"))) {
            return true
        }
        return false
    }

    private fun isValidHostName(host: String): Boolean {
        if (host.isEmpty() || host.length > 253) return false
        if (host.equals("localhost", ignoreCase = true)) return true

        // IPv4 validation
        val ipv4Parts = host.split('.')
        if (ipv4Parts.size == 4 && ipv4Parts.all { part -> part.isNotEmpty() && part.all { ch -> ch.isDigit() } }) {
            return ipv4Parts.all { part ->
                val n = part.toIntOrNull() ?: return@all false
                n in 0..255
            }
        }

        // IPv6 validation
        if (host.contains(':')) {
            return host.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' || it == ':' }
        }

        if (!host.contains('.') || host.contains("..") || host.startsWith('.') || host.endsWith('.')) {
            return false
        }

        val labels = host.split('.')
        if (labels.size < 2) return false
        val labelRegex = Regex("^[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?$")
        if (!labels.all { labelRegex.matches(it) }) return false

        val tld = labels.last()
        return tld.length >= 2 && (tld.any { it.isLetter() } || tld.startsWith("xn--", ignoreCase = true))
    }

    fun formatAddressOrSearch(input: String, engineName: String, httpsOnly: Boolean = true): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return ""
        return when {
            trimmed.startsWith("http://", ignoreCase = true) -> {
                if (httpsOnly && !trimmed.startsWith("http://localhost", ignoreCase = true) &&
                    !trimmed.startsWith("http://127.0.0.1", ignoreCase = true)
                ) {
                    "https://" + trimmed.removePrefix("http://").removePrefix("HTTP://")
                } else {
                    trimmed
                }
            }
            trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("file://", ignoreCase = true) ||
                trimmed.startsWith("about:", ignoreCase = true) -> trimmed
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> buildSearchUrl(trimmed, engineName)
        }
    }

    fun buildTranslateUrl(url: String, targetLangCode: String): String {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return ""
        val encoded = URLEncoder.encode(cleanUrl, "UTF-8")
        return "https://translate.google.com/translate?sl=auto&tl=$targetLangCode&u=$encoded"
    }

    fun printOrSaveAsPdf(context: Context, webView: WebView, title: String): Boolean {
        return runCatching {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return false
            val jobName = (title.ifBlank { "Browson_Page" }).take(60)
            val adapter = webView.createPrintDocumentAdapter(jobName)
            printManager.print(jobName, adapter, PrintAttributes.Builder().build())
            true
        }.getOrDefault(false)
    }

    fun captureViewportScreenshot(context: Context, webView: WebView): ScreenshotResult? {
        if (webView.width <= 0 || webView.height <= 0) return null
        return runCatching {
            val bitmap = Bitmap.createBitmap(webView.width, webView.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            webView.draw(canvas)

            val fileName = "browson_${System.currentTimeMillis()}.png"
            val cacheDir = File(context.cacheDir, "screenshots").apply { mkdirs() }
            val cacheFile = File(cacheDir, fileName)
            FileOutputStream(cacheFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }

            val shareUri = runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", cacheFile)
            }.getOrNull()

            var savedLocation = "App Cache (${cacheFile.name})"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Browson")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val mediaUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    if (mediaUri != null) {
                        resolver.openOutputStream(mediaUri)?.use { out ->
                            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                        }
                        values.clear()
                        values.put(MediaStore.Images.Media.IS_PENDING, 0)
                        resolver.update(mediaUri, values, null, null)
                        savedLocation = "Pictures/Browson/$fileName"
                    }
                }
            }

            ScreenshotResult(
                bitmap = bitmap,
                shareUri = shareUri,
                displayLocation = savedLocation
            )
        }.getOrNull()
    }

    fun extractHtmlSource(webView: WebView, onExtracted: (String) -> Unit) {
        val script = "(function(){ return document.documentElement ? document.documentElement.outerHTML : ''; })();"
        webView.evaluateJavascript(script) { raw ->
            val decoded = decodeJsStringResult(raw)
            onExtracted(decoded)
        }
    }

    fun extractReaderContent(webView: WebView, currentUrl: String, onExtracted: (ReaderArticle?) -> Unit) {
        val script = """
            (function() {
                try {
                    var title = document.title || '';
                    var article = document.querySelector('article') || document.querySelector('main') || document.body;
                    var bylineEl = document.querySelector('[rel="author"], .author, .byline, meta[name="author"]');
                    var byline = bylineEl ? (bylineEl.content || bylineEl.innerText || '') : '';
                    var siteEl = document.querySelector('meta[property="og:site_name"]');
                    var siteName = siteEl ? (siteEl.content || '') : (window.location.hostname || '');
                    var nodes = article ? article.querySelectorAll('h1, h2, h3, p, li, blockquote') : [];
                    var paragraphs = [];
                    for (var i = 0; i < nodes.length; i++) {
                        var text = (nodes[i].innerText || '').trim().replace(/\s+/g, ' ');
                        if (text.length >= 20 && paragraphs.indexOf(text) === -1) {
                            paragraphs.push(text);
                        }
                    }
                    if (paragraphs.length === 0 && article) {
                        var fallback = (article.innerText || '').split(/\n+/).map(function(s){ return s.trim(); }).filter(function(s){ return s.length > 20; });
                        paragraphs = fallback.slice(0, 120);
                    }
                    return JSON.stringify({
                        title: title,
                        byline: byline.trim(),
                        siteName: siteName.trim(),
                        paragraphs: paragraphs.slice(0, 150)
                    });
                } catch (e) {
                    return '';
                }
            })();
        """.trimIndent()
        webView.evaluateJavascript(script) { raw ->
            val jsonStr = decodeJsStringResult(raw)
            val parsed = parseReaderJson(jsonStr, currentUrl)
            onExtracted(parsed)
        }
    }

    internal fun parseReaderJson(jsonStr: String, currentUrl: String): ReaderArticle? {
        if (jsonStr.isBlank()) return null
        return runCatching {
            val obj = JSONObject(jsonStr)
            val title = obj.optString("title").ifBlank { currentUrl }
            val byline = obj.optString("byline")
            val siteName = obj.optString("siteName")
            val array = obj.optJSONArray("paragraphs") ?: JSONArray()
            val paragraphs = buildList {
                for (i in 0 until array.length()) {
                    val p = array.optString(i).trim()
                    if (p.isNotEmpty()) add(p)
                }
            }
            if (paragraphs.isEmpty()) return null
            val wordCount = paragraphs.sumOf { it.split(Regex("\\s+")).size }
            val readMinutes = ((wordCount / 200.0).let { kotlin.math.ceil(it).toInt() }).coerceAtLeast(1)
            ReaderArticle(
                title = title,
                byline = byline,
                siteName = siteName,
                url = currentUrl,
                paragraphs = paragraphs,
                wordCount = wordCount,
                readMinutes = readMinutes
            )
        }.getOrNull()
    }

    internal fun decodeJsStringResult(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return ""
        return runCatching {
            val tokener = JSONTokener(raw).nextValue()
            tokener as? String ?: raw
        }.getOrDefault(raw)
    }

    // Offline Pages (.mht web archive storage via WebView.saveWebArchive)
    fun saveOfflineArchive(
        context: Context,
        webView: WebView,
        title: String,
        url: String,
        onResult: (OfflinePageItem?) -> Unit
    ) {
        val dir = File(context.filesDir, "offline_pages").apply { mkdirs() }
        val id = UUID.randomUUID().toString()
        val archiveFile = File(dir, "$id.mht")
        webView.saveWebArchive(archiveFile.absolutePath, false) { savedPath ->
            if (savedPath.isNullOrBlank() || !File(savedPath).exists()) {
                onResult(null)
                return@saveWebArchive
            }
            val file = File(savedPath)
            val item = OfflinePageItem(
                id = id,
                title = title.ifBlank { url }.take(120),
                url = url,
                filePath = file.absolutePath,
                sizeBytes = file.length(),
                savedAt = System.currentTimeMillis()
            )
            saveOfflineIndexItem(context, item)
            onResult(item)
        }
    }

    fun loadOfflinePages(context: Context): List<OfflinePageItem> {
        val indexFile = File(File(context.filesDir, "offline_pages"), "index.json")
        if (!indexFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(indexFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val filePath = obj.optString("filePath")
                    if (filePath.isNotBlank() && File(filePath).exists()) {
                        add(
                            OfflinePageItem(
                                id = obj.getString("id"),
                                title = obj.optString("title"),
                                url = obj.optString("url"),
                                filePath = filePath,
                                sizeBytes = obj.optLong("sizeBytes"),
                                savedAt = obj.optLong("savedAt")
                            )
                        )
                    }
                }
            }.sortedByDescending { it.savedAt }
        }.getOrDefault(emptyList())
    }

    fun deleteOfflinePage(context: Context, id: String): List<OfflinePageItem> {
        val current = loadOfflinePages(context)
        val target = current.firstOrNull { it.id == id }
        target?.let { runCatching { File(it.filePath).delete() } }
        val updated = current.filterNot { it.id == id }
        writeOfflineIndex(context, updated)
        return updated
    }

    private fun saveOfflineIndexItem(context: Context, item: OfflinePageItem) {
        val updated = listOf(item) + loadOfflinePages(context).filterNot { it.id == item.id }
        writeOfflineIndex(context, updated)
    }

    private fun writeOfflineIndex(context: Context, items: List<OfflinePageItem>) {
        val dir = File(context.filesDir, "offline_pages").apply { mkdirs() }
        val indexFile = File(dir, "index.json")
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("url", item.url)
                    put("filePath", item.filePath)
                    put("sizeBytes", item.sizeBytes)
                    put("savedAt", item.savedAt)
                }
            )
        }
        runCatching { indexFile.writeText(arr.toString()) }
    }

    fun getCookiesForUrl(url: String): String {
        if (url.isBlank()) return ""
        return runCatching { CookieManager.getInstance().getCookie(url) ?: "" }.getOrDefault("")
    }

    fun clearAllWebViewData(
        webView: WebView? = null,
        clearCache: Boolean = true,
        clearCookies: Boolean = true,
        onComplete: () -> Unit = {}
    ) {
        if (clearCache) {
            runCatching {
                webView?.clearCache(true)
                webView?.clearFormData()
                webView?.clearHistory()
                WebStorage.getInstance().deleteAllData()
            }
        }
        if (clearCookies) {
            runCatching {
                val cookieManager = CookieManager.getInstance()
                cookieManager.removeAllCookies {
                    cookieManager.flush()
                    onComplete()
                }
                return
            }
        }
        onComplete()
    }

    fun clearPrivateBrowsingSession(
        context: Context,
        webView: WebView? = null,
        onComplete: () -> Unit = {}
    ) {
        runCatching {
            webView?.stopLoading()
            webView?.clearHistory()
            webView?.clearFormData()
            webView?.clearCache(true)
            webView?.clearSslPreferences()
            WebStorage.getInstance().deleteAllData()
            @Suppress("DEPRECATION")
            val webDb = WebViewDatabase.getInstance(context.applicationContext)
            @Suppress("DEPRECATION")
            webDb?.clearFormData()
            @Suppress("DEPRECATION")
            webDb?.clearHttpAuthUsernamePassword()
        }
        runCatching {
            val cookieManager = CookieManager.getInstance()
            cookieManager.removeSessionCookies {
                cookieManager.flush()
                onComplete()
            }
            return
        }
        onComplete()
    }

    fun buildShareUrlIntent(title: String, url: String): Intent {
        val cleanUrl = url.trim()
        val cleanTitle = title.trim().ifBlank { cleanUrl }
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, cleanUrl)
            putExtra(Intent.EXTRA_SUBJECT, cleanTitle)
            putExtra(Intent.EXTRA_TITLE, cleanTitle)
        }
    }

    fun sharePageUrl(context: Context, title: String, url: String): Boolean {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return false
        return runCatching {
            val sendIntent = buildShareUrlIntent(title, cleanUrl)
            val chooser = Intent.createChooser(sendIntent, "Share via").apply {
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }
}
