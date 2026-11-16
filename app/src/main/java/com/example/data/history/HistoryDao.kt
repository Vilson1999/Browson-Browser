package com.example.data.history

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {
    @Query("SELECT * FROM browsing_history ORDER BY timestamp DESC")
    fun observeAllHistory(): Flow<List<HistoryEntity>>

    @Query(
        "SELECT * FROM browsing_history " +
            "WHERE title LIKE '%' || :query || '%' OR url LIKE '%' || :query || '%' " +
            "ORDER BY timestamp DESC"
    )
    fun searchHistory(query: String): Flow<List<HistoryEntity>>

    @Query("SELECT COUNT(*) FROM browsing_history")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: HistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<HistoryEntity>)

    @Query("DELETE FROM browsing_history WHERE url = :url")
    suspend fun deleteByUrl(url: String)

    @Query("DELETE FROM browsing_history WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM browsing_history WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM browsing_history WHERE timestamp >= :sinceTimestamp")
    suspend fun deleteSince(sinceTimestamp: Long)

    @Query("DELETE FROM browsing_history")
    suspend fun clearAll()

    @Transaction
    suspend fun upsertVisit(entry: HistoryEntity) {
        deleteByUrl(entry.url)
        insert(entry)
    }
}
