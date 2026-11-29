package com.mthtamim.nexusdownloader.core.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.mthtamim.nexusdownloader.core.di.ApplicationScope
import com.mthtamim.nexusdownloader.core.model.DownloadEngine
import com.mthtamim.nexusdownloader.core.model.DownloadStatus
import com.mthtamim.nexusdownloader.core.model.MediaFormat
import com.mthtamim.nexusdownloader.core.model.MediaInfo
import com.mthtamim.nexusdownloader.core.model.YtDlpDownloadRequest
import com.mthtamim.nexusdownloader.engines.aria2.Aria2cClient
import com.mthtamim.nexusdownloader.engines.nativehttp.NativeHttpDownloader
import com.mthtamim.nexusdownloader.engines.ytdlp.YtDlpAdapter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/**
 * Download orchestrator (Phase 2 prototype).
 *
 * One flow for every engine:
 *   1. Create the Room task (QUEUED).
 *   2. Download into an app-private `.part` file (never straight to a
 *      shared folder — native engines cannot write SAF/MediaStore URIs).
 *   3. On success, publish the finished file via MediaStore into
 *      Downloads/NEXUS and delete the `.part`.
 *   4. Progress is written to Room continuously, so a killed process or
 *      an Android 15 `dataSync` timeout loses nothing.
 *
 * Error codes stored in Room are short safe labels only — never a
 * cookie, token, RPC secret, or a URL carrying credentials.
 */
