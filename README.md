# NEXUS Downloader — Android app (Phase 2 prototype)

Polyglot Android download manager: Kotlin + Compose UI, Rust core
(Phase 4), embedded Python + yt-dlp, aria2c, FFmpeg. GitHub Releases
distribution — **not** Play Store (full yt-dlp version).

> **Status: Phase 2 prototype scaffold. No build has run yet.**
> This VM has no Java/Android SDK, so nothing here is compiled or
> proven. The first real build happens in CI
> (`.github/workflows/android.yml`). Do not claim this builds until CI
> is green. See `../phase1/PHASE2-PROTOTYPE-CHECKLIST.md`.

## Pinned baseline (Phase 1 decision, 2026-11-29)

| Item | Version |
|---|---|
| AGP / Gradle / Kotlin / JDK / NDK | 9.1.1 / 9.3.1 / 2.2.10 / 17 / 28.2.13676358 |
| compileSdk / targetSdk / minSdk | 36 / 36 / 26 |
| Compose BOM / Material 3 | 2026.11.01 / 1.5.0 |
| Room / DataStore / Hilt / WorkManager | 2.8.5 / 1.3.0 / 1.4.0 / 2.12.0 |
| OkHttp (native HTTP, Range resume) | 5.5.1 |
| yt-dlp-android (embedded CPython 3.13) | 2.0.2 |
| ffmpeg-kit-https (LGPL) | 8.1.7 |
| ABI | arm64-v8a only |

No `+` versions anywhere. Room 3.x is deliberately NOT used.
No `org.jetbrains.kotlin.android` plugin (AGP 9 built-in).

## Layout

```
app/                          Gradle project root (copy this whole folder
settings.gradle.kts           into the repo as the repo root)
build.gradle.kts
gradle.properties
gradle/wrapper/               gradle-wrapper.properties (Gradle 9.3.1)
gradlew / gradlew.bat         delegates to system gradle until the real
                              wrapper jar is generated (see file header)
.github/workflows/android.yml  CI: JDK 17, Gradle 9.3.1, debug APK,
                              16 KB alignment check, APK artifact
app/
  build.gradle.kts
  src/main/AndroidManifest.xml
  src/main/java/com/mthtamim/nexusdownloader/
    NexusApplication.kt       Hilt + WorkManager config
    MainActivity.kt           Compose entry, POST_NOTIFICATIONS request
    ui/theme/Theme.kt         AMOLED dark (#000000) + light, emerald
    ui/navigation/NexusNav.kt Dashboard only (prototype)
    ui/dashboard/             DashboardScreen + ViewModel (real Room data)
    core/model/               DownloadEngine/Status, MediaInfo/Format,
                              YtDlpProgress — the common task model
    core/data/                Room entity/DAO/DB, DataStore settings,
                              DownloadRepository (orchestrator)
    core/di/AppModule.kt      Hilt providers
    engines/ytdlp/            YtDlpAdapter + YtDlpAndroidAdapter
    engines/aria2/            Aria2cClient (localhost RPC :6800)
    engines/ffmpeg/           FFmpegKitWrapper (LGPL)
    engines/native/           NativeHttpDownloader (OkHttp, Range resume)
    services/                 DownloadForegroundService (dataSync),
                              DownloadWorker (UIDT)
  src/main/jniLibs/arm64-v8a/ README only — aria2c binary NOT bundled
```

## How the engines work

- **yt-dlp**: `YtDlp.init()` once (lazy, IO thread), `YtDlpRequest`
  + `YtDlp.executeAsync` with `DownloadProgressCallback`. Metadata via
  `--dump-json --skip-download`, parsed from callback lines. No in-app
  yt-dlp update (removed in 2.0.0) — bump the library to update yt-dlp.
  Free version has no curl-cffi: some sites may 403; cookie file
  (`--cookies`, Netscape format) is the workaround. Cookies are never
  logged or stored in Room.
- **aria2c**: binary NOT included. Add the official 1.37.0 aarch64
  build as `app/src/main/jniLibs/arm64-v8a/libaria2c.so` and pin its
  SHA-256 in that folder's README. The client starts it from
  `nativeLibraryDir` only (W^X) and talks JSON-RPC on 127.0.0.1:6800
  with a per-install random secret from DataStore.
- **FFmpeg**: JNI via FFmpegKit (`-https`, LGPL). `-gpl` variants are
  forbidden. `ffmpeg -L` output is the runtime licence proof.
- **Native HTTP**: OkHttp, `Range` resume, streams to `.part` files.
- **Storage**: downloads land in app-private `nexus-parts/*.part`,
  then publish via MediaStore to Downloads/NEXUS. No
  `MANAGE_EXTERNAL_STORAGE`.
- **Background**: UIDT WorkManager job is the main path; the
  `dataSync` foreground service is foreground-only (Android 15 caps
  it at 6h/24h; `onTimeout()` just stops — Room already holds the
  latest progress).

## Licences (not legal advice)

- yt-dlp: Unlicense. yt-dlp-android: MIT.
- aria2c 1.37.0: GPLv2 — shipping the binary carries GPL conditions
  (licence notice + source offer); keep them documented.
- FFmpegKit `-https` 8.1.7: LGPL. Never use a `-gpl` variant.
- NEXUS's own code: licence decision still open (do not assume).

## DRM

DRM-protected content is never downloaded (standing rule).

## Push instructions (for the parent agent / Tamim)

1. Copy the contents of this `app/` folder into the empty repo
   `mthtamim/NexusDownloader` as the repo root.
2. Run `gradle wrapper --gradle-version 9.3.1` on a machine with
   Gradle, commit the generated `gradle/wrapper/gradle-wrapper.jar`,
   and switch the CI step from `gradle` to `./gradlew`.
3. Push. Watch the CI run: it must go green before anything is
   claimed working. Known CI risks are listed in the checklist
   (KSP version, `setUserInitiated` on WorkManager 2.12.0,
   single-arg `YtDlpRequest.addOption`, `--version` probe).
4. Do NOT add the aria2c binary yet — download it, verify SHA-256,
   pin it, then add it in a separate commit (test #9).

## What is NOT proven yet

Everything in `../phase1/PHASE2-PROTOTYPE-CHECKLIST.md` — the 10
Phase 1 acceptance criteria, all untested. In particular: no local
build ran here, `YtDlp.init()` has never run on a phone, the bundled
yt-dlp version is unknown, and the aria2c binary is missing.
