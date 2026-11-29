// NEXUS Downloader — app module (Phase 2 prototype).
// Pinned baseline ONLY from the Phase 1 decision (2026-11-29). No `+`
// versions anywhere. Anything not pinned by Phase 1 is marked below.
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

android {
    namespace = "com.mthtamim.nexusdownloader"
    // compileSdk 37 (CI run #7): Compose 1.13.0 / navigation-compose 2.10.2 /
    // core-ktx 1.19.0 / OkHttp 5.5.1 and 13 more deps require minCompileSdk 37.
    // targetSdk stays 36 — no behaviour change, only the compile API level.
    compileSdk = 37

    defaultConfig {
        applicationId = "com.mthtamim.nexusdownloader"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0-phase2-prototype"
        // arm64-v8a ONLY (Phase 1 decision). No other ABI is packaged.
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    // Pinned by Phase 1 (Task C §4): NDK 28.2.13676358 (16 KB page-size
    // aligned .so output; required for targetSdk 35+).
    ndkVersion = "28.2.13676358"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        jvmToolchain(17)
    }

    buildFeatures {
        compose = true
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }

    // Prototype scaffold: lint must not fail the first CI build on
    // non-code issues (e.g. missing translations). Re-enable strict lint
    // before any release build.
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    // ---- Kotlin / Compose ----
    // Compose BOM 2026.11.01, Material 3 1.5.0 (Phase 1 pinned).
    val composeBom = platform("androidx.compose:compose-bom:2026.11.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3:1.5.0")
    // Navigation Compose 2.10.2, Lifecycle 2.11.1 (Phase 1 report, Task C §4).
    implementation("androidx.navigation:navigation-compose:2.10.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    // Activity Compose — NOT pinned by Phase 1; 1.10.1 is a released
    // version. CI must resolve it; bump only with a reason.
    implementation("androidx.activity:activity-compose:1.10.1")
    // core-ktx — NOT pinned by Phase 1; 1.16.0 is a released version.
    implementation("androidx.core:core-ktx:1.16.0")
    // Coroutines — NOT pinned by Phase 1; 1.10.2 pairs with Kotlin 2.2.x.
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // ---- Room 2.8.5 + DataStore 1.3.0 (Phase 1 pinned) ----
    // NOTE: Room 3.x is deliberately NOT used (Phase 1: KMP-only line).
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    implementation("androidx.datastore:datastore-preferences:1.3.0")

    // ---- Hilt (corrected 2026-11-29, CI runs #4/#5) ----
    // com.google.dagger Hilt is 2.59.2 — 2.57.1 fails on AGP 9
    // ("Android BaseExtension not found"). "1.4.0" is the androidx.hilt
    // line, which is correct for hilt-work below.
    implementation("com.google.dagger:hilt-android:2.59.2")
    ksp("com.google.dagger:hilt-compiler:2.59.2")
    // Hilt WorkManager integration (androidx.hilt 1.4.0, released 1 Jul 2026).
    implementation("androidx.hilt:hilt-work:1.4.0")
    // Hilt navigation-compose (for hiltViewModel() in Compose) — NOT
    // pinned by Phase 1; 1.2.0 is a released version. CI must resolve it.
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")

    // ---- WorkManager 2.12.0 (Phase 1 pinned) ----
    // UIDT (user-initiated data transfer) is the main background path.
    implementation("androidx.work:work-runtime-ktx:2.12.0")

    // ---- Networking: OkHttp 5.5.1 (Phase 1 pinned) ----
    // Native HTTP engine (Range resume). No separate curl binary.
    implementation("com.squareup.okhttp3:okhttp:5.5.1")

    // ---- Media engines (Phase 1 pinned) ----
    // yt-dlp via embedded CPython (Chaquopy, Python 3.13), in-process.
    // Free version: no curl-cffi, no in-app yt-dlp update (Phase 1 §A).
    implementation("dev.ffmpegkit-maintained:yt-dlp-android:2.0.2")
    // FFmpeg LGPL build (`-https` variant). NEVER use a `-gpl` variant.
    implementation("dev.ffmpegkit-maintained:ffmpeg-kit-https:8.1.7")

    // ---- Tests ----
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
}
