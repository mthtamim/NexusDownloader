package com.mthtamim.nexusdownloader.engines.ytdlp

import android.content.Context
import dev.ffmpegkit_maintained.ytdlp.DownloadProgressCallback
import dev.ffmpegkit_maintained.ytdlp.YtDlp
import dev.ffmpegkit_maintained.ytdlp.YtDlpException
import dev.ffmpegkit_maintained.ytdlp.YtDlpRequest
import dev.ffmpegkit_maintained.ytdlp.YtDlpResponse
import com.mthtamim.nexusdownloader.core.model.MediaFormat
import com.mthtamim.nexusdownloader.core.model.MediaInfo
import com.mthtamim.nexusdownloader.core.model.YtDlpDownloadRequest
import com.mthtamim.nexusdownloader.core.model.YtDlpProgress
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * yt-dlp implementation on top of `dev.ffmpegkit-maintained:yt-dlp-android:2.0.2`
 * (embedded CPython 3.13 via Chaquopy, in-process — Phase 1 decision).
 *
 * API facts verified against the library's own sources (2026-11-29):
 * - Package `dev.ffmpegkit_maintained.ytdlp` (verified from the 2.0.2
 *   AAR's classes.jar — Phase 1's `com.lucquebec.ytdlp` was WRONG);
 *   `YtDlp.init(context)` throws
 *   `YtDlpException`; `YtDlpRequest(url).setOutputTemplate(..)
 *   .addOption("-f", "..")`; `YtDlp.execute(request, callback)` and
 *   `YtDlp.executeAsync(request, callback)` returning
 *   `Future<YtDlpResponse>` (1.0.0 release commit; the 2.0.0 changelog
 *   states the Java API is unchanged apart from the removed in-app
 *   updater).
 * - `DownloadProgressCallback.onProgressUpdate(float progress,
 *   long etaInSeconds, String line)` — progress is a 0..100 percent
 *   (README example logs `progress + "% - ETA " + eta + "s"`).
 * - `YtDlp.updateYtDlp(context, callback)` exists in 2.x but is the
 *   in-app updater — never call it (free version: no in-app update).
 *
 * BUNDLED yt-dlp VERSION (verified 29 Nov 2026 from the 2.0.2 AAR's
 * `yt_dlp/version.pyc`): **2026.06.09** — about 5.5 months old, past
 * yt-dlp's 90-day staleness warning. Phase 1's "2026.11.23" was
 * WRONG (that is the latest standalone release, not what this AAR
 * bundles). The library's `updateYtDlp()` is a stub that just says
 * in-app update is unsupported, and 2.0.2 is the latest
 * yt-dlp-android release — so the bundled yt-dlp CANNOT be updated
 * until the library ships a newer version.
 *
 * PHONE TEST (29 Nov 2026): plain YouTube extract 403s
 * ("unable to download video data: HTTP Error 403") — still 403s
 * with the web-client override (run #15/#16 builds, WiFi). Likely
 * causes, in order: (1) the stale June extractor against November
 * YouTube (SABR / PO-token wall — ytdlp.org's first fix is "update
 * yt-dlp", which we cannot do yet); (2) no JavaScript runtime in
 * the AAR, so the `n` signature challenge can't be solved;
 * (3) the shared mess-WiFi IP may be flagged (no SIM in the phone,
 * so no mobile-data test). Workaround (see [youTubeClientArgs]):
 * `player_client=all` sweeps every client in one pass. A bundled
 * QuickJS runtime (`--js-runtimes quickjs:<path>`) is a longer-term
 * fix, not done here — it needs a native qjs binary first.
 *
 * UNCERTAINTY (marked where it occurs, CI/phone tests must confirm):
 * 1. `YtDlpRequest.addOption(String)` single-argument form for flag-only
 *    options (`--dump-json`, `--skip-download`): the 1.0.0 source forwards
 *    lone option keys via `inner.addOption(key)`, which implies the form
 *    exists, but it was not seen in the 2.0.2 README. If CI fails to
 *    compile, use the compat shim's `YoutubeDL.getVideoInfo` instead.
 * 2. `--version` probe in [bundledVersion]: whether `YtDlpRequest`
 *    accepts an empty URL and whether `--version` short-circuits before
 *    URL handling was NOT verified. Test #8 must confirm on the phone.
 * 3. Cancellation: no cancel API is documented in the 2.0.2 README.
 *    [cancel] cancels the `Future` (thread interrupt); the embedded
 *    Python call may still run to completion. Callers must treat a
 *    cancelled task as cancelled in Room regardless.
 */
@Singleton
class YtDlpAndroidAdapter @Inject constructor(
    @ApplicationContext private val context: Context,
) : YtDlpAdapter {

    private val initialized = AtomicBoolean(false)
    private val cancelled = AtomicBoolean(false)

    @Synchronized
    private fun ensureInitialized() {
        if (initialized.get()) return
        try {
            YtDlp.init(context)
            initialized.set(true)
        } catch (e: YtDlpException) {
            throw IllegalStateException("yt-dlp failed to initialise (embedded Python did not start)", e)
        }
    }

    override suspend fun isAvailable(): Boolean = withContext(Dispatchers.IO) {
        runCatching { ensureInitialized() }.isSuccess
    }

    override suspend fun extractInfo(url: String): MediaInfo = withContext(Dispatchers.IO) {
        ensureInitialized()
        val jsonLines = mutableListOf<String>()
        val callback = DownloadProgressCallback { _, _, line ->
            if (line.trimStart().startsWith("{")) jsonLines.add(line)
        }
        // UNCERTAINTY (1): single-arg addOption form — see class doc.
        val request = YtDlpRequest(url)
            .addOption("--dump-json")
            .addOption("--skip-download")
        youTubeClientArgs(request)
        executeRequest(request, callback)
        val jsonText = jsonLines.firstOrNull()
            ?: throw IllegalStateException("yt-dlp returned no JSON metadata for this URL")
        parseMediaInfo(JSONObject(jsonText), url)
    }

    override suspend fun listFormats(url: String): List<MediaFormat> =
        extractInfo(url).formats

    override suspend fun download(
        request: YtDlpDownloadRequest,
        onProgress: (YtDlpProgress) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        ensureInitialized()
        cancelled.set(false)
        request.outputDir.mkdirs()
        val startedAt = System.currentTimeMillis()

        val ytRequest = YtDlpRequest(request.url)
            .setOutputTemplate(File(request.outputDir, request.outputTemplate).absolutePath)
            .addOption("-f", request.formatSelector)
        youTubeClientArgs(ytRequest)
        if (request.writeSubtitles) {
            ytRequest.addOption("--write-subs")
            ytRequest.addOption("--sub-langs", request.subtitleLanguages.joinToString(","))
        }
        if (request.audioOnly) {
            // Audio-only without re-encoding: prefer an m4a audio stream.
            // (The format selector is overridden, not the -x postprocessor,
            // so no FFmpeg transcode is needed — Phase 1 test #6.)
            ytRequest.addOption("-f", "bestaudio[ext=m4a]/bestaudio/best")
        }
        request.cookieFile?.let { cookies ->
            // Two-arg form verified in the library README (cookies example).
            ytRequest.addOption("--cookies", cookies.absolutePath)
        }

        val callback = DownloadProgressCallback { progress, eta, line ->
            if (cancelled.get()) return@DownloadProgressCallback
            onProgress(parseProgressLine(progress, eta, line))
        }
        try {
            executeRequest(ytRequest, callback)
        } catch (e: CancellationException) {
            return@withContext Result.failure(e)
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }
        if (cancelled.get()) {
            return@withContext Result.failure(CancellationException("yt-dlp download cancelled"))
        }
        // yt-dlp names the file from the title; find the file it produced.
        val produced = request.outputDir.listFiles()
            ?.filter { it.isFile && it.lastModified() >= startedAt - 1_000 }
            ?.maxByOrNull { it.lastModified() }
            ?: return@withContext Result.failure(
                IllegalStateException("yt-dlp finished but no output file appeared in ${request.outputDir}"),
            )
        Result.success(produced)
    }

    override fun cancel() {
        // No verified library-level cancel API (see class doc, point 3).
        // The flag stops progress dispatch immediately; the Future is
        // cancelled from the coroutine in executeRequest, which interrupts
        // the thread running the Python call. The call may still finish
        // in the background — the repository marks the task CANCELLED
        // regardless and ignores the late result.
        cancelled.set(true)
    }

    override suspend fun bundledVersion(): String? = withContext(Dispatchers.IO) {
        // NOTE (phone test 29 Nov 2026): exceptions propagate on purpose
        // — the ViewModel shows the failure reason in diagnostics.
        // Returns null only when the probe ran but printed no version.
        ensureInitialized()
        // FIX (phone test 29 Nov 2026): the old probe read the
        // version from callback lines, but `--version` prints to
        // stdout, which the callback never delivers — so the
        // dashboard always showed "unknown" even though yt-dlp
        // works. Read YtDlpResponse.output instead.
        // UNCERTAINTY (2): empty-URL --version probe — see class doc.
        val request = YtDlpRequest("").addOption("--version")
        val response = executeRequest(request, null)
        response.output?.lines()
            ?.firstOrNull { it.trim().matches(Regex("\\d{4}\\.\\d{2}\\.\\d{2}.*")) }
            ?.trim()
    }

    /**
     * YouTube player-client override (see class doc). The `youtube:`
     * prefix means this only affects the YouTube extractor — other
     * sites are untouched.
     */
    private fun youTubeClientArgs(request: YtDlpRequest): YtDlpRequest =
        request.addOption("--extractor-args", "youtube:player_client=all")

    /**
     * Runs a request through `YtDlp.executeAsync` so the calling coroutine
     * can cancel it: cancellation cancels the Future (thread interrupt).
     * The synchronous `YtDlp.execute` has no such hook.
     */
    private suspend fun executeRequest(
        request: YtDlpRequest,
        callback: DownloadProgressCallback?,
    ): YtDlpResponse = suspendCancellableCoroutine { cont ->
        val future = YtDlp.executeAsync(request, callback)
        cont.invokeOnCancellation { future.cancel(true) }
        try {
            val response = future.get()
            if (cont.isActive) cont.resume(response)
        } catch (e: Exception) {
            if (cont.isActive) cont.resumeWithException(e)
        }
    }

    private fun parseMediaInfo(json: JSONObject, url: String): MediaInfo {
        val formats = mutableListOf<MediaFormat>()
        val formatsJson = json.optJSONArray("formats")
        if (formatsJson != null) {
            for (i in 0 until formatsJson.length()) {
                val f = formatsJson.optJSONObject(i) ?: continue
                val formatId = f.optString("format_id", "").ifBlank { continue }
                val height = f.optInt("height", -1).takeIf { it > 0 }
                val vcodec = f.optString("vcodec", "")
                val acodec = f.optString("acodec", "")
                val audioOnly = vcodec == "none" && acodec != "none"
                val label = when {
                    audioOnly -> "audio only (${f.optString("ext", "")})"
                    height != null -> "${height}p ${f.optString("ext", "")}"
                    else -> f.optString("format_note", f.optString("ext", formatId))
                }
                val size = f.optLong("filesize", -1L).takeIf { it > 0 }
                    ?: f.optLong("filesize_approx", -1L).takeIf { it > 0 }
                formats.add(
                    MediaFormat(
                        formatId = formatId,
                        label = label,
                        ext = f.optString("ext", ""),
                        height = height,
                        fileSizeBytes = size,
                        isAudioOnly = audioOnly,
                    ),
                )
            }
        }
        val entryUrls = mutableListOf<String>()
        val entries = json.optJSONArray("entries")
        if (entries != null) {
            for (i in 0 until entries.length()) {
                val entry = entries.optJSONObject(i) ?: continue
                entry.optString("webpage_url", "").takeIf { it.isNotBlank() }?.let { entryUrls.add(it) }
            }
        }
        return MediaInfo(
            url = url,
            title = json.optString("title", url).ifBlank { url },
            durationSeconds = json.optLong("duration", -1L).takeIf { it >= 0 },
            formats = formats,
            isPlaylist = entryUrls.isNotEmpty() || json.optString("_type", "") == "playlist",
            playlistEntryUrls = entryUrls,
        )
    }

    // yt-dlp progress lines look like:
    //   [download]  23.5% of 120.45MiB at  2.10MiB/s ETA 00:44
    // Bytes are parsed from the line when present; when yt-dlp has not
    // printed them yet the fields stay null (never guessed).
    private val percentOfRegex = Regex("""([\d.]+)% of\s+([\d.]+)(KiB|MiB|GiB)""")
    private val speedRegex = Regex("""at\s+([\d.]+)(KiB|MiB|GiB)/s""")

    private fun parseProgressLine(progress: Float, eta: Long, line: String): YtDlpProgress {
        val ofMatch = percentOfRegex.find(line)
        val speedMatch = speedRegex.find(line)
        val total = ofMatch?.let { it.groupValues[2].toDoubleOrNull()?.times(unitBytes(it.groupValues[3]))?.toLong() }
        val downloaded = if (ofMatch != null && total != null) {
            (total * (ofMatch.groupValues[1].toDoubleOrNull() ?: 0.0) / 100.0).toLong()
        } else {
            null
        }
        val speed = speedMatch?.let {
            it.groupValues[1].toDoubleOrNull()?.times(unitBytes(it.groupValues[2]))?.toLong()
        }
        return YtDlpProgress(
            percent = progress,
            etaSeconds = eta.takeIf { it > 0 },
            downloadedBytes = downloaded,
            totalBytes = total,
            speedBytesPerSec = speed,
            lastLine = line,
        )
    }

    private fun unitBytes(unit: String): Double = when (unit) {
        "KiB" -> 1024.0
        "MiB" -> 1024.0 * 1024.0
        "GiB" -> 1024.0 * 1024.0 * 1024.0
        else -> 1.0
    }
}