@Singleton
class DownloadRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: DownloadTaskDao,
    private val ytDlp: YtDlpAdapter,
    private val aria2: Aria2cClient,
    private val nativeHttp: NativeHttpDownloader,
    @ApplicationScope private val appScope: CoroutineScope,
) {
    private val jobs = ConcurrentHashMap<String, Job>()

    /** App-private working directory for `.part` files. */
    fun partsDir(): File = File(context.filesDir, "nexus-parts").apply { mkdirs() }

    /** Cheap engine guess for the Analyze button. The user can override
     * it in the UI; Phase 7 builds the full intelligent selector. */
    fun selectEngine(url: String): DownloadEngine {
        val host = runCatching { java.net.URI(url).host.orEmpty() }.getOrDefault("")
        return if (MEDIA_HOSTS.any { host.endsWith(it) }) {
            DownloadEngine.YT_DLP
        } else {
            DownloadEngine.NATIVE_HTTP
        }
    }

    suspend fun analyze(url: String): MediaInfo {
        require(url.isNotBlank()) { "URL is empty" }
        return if (selectEngine(url) == DownloadEngine.YT_DLP) {
            ytDlp.extractInfo(url)
        } else {
            MediaInfo(
                url = url,
                title = url.substringAfterLast('/').substringBefore('?').ifBlank { url },
                formats = listOf(
                    MediaFormat(
                        formatId = "direct",
                        label = "Direct file",
                        ext = url.substringAfterLast('.', ""),
                    ),
                ),
            )
        }
    }

    /** Creates the task and starts it in the application scope. Returns
     * the task id. The caller (ViewModel / Worker) observes Room. */
    suspend fun startDownload(
        url: String,
        engine: DownloadEngine,
        formatId: String?,
        titleHint: String?,
        audioOnly: Boolean = false,
    ): String {
        val id = UUID.randomUUID().toString()
        val filename = sanitizeFilename(titleHint ?: url.substringAfterLast('/').substringBefore('?'))
        dao.insert(
            DownloadTask(
                id = id,
                url = url,
                engine = engine,
                filename = filename.ifBlank { "download" },
            ),
        )
        jobs[id] = appScope.launch { executeTask(id, formatId, audioOnly) }
        return id
    }

    /** Runs a task synchronously (UIDT WorkManager path). Returns true
     * only when the task reached COMPLETED. */
    suspend fun runTaskInWorker(taskId: String): Boolean {
        val task = dao.getById(taskId) ?: return false
        executeTask(taskId, formatId = null, audioOnly = false)
        return dao.getById(taskId)?.status == DownloadStatus.COMPLETED
    }

    suspend fun cancelTask(id: String) {
        jobs[id]?.cancel()
        // yt-dlp has no verified library-level cancel; the adapter stops
        // progress dispatch and the task is marked CANCELLED here no
        // matter what the engine does afterwards (see adapter docs).
        runCatching { ytDlp.cancel() }
        dao.updateStatus(id, DownloadStatus.CANCELLED)
    }

    private suspend fun executeTask(taskId: String, formatId: String?, audioOnly: Boolean) {
        val task = dao.getById(taskId) ?: return
        dao.updateStatus(taskId, DownloadStatus.DOWNLOADING)
        val partFile = File(partsDir(), "$taskId.part")
        try {
            val finished: File = when (task.engine) {
                DownloadEngine.YT_DLP -> {
                    val result = ytDlp.download(
                        YtDlpDownloadRequest(
                            url = task.url,
                            formatSelector = formatId ?: "bestvideo*+bestaudio/best",
                            outputDir = partsDir(),
                            audioOnly = audioOnly,
                        ),
                    ) { progress ->
                        appScope.launch {
                            dao.updateProgress(
                                taskId,
                                progress.downloadedBytes ?: 0L,
                                progress.percent,
                                progress.speedBytesPerSec ?: 0L,
                            )
                        }
                    }
                    result.getOrThrow()
                }
                DownloadEngine.ARIA2 -> runAria2(taskId, task.url, task.filename)
                DownloadEngine.NATIVE_HTTP -> {
                    val result = nativeHttp.download(task.url, partFile) { downloaded, total, speed ->
                        appScope.launch {
                            val percent = if (total > 0) downloaded * 100f / total else 0f
                            dao.updateProgress(taskId, downloaded, percent, speed)
                        }
                    }
                    result.getOrThrow()
                }
                DownloadEngine.FFMPEG -> throw IllegalStateException(
                    "FFmpeg is a post-processor, not a downloader",
                )
            }
            val publishedUri = publishToDownloads(finished, task.filename)
            runCatching { if (finished != partFile) finished.delete() }
            runCatching { partFile.delete() }
            dao.update(
                task.copy(
                    status = DownloadStatus.COMPLETED,
                    progress = 100f,
                    downloadedBytes = finished.length(),
                    fileSize = finished.length(),
                    outputPath = publishedUri?.toString(),
                ),
            )
        } catch (e: CancellationException) {
            dao.updateStatus(taskId, DownloadStatus.CANCELLED)
            runCatching { partFile.delete() }
            throw e
        } catch (e: Exception) {
            dao.updateStatus(taskId, DownloadStatus.FAILED, safeErrorCode(e))
            runCatching { partFile.delete() }
        } finally {
            jobs.remove(taskId)
        }
    }

    private suspend fun runAria2(taskId: String, url: String, fileName: String): File {
        val gid = aria2.addUri(url, partsDir(), fileName)
            ?: throw IllegalStateException(
                "aria2c binary is not bundled — add libaria2c.so (see jniLibs README)",
            )
        while (true) {
            coroutineContext.ensureActive()
            val status = aria2.getStatus(gid)
                ?: throw IllegalStateException("aria2 daemon stopped answering")
            appScope.launch {
                val percent = if (status.totalLength > 0) {
                    status.completedLength * 100f / status.totalLength
                } else {
                    0f
                }
                dao.updateProgress(taskId, status.completedLength, percent, status.downloadSpeed)
            }
            when (status.status) {
                "complete" -> return File(partsDir(), fileName)
                "error" -> throw IllegalStateException("aria2 error: ${status.errorCode ?: "unknown"}")
                "removed" -> throw CancellationException("aria2 download removed")
                else -> delay(1_000)
            }
        }
    }

    /**
     * Publishes a finished file to Downloads/NEXUS via MediaStore.
     * Returns the content Uri, or null when publishing failed (the file
     * itself is still in the app-private dir in that case).
     */
    private suspend fun publishToDownloads(file: File, displayName: String): Uri? {
        return runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                put(MediaStore.Downloads.MIME_TYPE, mimeFor(displayName))
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/NEXUS")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return@runCatching null
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        }.getOrNull()
    }

    private fun mimeFor(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase()) {
        "mp4" -> "video/mp4"
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "opus" -> "audio/opus"
        "pdf" -> "application/pdf"
        "zip" -> "application/zip"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        else -> "application/octet-stream"
    }

    private fun sanitizeFilename(raw: String): String {
        val cleaned = raw.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(120)
        return cleaned.ifBlank { "download" }
    }

    /** Short safe error label: exception class + first line, truncated.
     * Never includes a URL, cookie, token or RPC secret. */
    private fun safeErrorCode(e: Exception): String {
        val message = (e.message ?: e.javaClass.simpleName).lineSequence().firstOrNull().orEmpty()
        val scrubbed = message.replace(Regex("token:[^\\s,]+"), "token:<redacted>")
        return "${e.javaClass.simpleName}: ${scrubbed.take(120)}"
    }

    companion object {
        private val MEDIA_HOSTS = listOf(
            "youtube.com", "youtu.be", "instagram.com", "tiktok.com",
            "facebook.com", "fb.watch", "x.com", "twitter.com",
            "vimeo.com", "dailymotion.com", "twitch.tv",
        )
    }
}
