package com.mthtamim.nexusdownloader.core.model

/**
 * The common download model shared by every engine (Phase 1 decision).
 * Every engine reports progress/status in these terms; no engine invents
 * its own task shape.
 */
enum class DownloadEngine {
    /** yt-dlp (embedded CPython). Media URLs, playlists, formats. */
    YT_DLP,

    /** aria2c via localhost JSON-RPC. Multi-connection direct downloads. */
    ARIA2,

    /** Native HTTP via OkHttp with Range resume. Direct file URLs. */
    NATIVE_HTTP,

    /** FFmpeg post-processing only (merge / extract audio). Never a
     * downloader by itself. */
    FFMPEG,
}

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED,
}

/** One format offered for a media URL (from yt-dlp `extract_info`). */
data class MediaFormat(
    val formatId: String,
    /** Human label, e.g. "720p mp4" or "audio only (m4a)". */
    val label: String,
    val ext: String,
    val height: Int? = null,
    val fileSizeBytes: Long? = null,
    val isAudioOnly: Boolean = false,
    // NOTE: stream URLs from yt-dlp are deliberately NOT stored here.
    // They are signed and short-lived; persisting them would leak
    // credentials and break on reuse. Only the format id is kept.
)

/** Metadata for a URL, without downloading anything. */
data class MediaInfo(
    val url: String,
    val title: String,
    val durationSeconds: Long? = null,
    val formats: List<MediaFormat> = emptyList(),
    val isPlaylist: Boolean = false,
    /** Stable page URLs of playlist entries (never signed stream URLs). */
    val playlistEntryUrls: List<String> = emptyList(),
)

/** Live progress from yt-dlp. Bytes are null when yt-dlp has not
 * reported them yet — the UI must show "unknown" then, never a guess. */
data class YtDlpProgress(
    /** 0..100, from yt-dlp's own progress callback. */
    val percent: Float,
    val etaSeconds: Long? = null,
    val downloadedBytes: Long? = null,
    val totalBytes: Long? = null,
    val speedBytesPerSec: Long? = null,
    /** Last raw output line (shown in diagnostics, never containing
     * cookies or tokens). */
    val lastLine: String? = null,
)

data class YtDlpDownloadRequest(
    val url: String,
    /** yt-dlp format selector, e.g. "bestvideo*+bestaudio/best". */
    val formatSelector: String = "bestvideo*+bestaudio/best",
    /** App-private directory; the finished file is published to
     * MediaStore/SAF afterwards (SAF URIs are not passed to yt-dlp). */
    val outputDir: java.io.File,
    /** Output template without a directory, e.g. "%(title)s.%(ext)s". */
    val outputTemplate: String = "%(title)s.%(ext)s",
    val writeSubtitles: Boolean = false,
    val subtitleLanguages: List<String> = listOf("en"),
    val audioOnly: Boolean = false,
    /** Netscape-format cookie file, or null. Never logged, never stored
     * in Room. `--cookies-from-browser` does not work on Android. */
    val cookieFile: java.io.File? = null,
)
