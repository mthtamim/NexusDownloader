# NEXUS Downloader — ProGuard rules (prototype).
# Release builds do not minify yet (see app/build.gradle.kts), so this file
# is intentionally minimal. Add keep rules for Room, Hilt and the
# yt-dlp-android / FFmpegKit JNI entry points before enabling minification.
-keep class com.mthtamim.nexusdownloader.** { *; }
