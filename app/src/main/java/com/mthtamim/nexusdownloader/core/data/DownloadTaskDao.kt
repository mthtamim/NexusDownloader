package com.mthtamim.nexusdownloader.core.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.mthtamim.nexusdownloader.core.model.DownloadStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadTaskDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: DownloadTask)

    @Update
    suspend fun update(task: DownloadTask)

    @Query("SELECT * FROM download_tasks WHERE id = :id")
    suspend fun getById(id: String): DownloadTask?

    @Query("SELECT * FROM download_tasks ORDER BY createdAt DESC")
    fun getAll(): Flow<List<DownloadTask>>

    @Query("SELECT * FROM download_tasks WHERE status IN ('QUEUED', 'DOWNLOADING', 'PAUSED') ORDER BY createdAt DESC")
    fun getActive(): Flow<List<DownloadTask>>

    @Query(
        "UPDATE download_tasks SET downloadedBytes = :downloadedBytes, " +
            "progress = :progress, speed = :speed WHERE id = :id",
    )
    suspend fun updateProgress(id: String, downloadedBytes: Long, progress: Float, speed: Long)

    @Query("UPDATE download_tasks SET status = :status, errorCode = :errorCode WHERE id = :id")
    suspend fun updateStatus(id: String, status: DownloadStatus, errorCode: String? = null)

    @Query("UPDATE download_tasks SET retryCount = retryCount + 1 WHERE id = :id")
    suspend fun incrementRetry(id: String)

    @Query("DELETE FROM download_tasks WHERE id = :id")
    suspend fun delete(id: String)
}
