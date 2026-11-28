package com.example.webview

import android.content.Context
import android.os.Build
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.blocker.BlockDecision
import java.util.concurrent.atomic.AtomicReference

class TabWebViewHolder(
    val tabId: String,
    val isIncognito: Boolean,
    val webView: WebView,
    initialUrl: String = ""
) {
    var currentDisplayUrl by mutableStateOf(initialUrl)
    var pageTitle by mutableStateOf(initialUrl)
    var progress by mutableFloatStateOf(0f)
    var isLoading by mutableStateOf(true)
    var hasPageCommitted by mutableStateOf(false)
    var pageError by mutableStateOf<String?>(null)
    var blockedSecurityTarget by mutableStateOf<Pair<String, BlockDecision>?>(null)
    var wasReaderApplied by mutableStateOf(false)

    var lastNavToken: Long = -1L
    var lastDispatchedUrl: String = ""
    var lastAppliedConfig: Pair<WebViewRuntimeConfig, Boolean>? = null
    var lastAppliedBgArgb: Int? = null
    var lastDesktopMode: Boolean = false

    val pageHostHolder = AtomicReference<String?>(null)
    val pageUrlHolder = AtomicReference(initialUrl)
    val lastReportedHost = AtomicReference<String?>(null)
    val lastCommittedUrlHolder = AtomicReference<String?>(null)
}

class BrowserTabInstanceRegistry {
    private val instances = LinkedHashMap<String, TabWebViewHolder>()
    private var activeTabId: String? = null

    val instanceCount: Int
        get() = instances.size

    fun get(tabId: String): TabWebViewHolder? = instances[tabId]

    fun getOrCreate(
        tabId: String,
        isIncognito: Boolean,
        factory: () -> TabWebViewHolder
    ): TabWebViewHolder {
        val existing = instances[tabId]
        if (existing != null && existing.isIncognito == isIncognito) {
            return existing
        }
        if (existing != null) {
            destroyHolder(existing, null)
            instances.remove(tabId)
        }
        return factory().also { created ->
            instances[tabId] = created
        }
    }

    fun setActiveTab(tabId: String) {
        if (activeTabId == tabId) return
        activeTabId = tabId
        instances.forEach { (id, holder) ->
            if (id == tabId) {
                runCatching {
                    holder.webView.onResume()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        holder.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                    }
                }
            } else {
                runCatching {
                    holder.webView.onPause()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        holder.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_WAIVED, true)
                    }
                }
            }
        }
    }

    fun reconcile(
        context: Context,
        keepTabIds: Set<String>,
        incognitoClearIds: Set<String> = emptySet()
    ) {
        val toRemove = instances.keys.filter { it !in keepTabIds || it in incognitoClearIds }
        toRemove.forEach { id ->
            val holder = instances.remove(id) ?: return@forEach
            destroyHolder(holder, context)
        }
    }

    fun destroyTab(context: Context?, tabId: String) {
        val holder = instances.remove(tabId) ?: return
        destroyHolder(holder, context)
    }

    fun clearAllWebData(clearCache: Boolean, clearCookies: Boolean) {
        instances.values.forEach { holder ->
            SystemWebViewEngine.clearAllWebViewData(
                webView = holder.webView,
                clearCache = clearCache,
                clearCookies = clearCookies
            )
        }
    }

    fun destroyAll(context: Context? = null) {
        val snapshot = instances.values.toList()
        instances.clear()
        activeTabId = null
        snapshot.forEach { holder ->
            destroyHolder(holder, context)
        }
    }

    private fun destroyHolder(holder: TabWebViewHolder, context: Context?) {
        runCatching {
            val wv = holder.webView
            (wv.parent as? ViewGroup)?.removeView(wv)
            if (holder.isIncognito && context != null) {
                SystemWebViewEngine.clearPrivateBrowsingSession(context, wv)
            } else {
                wv.stopLoading()
                wv.clearHistory()
            }
            wv.onPause()
            wv.destroy()
        }
    }
}

val LocalBrowserInstanceRegistry = staticCompositionLocalOf<BrowserTabInstanceRegistry?> { null }
