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
        return """
            (function() {
                try {
                    if (document.documentElement) {
                        document.documentElement.style.zoom = '$zoomValue';
                    }
                    if ($allowPinch) {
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

    fun buildYouTubeLayoutFixJs(): String {
        return """
            (function() {
                try {
                    var STYLE_ID = 'browson-yt-layout-style';
                    var css = `
                        html, body {
                            -webkit-text-size-adjust: 100% !important;
                            text-size-adjust: 100% !important;
                            overflow-x: hidden !important;
                        }
                        @media (orientation: portrait) {
                            #player-container-id,
                            #player-container-id .player-size,
                            #player.player-size,
                            ytm-player,
                            .player-container,
                            #movie_player:not(.ytp-fullscreen),
                            .html5-video-player:not(.ytp-fullscreen) {
                                width: 100vw !important;
                                max-width: 100vw !important;
                                min-width: 100vw !important;
                                height: 62vw !important;
                                min-height: 245px !important;
                                max-height: 48vh !important;
                                margin-left: 0 !important;
                                margin-right: 0 !important;
                                left: 0 !important;
                                right: 0 !important;
                                padding-left: 0 !important;
                                padding-right: 0 !important;
                            }
                            #player-container-id {
                                position: sticky !important;
                                top: 0 !important;
                                z-index: 3 !important;
                            }
                            .watch-below-the-player {
                                margin-top: 0 !important;
                            }
                        }
                        #player-container-id .html5-video-container,
                        .html5-video-player:not(.ytp-fullscreen) .html5-video-container {
                            width: 100% !important;
                            height: 100% !important;
                            left: 0 !important;
                            top: 0 !important;
                            position: absolute !important;
                        }
                        #player-container-id video.html5-main-video,
                        .html5-video-player:not(.ytp-fullscreen) video.html5-main-video,
                        .player-size video.video-stream {
                            width: 100% !important;
                            height: 100% !important;
                            left: 0 !important;
                            top: 0 !important;
                            transform: none !important;
                            object-fit: cover !important;
                            max-width: none !important;
                            max-height: none !important;
                        }
                        .html5-video-player:not(.ytp-fullscreen) .ytp-cued-thumbnail-overlay,
                        .html5-video-player:not(.ytp-fullscreen) .ytp-cued-thumbnail-overlay-image,
                        #player-container-id .ytm-player-overlay-thumbnail,
                        #player-container-id .video-thumbnail-img {
                            width: 100% !important;
                            height: 100% !important;
                            left: 0 !important;
                            top: 0 !important;
                            object-fit: cover !important;
                        }
                        /* Make related / similar video posters smaller and cleaner */
                        ytm-single-column-watch-next-results-renderer ytm-video-with-context-renderer .media-item,
                        ytm-watch-next-results-renderer ytm-video-with-context-renderer .media-item,
                        ytm-single-column-watch-next-results-renderer ytm-compact-video-renderer .compact-media-item,
                        ytm-watch-next-results-renderer ytm-compact-video-renderer .compact-media-item,
                        ytm-compact-video-renderer .compact-media-item,
                        ytm-compact-playlist-renderer .compact-media-item,
                        ytm-compact-radio-renderer .compact-media-item {
                            display: flex !important;
                            flex-direction: row !important;
                            align-items: flex-start !important;
                            gap: 10px !important;
                            padding: 6px 12px !important;
                        }
                        ytm-single-column-watch-next-results-renderer .media-item-thumbnail-container,
                        ytm-single-column-watch-next-results-renderer .video-thumbnail-container-large,
                        ytm-single-column-watch-next-results-renderer .video-thumbnail-container-compact,
                        ytm-single-column-watch-next-results-renderer .compact-media-item-image,
                        ytm-watch-next-results-renderer .media-item-thumbnail-container,
                        ytm-watch-next-results-renderer .video-thumbnail-container-large,
                        ytm-watch-next-results-renderer .video-thumbnail-container-compact,
                        ytm-watch-next-results-renderer .compact-media-item-image,
                        ytm-compact-video-renderer .compact-media-item-image,
                        ytm-compact-video-renderer .video-thumbnail-container-compact,
                        ytm-compact-playlist-renderer .compact-media-item-image,
                        ytm-compact-radio-renderer .compact-media-item-image,
                        ytm-video-with-context-renderer[is-compact-video] .media-item-thumbnail-container,
                        ytm-video-with-context-renderer[is-compact-video] .video-thumbnail-container-compact {
                            width: 118px !important;
                            min-width: 118px !important;
                            max-width: 118px !important;
                            height: 66px !important;
                            min-height: 66px !important;
                            max-height: 66px !important;
                            flex: 0 0 118px !important;
                            margin: 0 !important;
                            padding-bottom: 0 !important;
                            border-radius: 8px !important;
                            overflow: hidden !important;
                        }
                        ytm-single-column-watch-next-results-renderer ytm-thumbnail-cover,
                        ytm-watch-next-results-renderer ytm-thumbnail-cover,
                        ytm-compact-video-renderer ytm-thumbnail-cover,
                        ytm-compact-playlist-renderer ytm-thumbnail-cover,
                        ytm-compact-radio-renderer ytm-thumbnail-cover {
                            width: 118px !important;
                            height: 66px !important;
                            padding-bottom: 0 !important;
                        }
                        ytm-single-column-watch-next-results-renderer .media-item-thumbnail-container img,
                        ytm-single-column-watch-next-results-renderer .compact-media-item-image img,
                        ytm-watch-next-results-renderer .media-item-thumbnail-container img,
                        ytm-watch-next-results-renderer .compact-media-item-image img,
                        ytm-compact-video-renderer .compact-media-item-image img {
                            width: 100% !important;
                            height: 100% !important;
                            object-fit: cover !important;
                        }
                        ytm-single-column-watch-next-results-renderer .details,
                        ytm-single-column-watch-next-results-renderer .compact-media-item-metadata,
                        ytm-watch-next-results-renderer .details,
                        ytm-watch-next-results-renderer .compact-media-item-metadata,
                        ytm-compact-video-renderer .compact-media-item-metadata {
                            flex: 1 1 auto !important;
                            min-width: 0 !important;
                            padding: 0 !important;
                        }
                        ytm-single-column-watch-next-results-renderer .media-item-headline,
                        ytm-single-column-watch-next-results-renderer .compact-media-item-headline,
                        ytm-watch-next-results-renderer .media-item-headline,
                        ytm-watch-next-results-renderer .compact-media-item-headline {
                            font-size: 13.5px !important;
                            line-height: 1.3 !important;
                            word-break: normal !important;
                            overflow-wrap: anywhere !important;
                        }
                    `;
                    var head = document.head || document.documentElement;
                    if (head && !document.getElementById(STYLE_ID)) {
                        var style = document.createElement('style');
                        style.id = STYLE_ID;
                        style.textContent = css;
                        head.appendChild(style);
                    }
                    function enforceVideoFit() {
                        if (document.fullscreenElement) return;
                        var isPortrait = window.innerHeight >= window.innerWidth;
                        var player = document.querySelector('#movie_player, .html5-video-player');
                        if (player && player.classList.contains('ytp-fullscreen')) return;
                        var videos = document.querySelectorAll('#player-container-id video.html5-main-video, .html5-video-player:not(.ytp-fullscreen) video.html5-main-video');
                        videos.forEach(function(v) {
                            v.style.setProperty('width', '100%', 'important');
                            v.style.setProperty('height', '100%', 'important');
                            v.style.setProperty('left', '0px', 'important');
                            v.style.setProperty('top', '0px', 'important');
                            v.style.setProperty('transform', 'none', 'important');
                            v.style.setProperty('object-fit', 'cover', 'important');
                        });
                        if (isPortrait) {
                            var container = document.getElementById('player-container-id');
                            if (container) {
                                container.style.setProperty('width', '100vw', 'important');
                                container.style.setProperty('left', '0px', 'important');
                            }
                        }
                    }
                    enforceVideoFit();
                    if (!window.__browsonYtObserverInstalled) {
                        window.__browsonYtObserverInstalled = true;
                        var scheduled = false;
                        var scheduleApply = function() {
                            if (scheduled) return;
                            scheduled = true;
                            requestAnimationFrame(function() {
                                scheduled = false;
                                enforceVideoFit();
                            });
                        };
                        var observer = new MutationObserver(scheduleApply);
                        if (document.body) {
                            observer.observe(document.body, { childList: true, subtree: true, attributes: true, attributeFilter: ['style', 'class'] });
                        }
                        window.addEventListener('yt-navigate-finish', scheduleApply);
                        window.addEventListener('resize', scheduleApply);
                        document.addEventListener('loadedmetadata', scheduleApply, true);
                    }
                } catch (e) {}
            })();
        """.trimIndent()
    }
}
