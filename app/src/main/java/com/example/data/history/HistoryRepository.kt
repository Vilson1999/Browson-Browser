package com.example.data.history

import android.content.Context
import com.example.model.HistoryItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class HistoryRepository(
    private val historyDao: HistoryDao
) {
    val allHistory: Flow<List<HistoryItem>> = historyDao.observeAllHistory()
        .map { entities -> entities.map { it.toModel() } }

    fun searchHistory(query: String): Flow<List<HistoryItem>> {
        return historyDao.searchHistory(query).map { entities ->
            entities.map { it.toModel() }
        }
    }

    suspend fun recordVisit(
        url: String,
        title: String,
        timestamp: Long = System.currentTimeMillis(),
        id: String = UUID.randomUUID().toString()
    ) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank() ||
            cleanUrl.equals("about:blank", ignoreCase = true) ||
            cleanUrl.startsWith("javascript:", ignoreCase = true) ||
            cleanUrl.startsWith("data:", ignoreCase = true)
        ) return

        val resolvedTitle = title.trim().ifBlank {
            cleanUrl.removePrefix("https://")
                .removePrefix("http://")
                .split("/")
                .firstOrNull()
                ?.ifBlank { cleanUrl }
                ?: cleanUrl
        }

        val entry = HistoryEntity(
            id = id.ifBlank { UUID.randomUUID().toString() },
            url = cleanUrl,
            title = resolvedTitle,
            timestamp = timestamp
        )
        historyDao.upsertVisit(entry)
    }

    suspend fun deleteById(id: String) {
        historyDao.deleteById(id)
    }

    suspend fun deleteByIds(ids: Set<String>) {
        if (ids.isEmpty()) return
        ids.toList().chunked(500).forEach { batch ->
            historyDao.deleteByIds(batch)
        }
    }

    suspend fun deleteByUrl(url: String) {
        if (url.isBlank()) return
        historyDao.deleteByUrl(url.trim())
    }

    suspend fun deleteSince(sinceTimestamp: Long) {
        historyDao.deleteSince(sinceTimestamp)
    }

    suspend fun clearAll() {
        historyDao.clearAll()
    }

    suspend fun getCount(): Int = historyDao.count()

    suspend fun seedInitialHistoryIfNeeded(context: Context, defaults: List<HistoryItem>) {
        if (defaults.isEmpty()) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_HISTORY_SEEDED, false)) return

        if (historyDao.count() == 0) {
            historyDao.insertAll(defaults.map { it.toEntity() })
        }
        prefs.edit().putBoolean(KEY_HISTORY_SEEDED, true).apply()
    }

    companion object {
        private const val PREFS_NAME = "browson_history_prefs"
        private const val KEY_HISTORY_SEEDED = "initial_history_seeded"
    }
}
