package com.example.webview

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Parcel
import android.webkit.WebView
import java.io.File
import java.util.concurrent.Executors

object WebViewTabStateStore {
    private const val DIR_NAME = "webview_tab_states"
    private const val FILE_EXT = ".state"
    private const val KEY_URL = "url"
    private const val KEY_SAVED_AT = "saved_at"
    private const val KEY_WEBVIEW_BUNDLE = "wv_bundle"
    internal const val MAX_STATE_BYTES = 4 * 1024 * 1024 // 4 MB cap per tab
    internal const val MAX_STORED_STATE_FILES = 25

    private val ioExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "browson-tab-state-io").apply { isDaemon = true }
    }

    internal fun stateDir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_NAME)

    internal fun sanitizeTabId(tabId: String): String =
        tabId.trim()
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .take(80)

    internal fun isSaveEligible(tabId: String, isIncognito: Boolean, pageUrl: String?): Boolean {
        if (isIncognito) return false
        val cleanId = tabId.trim()
        if (cleanId.isBlank() || cleanId.startsWith("incog-", ignoreCase = true)) return false
        val cleanUrl = pageUrl?.trim().orEmpty()
        if (cleanUrl.isBlank()) return false
        val lower = cleanUrl.lowercase()
        if (lower == "about:blank" ||
            lower.startsWith("chrome-error://") ||
            lower.contains("chromewebdata")
        ) {
            return false
        }
        return true
    }

    internal fun stateFileForTab(context: Context, tabId: String): File? {
        val sanitized = sanitizeTabId(tabId)
        if (sanitized.isBlank()) return null
        return File(stateDir(context), "$sanitized$FILE_EXT")
    }

    internal fun normalizeUrlForCompare(rawUrl: String?): String {
        val clean = rawUrl?.trim()?.substringBefore('#').orEmpty()
        if (clean.isBlank()) return ""
        return runCatching {
            val uri = Uri.parse(clean)
            val scheme = uri.scheme?.lowercase().orEmpty()
            val host = uri.host?.lowercase().orEmpty()
            if (scheme.isNotBlank() && host.isNotBlank()) {
                val portPart = if (uri.port != -1) ":${uri.port}" else ""
                val path = uri.encodedPath?.takeIf { it.isNotEmpty() } ?: "/"
                val query = uri.encodedQuery?.takeIf { it.isNotEmpty() }?.let { "?$it" }.orEmpty()
                "$host$portPart$path$query"
            } else {
                clean
            }
        }.getOrDefault(clean)
    }

    internal fun urlsCompatibleForRestore(expectedUrl: String?, savedUrl: String?): Boolean {
        val expected = normalizeUrlForCompare(expectedUrl)
        val saved = normalizeUrlForCompare(savedUrl)
        if (expected.isBlank() || saved.isBlank()) return true
        return expected == saved
    }

    fun saveWebViewState(
        context: Context,
        tabId: String,
        isIncognito: Boolean,
        webView: WebView,
        fallbackUrl: String? = null
    ): Boolean {
        val resolvedUrl = webView.url?.takeIf { it.isNotBlank() } ?: fallbackUrl
        if (!isSaveEligible(tabId, isIncognito, resolvedUrl)) {
            deleteTabState(context, tabId)
            return false
        }
        val targetFile = stateFileForTab(context, tabId) ?: return false
        val webViewBundle = Bundle()
        val savedList = runCatching { webView.saveState(webViewBundle) }.getOrNull()
        if (savedList == null || webViewBundle.isEmpty) {
            return false
        }

        val outerBundle = Bundle().apply {
            putString(KEY_URL, resolvedUrl?.trim().orEmpty())
            putLong(KEY_SAVED_AT, System.currentTimeMillis())
            putBundle(KEY_WEBVIEW_BUNDLE, webViewBundle)
        }

        val bytes = marshalBundleToBytes(outerBundle) ?: return false
        if (bytes.isEmpty() || bytes.size > MAX_STATE_BYTES) {
            return false
        }

        return runCatching {
            val dir = stateDir(context)
            if (!dir.exists()) dir.mkdirs()
            val tmpFile = File(dir, "${targetFile.name}.tmp")
            tmpFile.writeBytes(bytes)
            if (targetFile.exists()) {
                targetFile.delete()
            }
            if (!tmpFile.renameTo(targetFile)) {
                tmpFile.copyTo(targetFile, overwrite = true)
                tmpFile.delete()
            }
            pruneOldStateFiles(dir)
            true
        }.getOrDefault(false)
    }

    /**
     * Captures the WebView back/forward bundle on the calling (main) thread, then performs
     * Parcel marshaling, disk I/O, and directory pruning asynchronously on a background thread.
     */
    fun saveWebViewStateAsync(
        context: Context,
        tabId: String,
        isIncognito: Boolean,
        webView: WebView,
        fallbackUrl: String? = null
    ): Boolean {
        val appContext = context.applicationContext
        val resolvedUrl = webView.url?.takeIf { it.isNotBlank() } ?: fallbackUrl
        if (!isSaveEligible(tabId, isIncognito, resolvedUrl)) {
            ioExecutor.execute { deleteTabState(appContext, tabId) }
            return false
        }
        val targetFile = stateFileForTab(appContext, tabId) ?: return false
        val webViewBundle = Bundle()
        val savedList = runCatching { webView.saveState(webViewBundle) }.getOrNull()
        if (savedList == null || webViewBundle.isEmpty) {
            return false
        }
        val outerBundle = Bundle().apply {
            putString(KEY_URL, resolvedUrl?.trim().orEmpty())
            putLong(KEY_SAVED_AT, System.currentTimeMillis())
            putBundle(KEY_WEBVIEW_BUNDLE, webViewBundle)
        }
        ioExecutor.execute {
            val bytes = marshalBundleToBytes(outerBundle) ?: return@execute
            if (bytes.isEmpty() || bytes.size > MAX_STATE_BYTES) return@execute
            runCatching {
                val dir = stateDir(appContext)
                if (!dir.exists()) dir.mkdirs()
                val tmpFile = File(dir, "${targetFile.name}.tmp")
                tmpFile.writeBytes(bytes)
                if (targetFile.exists()) {
                    targetFile.delete()
                }
                if (!tmpFile.renameTo(targetFile)) {
                    tmpFile.copyTo(targetFile, overwrite = true)
                    tmpFile.delete()
                }
                pruneOldStateFiles(dir)
            }
        }
        return true
    }

    fun restoreWebViewState(
        context: Context,
        tabId: String,
        isIncognito: Boolean,
        webView: WebView,
        expectedUrl: String? = null
    ): Boolean {
        if (isIncognito || tabId.isBlank() || tabId.startsWith("incog-", ignoreCase = true)) {
            return false
        }
        val file = stateFileForTab(context, tabId) ?: return false
        if (!file.isFile) return false
        val fileSize = file.length()
        if (fileSize <= 0L || fileSize > MAX_STATE_BYTES) {
            runCatching { file.delete() }
            return false
        }

        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return false
        val outerBundle = unmarshalBytesToBundle(bytes) ?: return false
        val savedUrl = outerBundle.getString(KEY_URL).orEmpty()
        if (!urlsCompatibleForRestore(expectedUrl, savedUrl)) {
            return false
        }
        val webViewBundle = outerBundle.getBundle(KEY_WEBVIEW_BUNDLE) ?: return false
        if (webViewBundle.isEmpty) return false

        val restored = runCatching { webView.restoreState(webViewBundle) != null }.getOrDefault(false)
        if (restored) {
            runCatching { file.setLastModified(System.currentTimeMillis()) }
        }
        return restored
    }

    fun deleteTabState(context: Context, tabId: String) {
        val file = stateFileForTab(context, tabId) ?: return
        runCatching {
            if (file.exists()) file.delete()
        }
    }

    fun retainOnlyTabs(context: Context, activeNormalTabIds: Set<String>) {
        val dir = stateDir(context)
        if (!dir.isDirectory) return
        val allowedNames = activeNormalTabIds
            .filter { it.isNotBlank() && !it.startsWith("incog-", ignoreCase = true) }
            .mapNotNull { sanitizeTabId(it).takeIf(String::isNotBlank)?.plus(FILE_EXT) }
            .toSet()
        runCatching {
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.name !in allowedNames) {
                    file.delete()
                }
            }
        }
    }

    fun clearAllStates(context: Context) {
        val dir = stateDir(context)
        if (!dir.exists()) return
        runCatching {
            dir.listFiles()?.forEach { it.delete() }
        }
    }

    internal fun pruneOldStateFiles(dir: File, maxFiles: Int = MAX_STORED_STATE_FILES) {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(FILE_EXT) }
            ?.sortedByDescending { it.lastModified() }
            ?: return
        if (files.size <= maxFiles) return
        files.drop(maxFiles).forEach { runCatching { it.delete() } }
    }

    private fun marshalBundleToBytes(bundle: Bundle): ByteArray? {
        val parcel = Parcel.obtain()
        return try {
            bundle.writeToParcel(parcel, 0)
            parcel.marshall()
        } catch (_: Throwable) {
            null
        } finally {
            parcel.recycle()
        }
    }

    private fun unmarshalBytesToBundle(bytes: ByteArray): Bundle? {
        val parcel = Parcel.obtain()
        return try {
            parcel.unmarshall(bytes, 0, bytes.size)
            parcel.setDataPosition(0)
            val bundle = parcel.readBundle(WebViewTabStateStore::class.java.classLoader)
            bundle?.classLoader = WebViewTabStateStore::class.java.classLoader
            bundle
        } catch (_: Throwable) {
            null
        } finally {
            parcel.recycle()
        }
    }
}
