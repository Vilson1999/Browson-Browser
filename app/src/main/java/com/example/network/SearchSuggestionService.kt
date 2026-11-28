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

    @Volatile
    private var initializedAppContextRef: java.lang.ref.WeakReference<Context>? = null

    fun init(context: Context) {
        val appContext = context.applicationContext ?: context
        if (prefs == null || initializedAppContextRef?.get() !== appContext) {
            synchronized(this) {
                if (prefs == null || initializedAppContextRef?.get() !== appContext) {
                    prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    initializedAppContextRef = java.lang.ref.WeakReference(appContext)
                }
            }
        }
    }

    fun isSuggestionsEnabled(): Boolean {
        return prefs?.getBoolean(KEY_SUGGESTIONS_ENABLED, true) ?: true
    }

    fun setSuggestionsEnabled(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_SUGGESTIONS_ENABLED, enabled)?.apply()
    }
}

class SearchSuggestionService(
    private val client: OkHttpClient = defaultClient,
    private val baseUrl: String = GOOGLE_SUGGEST_ENDPOINT,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    suspend fun fetchSuggestions(query: String): List<String> = withContext(ioDispatcher) {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_QUERY_LENGTH) {
            return@withContext emptyList()
        }

        val parsedBase = baseUrl.toHttpUrlOrNull() ?: return@withContext emptyList()
        val requestUrl = parsedBase.newBuilder()
            .addQueryParameter("client", "firefox")
            .addQueryParameter("q", trimmed)
            .build()

        val request = Request.Builder()
            .url(requestUrl)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()

        val responseBody = executeCancellable(request) ?: return@withContext emptyList()
        parseGoogleSuggestions(responseBody)
    }

    private suspend fun executeCancellable(request: Request): String? =
        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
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
        private const val MAX_QUERY_LENGTH = 128
        private const val MAX_RESULTS = 8
        private const val USER_AGENT = "Mozilla/5.0 (Linux; Android) Browson/1.0"

        private val defaultClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(4, TimeUnit.SECONDS)
                .readTimeout(4, TimeUnit.SECONDS)
                .callTimeout(5, TimeUnit.SECONDS)
                .build()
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
