package com.mthtamim.nexusdownloader.core.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.mthtamim.nexusdownloader.core.model.DownloadEngine
import com.mthtamim.nexusdownloader.core.model.DownloadStatus

/**
 * Room entity for the common DownloadTask model (Phase 1 decision).
 * Field-for-field the cross-engine model: id, url, engine, filename,
 * fileSize, downloadedBytes, progress, speed, status, errorCode,
 * retryCount, createdAt.
 *
 * `outputPath` is extra local bookkeeping (the .part file path); it is
 * not part of the cross-engine model and is never sent to any engine.
 * `errorCode` holds a short, safe error label only — never a cookie,
 * token, RPC secret or full URL with credentials.
 */
@Entity(tableName = "download_tasks")
@TypeConverters(DownloadTaskConverters::class)
data class DownloadTask(
    @PrimaryKey
    val id: String,
    val url: String,
    val engine: DownloadEngine,
    val filename: String,
    /** Total bytes, or -1 when unknown. */
    val fileSize: Long = -1L,
    val downloadedBytes: Long = 0L,
    /** 0..100. */
    val progress: Float = 0f,
    /** Bytes per second, 0 when unknown. */
    val speed: Long = 0L,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val errorCode: String? = null,
    val retryCount: Int = 0,
    /** Epoch millis. */
    val createdAt: Long = System.currentTimeMillis(),
    val outputPath: String? = null,
)

class DownloadTaskConverters {
    @TypeConverter
    fun engineToString(engine: DownloadEngine): String = engine.name

    @TypeConverter
    fun stringToEngine(value: String): DownloadEngine = DownloadEngine.valueOf(value)

    @TypeConverter
    fun statusToString(status: DownloadStatus): String = status.name

    @TypeConverter
    fun stringToStatus(value: String): DownloadStatus = DownloadStatus.valueOf(value)
}
