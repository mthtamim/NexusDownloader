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
    // KSP release train for Kotlin 2.2.10 — verified on Maven Central
    // 2026-11-29: 2.2.10-2.0.2 exists (Aug 14, 2025). The earlier
    // 2.2.10-1.0.2 does NOT exist — CI run #3 failed resolving it.
    id("com.google.devtools.ksp") version "2.2.10-2.0.2" apply false
    // com.google.dagger Hilt is 2.x, NOT 1.4.0 — 1.4.0 is the androidx.hilt
    // line. 2.59.2 (Feb 2026) is required for AGP 9: older Hilt references
    // AGP's removed BaseExtension ("Android BaseExtension not found", CI #5).
    id("com.google.dagger.hilt.android") version "2.59.2" apply false
}
