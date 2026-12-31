package com.example.network

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

object SearchSettingsStore {
    private const val PREFS_NAME = "browson_search_prefs"
    private const val KEY_SUGGESTIONS_ENABLED = "search_suggestions_enabled"

    @Volatile
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs == null) {
            synchronized(this) {
                if (prefs == null) {
                    prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                }
            }
        }
    }

    fun hasPersistedSuggestionsEnabled(): Boolean = prefs?.contains(KEY_SUGGESTIONS_ENABLED) == true

    fun isSuggestionsEnabled(): Boolean {
        return prefs?.getBoolean(KEY_SUGGESTIONS_ENABLED, true) ?: true
    }

    @JvmOverloads
    fun setSuggestionsEnabled(enabled: Boolean, sync: Boolean = false) {
        val editor = prefs?.edit()?.putBoolean(KEY_SUGGESTIONS_ENABLED, enabled) ?: return
        if (sync) editor.commit() else editor.apply()
    }
}

class SearchSuggestionService(
    private val client: OkHttpClient = defaultClient,
    private val baseUrl: String = GOOGLE_SUGGEST_ENDPOINT,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    @JvmOverloads
    suspend fun fetchSuggestions(
        query: String,
        engineName: String = "Google"
    ): List<String> = withContext(ioDispatcher) {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_QUERY_LENGTH) {
            return@withContext emptyList()
        }

        val effectiveBaseUrl = if (baseUrl != GOOGLE_SUGGEST_ENDPOINT) {
            baseUrl
        } else {
            endpointForEngine(engineName)
        }
        val parsedBase = effectiveBaseUrl.toHttpUrlOrNull() ?: return@withContext emptyList()
        if (!parsedBase.isHttps && parsedBase.host != "127.0.0.1" && parsedBase.host != "localhost") {
            return@withContext emptyList()
        }
        val urlBuilder = parsedBase.newBuilder()

        when {
            effectiveBaseUrl == GOOGLE_SUGGEST_ENDPOINT || baseUrl != GOOGLE_SUGGEST_ENDPOINT -> {
                urlBuilder.addQueryParameter("client", "firefox")
                urlBuilder.addQueryParameter("q", trimmed)
            }
            engineName.equals("DuckDuckGo", ignoreCase = true) -> {
                urlBuilder.addQueryParameter("q", trimmed)
            }
            engineName.equals("Bing", ignoreCase = true) -> {
                urlBuilder.addQueryParameter("query", trimmed)
            }
            engineName.equals("Yahoo", ignoreCase = true) -> {
                urlBuilder.addQueryParameter("output", "fxjson")
                urlBuilder.addQueryParameter("command", trimmed)
            }
            else -> {
                urlBuilder.addQueryParameter("q", trimmed)
            }
        }

        val request = Request.Builder()
            .url(urlBuilder.build())
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()

        val responseBody = executeCancellable(request) ?: return@withContext emptyList()
        parseSuggestionsForEngine(responseBody, if (baseUrl != GOOGLE_SUGGEST_ENDPOINT) "Google" else engineName)
    }

    private suspend fun executeCancellable(request: Request): String? =
        suspendCancellableCoroutine { continuation ->
            val activeClient = com.example.proxy.ProxyManager.getOkHttpClient(client, forDownloads = false)
            val call = activeClient.newCall(request)
            continuation.invokeOnCancellation {
                runCatching { call.cancel() }
            }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) {
                        continuation.resume(null)
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        if (!res.isSuccessful) {
                            if (continuation.isActive) continuation.resume(null)
                            return
                        }
                        val body = runCatching { res.body?.string() }.getOrNull()
                        if (continuation.isActive) {
                            continuation.resume(body)
                        }
                    }
                }
            })
        }

    companion object {
        const val GOOGLE_SUGGEST_ENDPOINT = "https://suggestqueries.google.com/complete/search"
        const val DUCKDUCKGO_SUGGEST_ENDPOINT = "https://duckduckgo.com/ac/"
        const val BRAVE_SUGGEST_ENDPOINT = "https://search.brave.com/api/suggest"
        const val BING_SUGGEST_ENDPOINT = "https://api.bing.com/osjson.aspx"
        const val YAHOO_SUGGEST_ENDPOINT = "https://search.yahoo.com/sugg/ff"
        const val ECOSIA_SUGGEST_ENDPOINT = "https://ac.ecosia.org/autocomplete"

        private const val MAX_QUERY_LENGTH = 128
        private const val MAX_RESULTS = 8
        private const val USER_AGENT = "Mozilla/5.0 (Linux; Android) Browson/1.0"

        private val defaultClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .dns(com.example.network.WebViewDnsResolver.okHttpDns)
                .connectTimeout(4, TimeUnit.SECONDS)
                .readTimeout(4, TimeUnit.SECONDS)
                .callTimeout(5, TimeUnit.SECONDS)
                .build()
        }

        fun endpointForEngine(engineName: String): String = when {
            engineName.equals("DuckDuckGo", ignoreCase = true) -> DUCKDUCKGO_SUGGEST_ENDPOINT
            engineName.equals("Brave Search", ignoreCase = true) -> BRAVE_SUGGEST_ENDPOINT
            engineName.equals("Bing", ignoreCase = true) -> BING_SUGGEST_ENDPOINT
            engineName.equals("Yahoo", ignoreCase = true) -> YAHOO_SUGGEST_ENDPOINT
            engineName.equals("Ecosia", ignoreCase = true) -> ECOSIA_SUGGEST_ENDPOINT
            else -> GOOGLE_SUGGEST_ENDPOINT
        }

        fun buildLocalSuggestions(
            query: String,
            candidates: List<String>
        ): List<String> {
            val clean = query.trim().lowercase()
            if (clean.isEmpty()) return emptyList()
            val seen = HashSet<String>()
            return candidates
                .map { it.trim() }
                .filter { item ->
                    item.isNotEmpty() &&
                        item.contains(clean, ignoreCase = true) &&
                        seen.add(item.lowercase())
                }
                .take(MAX_RESULTS)
        }

        fun parseSuggestionsForEngine(json: String, engineName: String): List<String> {
            if (json.isBlank()) return emptyList()
            if (engineName.equals("DuckDuckGo", ignoreCase = true)) {
                val ddg = parseDuckDuckGoSuggestions(json)
                if (ddg.isNotEmpty()) return ddg
            }
            return parseGoogleSuggestions(json)
        }

        fun parseDuckDuckGoSuggestions(json: String): List<String> {
            if (json.isBlank()) return emptyList()
            return runCatching {
                val root = JSONArray(json)
                buildList {
                    val seen = HashSet<String>()
                    for (i in 0 until root.length()) {
                        val phrase = root.optJSONObject(i)?.optString("phrase")?.trim().orEmpty()
                        if (phrase.isNotEmpty() && seen.add(phrase.lowercase())) {
                            add(phrase)
                            if (size >= MAX_RESULTS) break
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }

        fun parseGoogleSuggestions(json: String): List<String> {
            if (json.isBlank()) return emptyList()
            return runCatching {
                val root = JSONArray(json)
                if (root.length() < 2) return@runCatching emptyList()
                val suggestionsArray = root.optJSONArray(1) ?: return@runCatching emptyList()
                buildList {
                    val seen = HashSet<String>()
                    for (i in 0 until suggestionsArray.length()) {
                        val item = suggestionsArray.optString(i).trim()
                        if (item.isNotEmpty() && seen.add(item.lowercase())) {
                            add(item)
                            if (size >= MAX_RESULTS) break
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}
