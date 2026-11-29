package com.mthtamim.nexusdownloader.engines.ffmpeg

import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * FFmpeg wrapper on `dev.ffmpegkit-maintained:ffmpeg-kit-https:8.1.7`
 * (Phase 1 decision).
 *
 * - Same package/classes as the original FFmpegKit
 *   (`com.arthenica.ffmpegkit.*`) — the maintained fork is a drop-in
 *   replacement (group id changed only).
 * - **LGPL build only.** The `-https` variant used here contains no GPL
 *   encoders and no non-free code. NEVER swap in a `-gpl` variant:
 *   it would change the app's licence obligations. [licenseText]
 *   (`ffmpeg -L`) is the runtime proof — Phase 1 test #10.
 * - FFmpeg runs in-process via JNI (`FFmpegKit.execute`), so the W^X
 *   exec restriction does not apply here.
 * - No DRM-protected content is processed (standing rule).
 */
@Singleton
class FFmpegKitWrapper @Inject constructor() {

    /** e.g. "n8.1.2". */
    fun ffmpegVersion(): String = FFmpegKitConfig.getFFmpegVersion()

    fun ffmpegKitVersion(): String = FFmpegKitConfig.getVersion()

    /**
     * Output of `ffmpeg -L`: the licence block the binary itself
     * reports. Phase 1 test #10 must show LGPL here and must NOT show
     * GPL/non-free components.
     */
    suspend fun licenseText(): String = withContext(Dispatchers.IO) {
        FFmpegKit.execute("-L").output ?: ""
    }

    /** FFprobe JSON for a file, or null when probing fails. */
    suspend fun probeJson(file: File): String? = withContext(Dispatchers.IO) {
        val session = FFprobeKit.execute(
            "-v error -show_format -show_streams -of json \"${file.absolutePath}\"",
        )
        if (ReturnCode.isSuccess(session.returnCode)) session.output else null
    }

    /** Merges a video-only and an audio-only file (stream copy, no
     * re-encode) — what yt-dlp needs after separate downloads. */
    suspend fun mergeAudioVideo(video: File, audio: File, output: File): Boolean =
        withContext(Dispatchers.IO) {
            val session = FFmpegKit.execute(
                "-i \"${video.absolutePath}\" -i \"${audio.absolutePath}\" " +
                    "-c copy \"${output.absolutePath}\"",
            )
            ReturnCode.isSuccess(session.returnCode)
        }

    /** Extracts audio with the native AAC encoder (LGPL-safe; no
     * libmp3lame / libfdk_aac, which are GPL / non-free). */
    suspend fun extractAudioAac(input: File, output: File): Boolean =
        withContext(Dispatchers.IO) {
            val session = FFmpegKit.execute(
                "-i \"${input.absolutePath}\" -vn -c:a aac -b:a 192k " +
                    "\"${output.absolutePath}\"",
            )
            ReturnCode.isSuccess(session.returnCode)
        }

    /** Cancels all running FFmpeg sessions. */
    fun cancelAll() {
        FFmpegKit.cancel()
    }
}
