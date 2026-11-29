// NEXUS Downloader — root build file.
// Pinned baseline (Phase 1 decision, 2026-11-29):
//   AGP 9.1.1, Gradle 9.3.1, Kotlin 2.2.10, JDK 17, NDK 28.2.13676358.
// AGP 9 ships the Kotlin Gradle plugin built in: do NOT add
// `org.jetbrains.kotlin.android` — AGP 9 errors if it is applied
// (Phase 1 report, Task C §4).
plugins {
    id("com.android.application") version "9.1.1" apply false
    id("com.android.library") version "9.1.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.10" apply false
    // KSP release train for Kotlin 2.2.10 — CI must resolve this exact
    // version; if it fails to resolve, bump only the KSP patch train.
    id("com.google.devtools.ksp") version "2.2.10-1.0.2" apply false
    id("com.google.dagger.hilt.android") version "1.4.0" apply false
}
