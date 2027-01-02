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

    @Query("SELECT * FROM downloads WHERE status IN ('QUEUED', 'RUNNING') OR (status = 'PAUSED' AND errorReason = 'Waiting for connection') ORDER BY timestamp DESC")
    suspend fun getActiveOnce(): List<DownloadEntity>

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

    @Query(
        """
        UPDATE downloads
        SET lastPhase = :lastPhase,
            failureCategory = :failureCategory,
            recoveryHint = :recoveryHint
        WHERE id = :id
        """
    )
    suspend fun updateFailureMetadata(
        id: String,
        lastPhase: String?,
        failureCategory: String?,
        recoveryHint: String?
    )

    @Query("UPDATE downloads SET systemDownloadId = :systemId, status = :status, isDownloading = :isDownloading, errorReason = NULL WHERE id = :id")
    suspend fun updateSystemDownloadId(
        id: String,
        systemId: Long,
        status: String,
        isDownloading: Boolean
    )

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM downloads WHERE status = 'COMPLETED' OR (totalBytes > 0 AND downloadedBytes >= totalBytes)")
    suspend fun deleteCompleted()

    @Query("DELETE FROM downloads")
    suspend fun deleteAll()
}
