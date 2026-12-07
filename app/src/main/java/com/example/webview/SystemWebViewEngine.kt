package com.example.webview

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.MediaStore
import android.util.Log
import android.view.View
import android.view.ViewGroup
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
import java.io.ByteArrayOutputStream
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
    val forceEnableZoom: Boolean = true,
    val webZoomPercent: Int = 100,
    val httpsOnlyMode: Boolean = false,
    val allowFileAccess: Boolean = false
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
    data object SaveAsPdf : WebViewCommand
    data object CaptureScreenshot : WebViewCommand
    data object CaptureTabPreview : WebViewCommand
    data object ExtractReaderContent : WebViewCommand
    data object ExtractHtmlSource : WebViewCommand
    data object SaveOfflineArchive : WebViewCommand
    data class ClearWebData(
        val clearCache: Boolean,
        val clearCookies: Boolean
    ) : WebViewCommand
    data object ClearPrivateSession : WebViewCommand
}

class TabWebViewSession(
    val webView: WebView,
    var loadedNavId: Long = -1L,
    var loadedUrl: String = "",
    var pageTitle: String = "",
    var currentDisplayUrl: String = "",
    var isLoading: Boolean = false,
    var hasPageCommitted: Boolean = false,
    var pageError: String? = null,
    var progress: Float = 0f,
    var wasReaderApplied: Boolean = false,
    var lastAppliedBgArgb: Int? = null,
    var lastAppliedConfig: Pair<WebViewRuntimeConfig, Boolean>? = null,
    var lastDesktopMode: Boolean? = null
)

class TabWebViewPool {
    private val sessions = linkedMapOf<String, TabWebViewSession>()

    fun get(tabId: String): TabWebViewSession? = sessions[tabId]

    fun getOrCreate(tabId: String, factory: () -> WebView): TabWebViewSession {
        return sessions.getOrPut(tabId) { TabWebViewSession(webView = factory()) }
    }

    fun retainOnlyTabs(activeWebTabIds: Set<String>) {
        val toRemove = sessions.keys.filter { it !in activeWebTabIds }
        toRemove.forEach { id ->
            sessions.remove(id)?.webView?.let { wv ->
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.stopLoading()
                wv.destroy()
            }
        }
    }

    fun pauseOthers(activeTabId: String?) {
        sessions.forEach { (id, session) ->
            if (id == activeTabId) {
                runCatching { session.webView.onResume() }
            } else {
                runCatching { session.webView.onPause() }
            }
        }
    }

    fun destroyAll() {
        val all = sessions.values.toList()
        sessions.clear()
        all.forEach { session ->
            (session.webView.parent as? ViewGroup)?.removeView(session.webView)
            session.webView.stopLoading()
            session.webView.destroy()
        }
    }
}

object SystemWebViewEngine {
    private const val TAG = "SystemWebViewEngine"
    private const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private const val MOBILE_CHROME_FALLBACK_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 15; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val _engineInfo = MutableStateFlow(WebViewEngineInfo())
    val engineInfo: StateFlow<WebViewEngineInfo> = _engineInfo.asStateFlow()

    @Volatile
    private var cachedDefaultMobileUserAgent: String? = null

