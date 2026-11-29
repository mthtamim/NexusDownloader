package com.mthtamim.nexusdownloader.engines.ytdlp

import com.mthtamim.nexusdownloader.core.model.MediaFormat
import com.mthtamim.nexusdownloader.core.model.MediaInfo
import com.mthtamim.nexusdownloader.core.model.YtDlpDownloadRequest
import com.mthtamim.nexusdownloader.core.model.YtDlpProgress
import java.io.File

/**
 * yt-dlp adapter interface (Phase 1 decision).
 *
 * The interface is ours, not the library's, so the underlying library
 * (yt-dlp-android today) can be replaced later without touching the
 * repository or UI. No DRM-protected content is ever requested through
 * this adapter (standing rule).
 */
interface YtDlpAdapter {

    /** True once the embedded Python runtime has started successfully. */
    suspend fun isAvailable(): Boolean

    /** Metadata + formats for a URL, without downloading. */
    suspend fun extractInfo(url: String): MediaInfo

    /** Formats only (implemented via [extractInfo]). */
    suspend fun listFormats(url: String): List<MediaFormat>

    /**
     * Downloads to [YtDlpDownloadRequest.outputDir]. Progress is reported
     * through the callback (percent / ETA / bytes when yt-dlp reports
     * them). Returns the finished file on success.
     *
     * The callback is a plain (non-suspend) lambda because yt-dlp calls
     * it from its own thread; callers that need suspend work (e.g. Room
     * writes) must launch it themselves.
     */
    suspend fun download(
        request: YtDlpDownloadRequest,
        onProgress: (YtDlpProgress) -> Unit,
    ): Result<File>

    /**
     * Requests cancellation of the in-flight call. See the implementation
     * for the exact (limited) semantics — there is no verified
     * library-level cancel API.
     */
    fun cancel()

    /**
     * Bundled yt-dlp version (e.g. "2026.11.23"), or null when it cannot
     * be determined. Used by Phase 1 acceptance test #8.
     */
    suspend fun bundledVersion(): String?
}
