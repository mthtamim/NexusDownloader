// NOTE (CI run #7): package was `...engines.native` — KSP rejects `native`
// as a package segment (Java keyword). Renamed to `nativehttp`; the file
// still lives in the engines/native/ directory (snapshot push cannot delete
// the old path — move the file in a later cleanup if desired).
package com.mthtamim.nexusdownloader.engines.nativehttp

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Native HTTP engine: direct file downloads with OkHttp (Phase 1
 * decision — no separate curl binary).
 *
 * - `Range: bytes=<n>-` resume against a `.part` file that already has
 *   bytes; a server that ignores Range restarts from 0.
 * - Streams to disk in 64 KiB chunks; nothing is buffered in RAM.
 * - Progress reports overall average speed (bytes / elapsed), never an
 *   instantaneous guess.
 */
@Singleton
class NativeHttpDownloader @Inject constructor(
    private val okHttp: OkHttpClient,
) {
    /**
     * Downloads [url] into [destFile] (a `.part` file). Returns the file
     * on success. [onProgress] receives (downloadedBytes, totalBytes or
     * -1, speedBytesPerSec). Cancellation is cooperative: the loop checks
     * the coroutine context between chunks.
     */
    suspend fun download(
        url: String,
        destFile: File,
        onProgress: (downloaded: Long, total: Long, speed: Long) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            destFile.parentFile?.mkdirs()
            val already = if (destFile.exists()) destFile.length() else 0L
            val total = headContentLength(url)

            val requestBuilder = Request.Builder().url(url)
            if (already > 0) requestBuilder.header("Range", "bytes=$already-")
            okHttp.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful && response.code != 206) {
                    return@withContext Result.failure(IOException("HTTP ${response.code} for $url"))
                }
                val body = response.body
                    ?: return@withContext Result.failure(IOException("Empty response body"))
                val resumed = response.code == 206 && already > 0
                val totalSize = when {
                    resumed -> total
                    else -> body.contentLength().takeIf { it > 0 } ?: total
                }
                var downloaded = if (resumed) already else 0L
                val startedAt = System.currentTimeMillis()
                RandomAccessFile(destFile, "rw").use { raf ->
                    if (resumed) {
                        raf.seek(already)
                    } else {
                        raf.setLength(0)
                        raf.seek(0)
                    }
                    val buffer = ByteArray(64 * 1024)
                    body.byteStream().use { input ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            raf.write(buffer, 0, read)
                            downloaded += read
                            val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
                            onProgress(downloaded, totalSize, downloaded * 1000L / elapsed)
                        }
                    }
                }
                if (!currentCoroutineContext().isActive) {
                    return@withContext Result.failure(
                        kotlinx.coroutines.CancellationException("Native HTTP download cancelled"),
                    )
                }
                Result.success(destFile)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** HEAD for Content-Length; -1 when unknown or the server refuses. */
    private fun headContentLength(url: String): Long {
        val request = Request.Builder().url(url).head().build()
        return runCatching {
            okHttp.newCall(request).execute().use { response ->
                response.header("Content-Length")?.toLongOrNull() ?: -1L
            }
        }.getOrDefault(-1L)
    }
}