    internal fun sanitizeMobileUserAgent(rawUserAgent: String?): String {
        val raw = rawUserAgent?.trim().orEmpty()
        if (raw.isEmpty()) return MOBILE_CHROME_FALLBACK_USER_AGENT
        val sanitized = raw
            .replace(Regex(";\\s*wv(?=\\s*[;)])", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*Version/\\d+(?:\\.\\d+)*\\s*", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\(\\s*;\\s*"), "(")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
        return sanitized.ifEmpty { MOBILE_CHROME_FALLBACK_USER_AGENT }
    }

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
                WebViewCompat.WebViewStartUpCallback { _ ->
                    _engineInfo.value = _engineInfo.value.copy(isWarmedUp = true)
                }
            )
        }.onFailure {
            Log.d(TAG, "startUpWebView not supported on host runtime: ${it.message}")
        }
    }

    fun applySettings(webView: WebView, config: WebViewRuntimeConfig) {
        val settings = webView.settings
        if (cachedDefaultMobileUserAgent == null) {
            val rawDefault = runCatching {
                WebSettings.getDefaultUserAgent(webView.context)
            }.getOrNull() ?: settings.userAgentString
            cachedDefaultMobileUserAgent = sanitizeMobileUserAgent(rawDefault)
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
        settings.mixedContentMode = if (config.httpsOnlyMode) {
            WebSettings.MIXED_CONTENT_NEVER_ALLOW
        } else {
            WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        }
        settings.mediaPlaybackRequiresUserGesture = false
        settings.javaScriptCanOpenWindowsAutomatically = false
        settings.allowFileAccess = config.allowFileAccess
        settings.allowContentAccess = true

        val desiredUa = if (config.isDesktopSite) {
            DESKTOP_USER_AGENT
        } else {
            cachedDefaultMobileUserAgent ?: settings.userAgentString
        }
        if (settings.userAgentString != desiredUa) {
            settings.userAgentString = desiredUa
        }
        settings.layoutAlgorithm = if (config.isDesktopSite) {
            WebSettings.LayoutAlgorithm.NORMAL
        } else {
            WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING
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

    private val HOST_LABEL_REGEX = Regex("^[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?$")
    private val TLD_REGEX = Regex("^[a-zA-Z]{2,63}$")
    private val IPV4_REGEX = Regex(
        "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$"
    )

    fun isValidWebsite(input: String): Boolean {
        val trimmed = input.trim()
        if (trimmed.isEmpty() || trimmed.contains(" ")) return false
        if (trimmed.equals("about:blank", ignoreCase = true)) return true

        val lower = trimmed.lowercase()
        val hasExplicitScheme = lower.contains("://")
        if (hasExplicitScheme && !lower.startsWith("http://") && !lower.startsWith("https://")) {
            return false
        }
        if (!hasExplicitScheme && (
                lower.startsWith("javascript:") ||
                    lower.startsWith("ftp:") ||
                    lower.startsWith("data:") ||
                    lower.startsWith("://")
                )
        ) {
            return false
        }

        val candidate = if (hasExplicitScheme) trimmed else "https://$trimmed"
        val authorityAndPath = candidate.substringBefore('?').substringBefore('#')
        val uri = runCatching { java.net.URI(candidate) }.getOrNull()
            ?: runCatching { java.net.URI(authorityAndPath) }.getOrNull()
            ?: return false
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return false
        if (uri.port < -1 || uri.port > 65535) return false

        if (host.equals("localhost", ignoreCase = true)) return true
        if (IPV4_REGEX.matches(host)) return true
        if (host.startsWith(".") || host.endsWith(".") || host.contains("..")) return false

        val labels = host.split(".")
        if (labels.size < 2) return false
        if (!labels.all { HOST_LABEL_REGEX.matches(it) }) return false
        return TLD_REGEX.matches(labels.last())
    }

    fun isMalformedWebsiteInput(input: String): Boolean {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return false
        if (isValidWebsite(trimmed)) return false

        val lower = trimmed.lowercase()
        if (lower.contains("://") ||
            lower.startsWith("http:") ||
            lower.startsWith("https:") ||
            lower.startsWith("www.") ||
            lower.startsWith("javascript:") ||
            lower.startsWith("ftp:") ||
            lower.startsWith("data:")
        ) {
            return true
        }

        return !trimmed.contains(" ") &&
            trimmed.contains(".") &&
            !trimmed.all { it.isDigit() || it == '.' }
    }

    fun resolveValidWebsiteUrl(input: String, httpsOnly: Boolean = true): String? {
        val trimmed = input.trim()
        if (!isValidWebsite(trimmed)) return null
        if (trimmed.equals("about:blank", ignoreCase = true)) return "about:blank"

        return when {
            trimmed.startsWith("http://", ignoreCase = true) -> {
                if (httpsOnly &&
                    !trimmed.startsWith("http://localhost", ignoreCase = true) &&
                    !trimmed.startsWith("http://127.0.0.1", ignoreCase = true)
                ) {
                    "https://" + trimmed.substring(7)
                } else {
                    "http://" + trimmed.substring(7)
                }
            }
            trimmed.startsWith("https://", ignoreCase = true) -> {
                "https://" + trimmed.substring(8)
            }
            trimmed.startsWith("localhost", ignoreCase = true) ||
                trimmed.startsWith("127.0.0.1") -> {
                "http://$trimmed"
            }
            else -> "https://$trimmed"
        }
    }

    fun formatAddressOrSearch(input: String, engineName: String, httpsOnly: Boolean = true): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return ""
        val validUrl = resolveValidWebsiteUrl(trimmed, httpsOnly = httpsOnly)
        if (validUrl != null) return validUrl
        return when {
            trimmed.startsWith("file://", ignoreCase = true) ||
                trimmed.startsWith("about:", ignoreCase = true) ||
                trimmed.startsWith("view-source:", ignoreCase = true) -> trimmed
            else -> buildSearchUrl(trimmed, engineName)
        }
    }

    fun buildTranslateUrl(url: String, targetLangCode: String): String {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return ""
        val encoded = URLEncoder.encode(cleanUrl, "UTF-8")
        return "https://translate.google.com/translate?sl=auto&tl=$targetLangCode&u=$encoded"
    }

    fun buildShareUrlIntent(title: String?, url: String): Intent {
        val cleanTitle = title?.trim().orEmpty()
        val cleanUrl = url.trim()
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, cleanUrl)
            if (cleanTitle.isNotEmpty()) {
                putExtra(Intent.EXTRA_SUBJECT, cleanTitle)
                putExtra(Intent.EXTRA_TITLE, cleanTitle)
            }
        }
    }

    fun sharePageUrl(context: Context, title: String?, url: String): Boolean {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) return false
        return runCatching {
            val sendIntent = buildShareUrlIntent(title, cleanUrl)
            val chooser = Intent.createChooser(sendIntent, "Share URL").apply {
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun extractCleanDomain(url: String): String {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return ""
        val host = runCatching { Uri.parse(trimmed).host }.getOrNull()
        if (!host.isNullOrBlank()) {
            return if (host.startsWith("www.", ignoreCase = true)) host.substring(4) else host
        }
        val withoutScheme = when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed.substring(8)
            trimmed.startsWith("http://", ignoreCase = true) -> trimmed.substring(7)
            else -> trimmed
        }
        val hostPart = withoutScheme
            .substringBefore("/")
            .substringBefore("?")
            .substringBefore("#")
        return (if (hostPart.startsWith("www.", ignoreCase = true)) hostPart.substring(4) else hostPart)
            .ifBlank { trimmed }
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

    fun captureTabPreviewBitmap(
        webView: WebView,
        maxWidthPx: Int = 200,
        jpegQuality: Int = 40,
        backgroundColor: Int = android.graphics.Color.WHITE
    ): Bitmap? {
        if (webView.width <= 0 || webView.height <= 0) return null
        return runCatching {
            val targetWidth = minOf(webView.width, maxWidthPx).coerceAtLeast(1)
            val scale = targetWidth.toFloat() / webView.width.toFloat()
            val targetHeight = (webView.height * scale).toInt().coerceAtLeast(1)
            val rawBitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.RGB_565)
            val canvas = Canvas(rawBitmap)
            canvas.drawColor(backgroundColor)
            canvas.scale(scale, scale)
            webView.draw(canvas)

            if (jpegQuality in 1..99) {
                val baos = ByteArrayOutputStream()
                if (rawBitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, baos)) {
                    val bytes = baos.toByteArray()
                    val opts = BitmapFactory.Options().apply {
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    val compressed = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    if (compressed != null) {
                        if (compressed !== rawBitmap) rawBitmap.recycle()
                        return@runCatching compressed
                    }
                }
            }
            rawBitmap
        }.getOrNull()
    }

    fun resolveDesktopUrlIfMobileSubdomain(currentUrl: String?): String? {
        val raw = currentUrl?.trim() ?: return null
        if (raw.isBlank() || !raw.startsWith("http", ignoreCase = true)) return null
        val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return null
        val host = uri.host ?: return null
        val newHost = when {
            host.startsWith("mobile.", ignoreCase = true) -> host.substring(7)
            host.startsWith("m.", ignoreCase = true) -> {
                val remainder = host.substring(2)
                if (remainder.count { it == '.' } >= 1) "www.$remainder" else null
            }
            host.contains(".m.", ignoreCase = true) -> host.replaceFirst(".m.", ".", ignoreCase = true)
            else -> null
        } ?: return null
        return uri.buildUpon().authority(newHost).build().toString()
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

    fun isYouTubeHost(url: String?): Boolean {
        val raw = url?.trim() ?: return false
        if (raw.isBlank()) return false
        val host = runCatching { Uri.parse(raw).host?.lowercase() }.getOrNull() ?: return false
        return host == "youtube.com" ||
            host.endsWith(".youtube.com") ||
            host == "youtu.be" ||
            host.endsWith(".youtu.be")
    }

    fun buildWebZoomJs(zoomPercent: Int, forceEnablePinchZoom: Boolean = true): String {
        val clampedZoom = zoomPercent.coerceIn(50, 200)
        val zoomValue = if (clampedZoom == 100) "" else "$clampedZoom%"
        val allowPinch = if (forceEnablePinchZoom) "true" else "false"
        val isCustomZoom = if (clampedZoom != 100) "true" else "false"
        return """
            (function() {
                try {
                    if (document.documentElement) {
                        document.documentElement.style.zoom = '$zoomValue';
                    }
                    var host = (window.location && window.location.hostname || '').toLowerCase();
                    var isYt = host === 'youtube.com' || host.endsWith('.youtube.com') || host === 'youtu.be';
                    if ($allowPinch && (!isYt || $isCustomZoom)) {
                        var meta = document.querySelector('meta[name="viewport"]');
                        if (meta) {
                            var content = meta.getAttribute('content') || '';
                            var parts = content.split(',').map(function(p) { return p.trim(); }).filter(function(p) {
                                return p && !/^user-scalable\s*=/i.test(p) && !/^maximum-scale\s*=/i.test(p);
                            });
                            parts.push('user-scalable=yes');
                            parts.push('maximum-scale=5.0');
                            meta.setAttribute('content', parts.join(', '));
                        }
                    }
                } catch (e) {}
            })();
        """.trimIndent()
    }

    fun buildYouTubeLayoutFixJs(): String = """
        (function() {
            try {
                var host = (window.location && window.location.hostname || '').toLowerCase();
                var isYt = host === 'youtube.com' || host.endsWith('.youtube.com') ||
                           host === 'youtu.be' || host.endsWith('.youtu.be') ||
                           host === 'youtube-nocookie.com' || host.endsWith('.youtube-nocookie.com');
                if (!isYt) return;

                var CSS_ID = 'browson-yt-watch-layout-css';
                var CSS_TEXT = [
                    'button.ytp-unmute, .ytp-unmute, .ytp-unmute-inner, .ytp-unmute-icon, .ytm-unmute-icon, .ytp-mobile-unmute-button {',
                    '  display: none !important;',
                    '  opacity: 0 !important;',
                    '  visibility: hidden !important;',
                    '  pointer-events: none !important;',
                    '}',
                    'html.browson-yt-watch, html.browson-yt-watch body,',
                    'html.browson-yt-results, html.browson-yt-results body {',
                    '  -webkit-text-size-adjust: 100% !important;',
                    '  text-size-adjust: 100% !important;',
                    '}',
                    'html.browson-yt-watch:not(:fullscreen) #player-container-id,',
                    'html.browson-yt-watch:not(:fullscreen) .player-container,',
                    'html.browson-yt-watch:not(:fullscreen) #player,',
                    'html.browson-yt-watch:not(:fullscreen) ytm-player#player {',
                    '  width: 100% !important;',
                    '  max-width: 100vw !important;',
                    '  min-width: 100% !important;',
                    '  left: 0 !important;',
                    '  right: 0 !important;',
                    '  margin-left: 0 !important;',
                    '  margin-right: 0 !important;',
                    '  padding-left: 0 !important;',
                    '  padding-right: 0 !important;',
                    '  box-sizing: border-box !important;',
                    '}',
                    'html.browson-yt-watch:not(:fullscreen) #player.player-size,',
                    'html.browson-yt-watch:not(:fullscreen) .player-size {',
                    '  position: relative !important;',
                    '  width: 100% !important;',
                    '  height: auto !important;',
                    '  min-height: 0 !important;',
                    '  max-height: none !important;',
                    '  aspect-ratio: 16 / 9 !important;',
                    '  padding-bottom: 0 !important;',
                    '  overflow: hidden !important;',
                    '}',
                    'html.browson-yt-watch:not(:fullscreen) #movie_player:not(.ytp-fullscreen),',
                    'html.browson-yt-watch:not(:fullscreen) .html5-video-player:not(.ytp-fullscreen),',
                    'html.browson-yt-watch:not(:fullscreen) #movie_player:not(.ytp-fullscreen) .html5-video-container,',
                    'html.browson-yt-watch:not(:fullscreen) #player-control-overlay,',
                    'html.browson-yt-watch:not(:fullscreen) ytm-custom-control {',
                    '  position: absolute !important;',
                    '  inset: 0 !important;',
                    '  width: 100% !important;',
                    '  height: 100% !important;',
                    '  min-width: 100% !important;',
                    '  min-height: 100% !important;',
                    '  left: 0 !important;',
                    '  top: 0 !important;',
                    '}',
                    'html.browson-yt-watch:not(:fullscreen) #movie_player:not(.ytp-fullscreen) video.html5-main-video {',
                    '  position: absolute !important;',
                    '  inset: 0 !important;',
                    '  width: 100% !important;',
                    '  height: 100% !important;',
                    '  left: 0 !important;',
                    '  top: 0 !important;',
                    '  margin: 0 !important;',
                    '  object-fit: contain !important;',
                    '  transform: none !important;',
                    '}',
                    'html.browson-yt-watch ytm-single-column-watch-next-results-renderer,',
                    'html.browson-yt-watch ytm-watch-next-secondary-results-renderer,',
                    'html.browson-yt-watch ytm-item-section-renderer[section-identifier="related-items"] {',
                    '  width: 100% !important;',
                    '  max-width: 100vw !important;',
                    '  box-sizing: border-box !important;',
                    '  overflow-x: hidden !important;',
                    '}',
                    'html.browson-yt-watch ytm-item-section-renderer[section-identifier="related-items"] ytm-compact-video-renderer,',
                    'html.browson-yt-watch ytm-item-section-renderer[section-identifier="related-items"] ytm-video-with-context-renderer,',
                    'html.browson-yt-watch ytm-item-section-renderer[section-identifier="related-items"] ytm-lockup-view-model,',
                    'html.browson-yt-watch ytm-watch-next-secondary-results-renderer ytm-compact-video-renderer,',
                    'html.browson-yt-watch ytm-watch-next-secondary-results-renderer ytm-video-with-context-renderer,',
                    'html.browson-yt-watch ytm-watch-next-secondary-results-renderer ytm-lockup-view-model,',
                    'html.browson-yt-watch ytm-watch-next-secondary-results-renderer yt-lockup-view-model {',
                    '  width: 100% !important;',
                    '  max-width: 100% !important;',
                    '  float: none !important;',
                    '  box-sizing: border-box !important;',
                    '}',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list,',
                    'html.browson-yt-results ytm-search ytm-rich-grid-renderer > #contents {',
                    '  display: grid !important;',
                    '  grid-template-columns: repeat(2, minmax(0, 1fr)) !important;',
                    '  gap: 12px 10px !important;',
                    '  padding: 8px 12px !important;',
                    '  box-sizing: border-box !important;',
                    '  width: 100% !important;',
                    '  align-items: start !important;',
                    '}',
                    '@media (min-width: 600px) {',
                    '  html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list,',
                    '  html.browson-yt-results ytm-search ytm-rich-grid-renderer > #contents {',
                    '    grid-template-columns: repeat(3, minmax(0, 1fr)) !important;',
                    '    gap: 16px 12px !important;',
                    '  }',
                    '}',
                    '@media (min-width: 900px) {',
                    '  html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list,',
                    '  html.browson-yt-results ytm-search ytm-rich-grid-renderer > #contents {',
                    '    grid-template-columns: repeat(4, minmax(0, 1fr)) !important;',
                    '  }',
                    '}',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > *,',
                    'html.browson-yt-results ytm-search ytm-rich-grid-renderer > #contents > * {',
                    '  grid-column: 1 / -1 !important;',
                    '  min-width: 0 !important;',
                    '  max-width: 100% !important;',
                    '  box-sizing: border-box !important;',
                    '}',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-video-with-context-renderer,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-compact-video-renderer,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-compact-playlist-renderer,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-compact-radio-renderer,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-lockup-view-model,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > yt-lockup-view-model,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-rich-item-renderer,',
                    'html.browson-yt-results ytm-search ytm-rich-grid-renderer > #contents > ytm-rich-item-renderer {',
                    '  grid-column: span 1 !important;',
                    '  display: block !important;',
                    '  width: 100% !important;',
                    '  max-width: 100% !important;',
                    '  min-width: 0 !important;',
                    '  height: auto !important;',
                    '  padding: 0 !important;',
                    '  margin: 0 !important;',
                    '  box-sizing: border-box !important;',
                    '}',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-video-with-context-renderer .media-item,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-video-with-context-renderer ytm-media-item,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-compact-video-renderer .compact-media-item,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-compact-playlist-renderer .compact-media-item,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-compact-radio-renderer .compact-media-item,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-lockup-view-model .yt-lockup-view-model,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-lockup-view-model .yt-lockup-view-model--horizontal,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > yt-lockup-view-model .yt-lockup-view-model,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > yt-lockup-view-model .yt-lockup-view-model--horizontal {',
                    '  display: flex !important;',
                    '  flex-direction: column !important;',
                    '  align-items: stretch !important;',
                    '  gap: 6px !important;',
                    '  width: 100% !important;',
                    '  max-width: 100% !important;',
                    '  height: auto !important;',
                    '  padding: 0 !important;',
                    '  margin: 0 !important;',
                    '  box-sizing: border-box !important;',
                    '}',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-video-with-context-renderer .media-item-thumbnail-container,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-video-with-context-renderer a.media-item-thumbnail-container,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-compact-video-renderer .compact-media-item-image,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-compact-playlist-renderer .compact-media-item-image,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-compact-radio-renderer .compact-media-item-image,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-lockup-view-model .yt-lockup-view-model__content-image,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > yt-lockup-view-model .yt-lockup-view-model__content-image {',
                    '  display: block !important;',
                    '  position: relative !important;',
                    '  width: 100% !important;',
                    '  max-width: 100% !important;',
                    '  min-width: 0 !important;',
                    '  flex: none !important;',
                    '  height: auto !important;',
                    '  padding: 0 !important;',
                    '  margin: 0 !important;',
                    '  aspect-ratio: 16 / 9 !important;',
                    '  border-radius: 8px !important;',
                    '  overflow: hidden !important;',
                    '}',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-video-with-context-renderer .video-thumbnail-container-large,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-video-with-context-renderer ytm-thumbnail-cover,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-compact-video-renderer .video-thumbnail-container-compact,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-compact-video-renderer ytm-thumbnail-cover,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-compact-playlist-renderer ytm-thumbnail-cover,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-lockup-view-model yt-thumbnail-view-model,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-lockup-view-model .ytThumbnailViewModelHost,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-lockup-view-model .ytThumbnailViewModelImage,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > yt-lockup-view-model yt-thumbnail-view-model,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > yt-lockup-view-model .ytThumbnailViewModelHost,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > yt-lockup-view-model .ytThumbnailViewModelImage {',
                    '  display: block !important;',
                    '  position: relative !important;',
                    '  width: 100% !important;',
                    '  max-width: 100% !important;',
                    '  min-width: 0 !important;',
                    '  height: 100% !important;',
                    '  padding: 0 !important;',
                    '  margin: 0 !important;',
                    '  aspect-ratio: 16 / 9 !important;',
                    '  border-radius: 8px !important;',
                    '  overflow: hidden !important;',
                    '}',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > * .video-thumbnail-bg {',
                    '  position: absolute !important;',
                    '  inset: 0 !important;',
                    '  width: 100% !important;',
                    '  height: 100% !important;',
                    '}',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-video-with-context-renderer .video-thumbnail-img,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-compact-video-renderer .video-thumbnail-img,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-compact-playlist-renderer .video-thumbnail-img,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-compact-radio-renderer .video-thumbnail-img,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-lockup-view-model .yt-core-image,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > yt-lockup-view-model .yt-core-image {',
                    '  position: absolute !important;',
                    '  inset: 0 !important;',
                    '  left: 0 !important;',
                    '  top: 0 !important;',
                    '  right: 0 !important;',
                    '  bottom: 0 !important;',
                    '  transform: none !important;',
                    '  margin: 0 !important;',
                    '  width: 100% !important;',
                    '  max-width: 100% !important;',
                    '  height: 100% !important;',
                    '  max-height: 100% !important;',
                    '  object-fit: cover !important;',
                    '  display: block !important;',
                    '}',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-video-with-context-renderer .details,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-compact-video-renderer .compact-media-item-metadata,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-compact-playlist-renderer .compact-media-item-metadata,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-compact-radio-renderer .compact-media-item-metadata,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-lockup-view-model .yt-lockup-view-model__metadata,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > yt-lockup-view-model .yt-lockup-view-model__metadata {',
                    '  display: flex !important;',
                    '  flex-direction: row !important;',
                    '  align-items: flex-start !important;',
                    '  flex: none !important;',
                    '  min-width: 0 !important;',
                    '  width: 100% !important;',
                    '  height: auto !important;',
                    '  margin: 0 !important;',
                    '  padding: 0 2px !important;',
                    '  box-sizing: border-box !important;',
                    '}',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-video-with-context-renderer .media-channel-thumbnail,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > ytm-lockup-view-model .yt-lockup-metadata-view-model__avatar,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > yt-lockup-view-model .yt-lockup-metadata-view-model__avatar {',
                    '  display: none !important;',
                    '}',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > * .media-item-info,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > * .compact-media-item-metadata-content,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > * .yt-lockup-metadata-view-model__text-container {',
                    '  flex: 1 1 0% !important;',
                    '  min-width: 0 !important;',
                    '  width: auto !important;',
                    '}',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > * .media-item-headline,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > * .compact-media-item-headline,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > * .yt-lockup-metadata-view-model__title {',
                    '  font-size: 13px !important;',
                    '  line-height: 1.3 !important;',
                    '  display: -webkit-box !important;',
                    '  -webkit-line-clamp: 2 !important;',
                    '  -webkit-box-orient: vertical !important;',
                    '  overflow: hidden !important;',
                    '  margin: 0 0 2px 0 !important;',
                    '}',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > * .media-item-metadata,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > * .compact-media-item-byline,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > * .compact-media-item-facts,',
                    'html.browson-yt-results ytm-search ytm-item-section-renderer > lazy-list > * .yt-content-metadata-view-model {',
                    '  font-size: 11px !important;',
                    '  line-height: 1.3 !important;',
                    '}'
                ].join('\n');

                function ensureCss() {
                    var existing = document.getElementById(CSS_ID);
                    if (!existing) {
                        var s = document.createElement('style');
                        s.id = CSS_ID;
                        s.textContent = CSS_TEXT;
                        (document.head || document.documentElement).appendChild(s);
                    } else if (existing.textContent !== CSS_TEXT) {
                        existing.textContent = CSS_TEXT;
                    }
                }
                ensureCss();

                function enforceYouTubeSound() {
                    try {
                        var unmuteBtns = document.querySelectorAll('button.ytp-unmute, .ytp-unmute, .ytp-mobile-unmute-button');
                        for (var i = 0; i < unmuteBtns.length; i++) {
                            var btn = unmuteBtns[i];
                            if (btn && btn.offsetParent !== null && !btn.dataset.browsonClicked) {
                                btn.dataset.browsonClicked = '1';
                                try { btn.click(); } catch (e) {}
                            }
                            if (btn && btn.style) {
                                btn.style.display = 'none';
                            }
                        }
                        var mp = document.getElementById('movie_player');
                        if (mp) {
                            if (typeof mp.isMuted === 'function' && mp.isMuted() && typeof mp.unMute === 'function') {
                                mp.unMute();
                            }
                            if (typeof mp.setVolume === 'function') {
                                mp.setVolume(100);
                            }
                        }
                        var videos = document.querySelectorAll('video');
                        for (var j = 0; j < videos.length; j++) {
                            var v = videos[j];
                            if (v.muted) v.muted = false;
                            if (v.volume < 0.99) v.volume = 1.0;
                        }
                    } catch (e) {}
                }

                function updateRouteClasses() {
                    ensureCss();
                    var pathname = (window.location && window.location.pathname || '');
                    var isWatch = pathname.indexOf('/watch') === 0;
                    var isResults = pathname.indexOf('/results') === 0;
                    var isFs = !!(document.fullscreenElement || document.webkitFullscreenElement);
                    if (document.documentElement) {
                        var shouldEnableWatch = isWatch && !isFs;
                        var shouldEnableResults = isResults && !isFs;
                        var prevWatch = document.documentElement.classList.contains('browson-yt-watch');
                        document.documentElement.classList.toggle('browson-yt-watch', shouldEnableWatch);
                        document.documentElement.classList.toggle('browson-yt-results', shouldEnableResults);
                        if (shouldEnableWatch && !prevWatch) {
                            setTimeout(function() {
                                try { window.dispatchEvent(new Event('resize')); } catch (e) {}
                            }, 80);
                        }
                    }
                    enforceYouTubeSound();
                }

                if (!window.__browsonYtLayoutV2Installed) {
                    window.__browsonYtLayoutV2Installed = true;
                    window.addEventListener('yt-navigate-finish', updateRouteClasses, true);
                    window.addEventListener('yt-page-data-updated', updateRouteClasses, true);
                    window.addEventListener('popstate', updateRouteClasses, true);
                    window.addEventListener('hashchange', updateRouteClasses, true);
                    window.addEventListener('fullscreenchange', updateRouteClasses, true);
                    window.addEventListener('webkitfullscreenchange', updateRouteClasses, true);
                    document.addEventListener('play', enforceYouTubeSound, true);
                    document.addEventListener('playing', enforceYouTubeSound, true);
                    document.addEventListener('loadedmetadata', enforceYouTubeSound, true);
                    document.addEventListener('volumechange', enforceYouTubeSound, true);
                }
                updateRouteClasses();
            } catch (e) {}
        })();
    """.trimIndent()
}
