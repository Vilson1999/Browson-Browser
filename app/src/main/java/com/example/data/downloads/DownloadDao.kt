package com.example.data.downloads

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {

    @Query("SELECT * FROM downloads ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads ORDER BY timestamp DESC")
    suspend fun getAllOnce(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE status IN ('QUEUED', 'RUNNING') ORDER BY timestamp DESC")
    suspend fun getActiveOnce(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE waitForWifi = 1 AND status = 'QUEUED' AND systemDownloadId <= 0 AND isDownloading = 0 ORDER BY timestamp ASC")
    suspend fun getWifiQueuedOnce(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE systemDownloadId = :systemId LIMIT 1")
    suspend fun getBySystemDownloadId(systemId: Long): DownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadEntity)

    @Query(
        """
        UPDATE downloads
        SET downloadedBytes = :downloadedBytes,
            totalBytes = :totalBytes,
            speedBytesPerSec = :speedBytesPerSec,
            isDownloading = :isDownloading,
            status = :status,
            localUri = COALESCE(:localUri, localUri),
            errorReason = :errorReason
        WHERE id = :id
        """
    )
    suspend fun updateProgress(
        id: String,
        downloadedBytes: Long,
        totalBytes: Long,
        speedBytesPerSec: Long,
        isDownloading: Boolean,
        status: String,
        localUri: String?,
        errorReason: String?
    )

    @Query("UPDATE downloads SET systemDownloadId = :systemId, status = :status, isDownloading = :isDownloading, errorReason = NULL WHERE id = :id")
    suspend fun updateSystemDownloadId(
        id: String,
        systemId: Long,
        status: String,
        isDownloading: Boolean
    )

    @Query("UPDATE downloads SET waitForWifi = :waitForWifi WHERE id = :id")
    suspend fun updateWaitForWifi(id: String, waitForWifi: Boolean)

    @Query(
        """
        UPDATE downloads
        SET status = :status,
            isDownloading = :isDownloading,
            waitForWifi = :waitForWifi,
            systemDownloadId = :systemId,
            speedBytesPerSec = 0,
            errorReason = :errorReason
        WHERE id = :id
        """
    )
    suspend fun updateQueueState(
        id: String,
        status: String,
        isDownloading: Boolean,
        waitForWifi: Boolean,
        systemId: Long,
        errorReason: String?
    )

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM downloads WHERE status = 'COMPLETED' OR (totalBytes > 0 AND downloadedBytes >= totalBytes)")
    suspend fun deleteCompleted()

    @Query("DELETE FROM downloads")
    suspend fun deleteAll()
}
