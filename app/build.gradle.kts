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
    // compileSdk 36 (CI runs #7/#9): the Nov 2026 stack (Compose 1.13.0,
    // material3 1.5.0, navigation 2.10.2, lifecycle 2.11.1, OkHttp 5.5.1)
    // requires minCompileSdk 37, but platforms;android-37 does NOT exist
    // in sdkmanager yet (run #9: "Failed to find package"). So the stack
    // below is pinned to versions whose AAR metadata proves minCompileSdk
    // <= 36 (verified 2026-11-29 from the actual AARs).
    compileSdk = 36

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
    // Compose BOM 2026.06.01 (was 2026.11.01): maps to Compose 1.11.4
    // (minCompileSdk 35, verified from the AAR). BOM 2026.08.00+ maps to
    // Compose 1.12.0+, which requires compileSdk 37 (platform not in
    // sdkmanager yet). Material 3 1.4.0 (minCompileSdk 35, verified).
    val composeBom = platform("androidx.compose:compose-bom:2026.06.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3:1.4.0")
    // Navigation Compose 2.9.0 (May 2025; AAR predates aar-metadata, no
    // minCompileSdk enforcement) and Lifecycle 2.10.0 (minCompileSdk 35,
    // verified from the AAR). The 2.10.2 / 2.11.1 lines require SDK 37.
    implementation("androidx.navigation:navigation-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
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

    // ---- Networking: OkHttp 5.4.0 (was 5.5.1; okhttp-android 5.4.0 has
    // minCompileSdk 36, verified from the AAR; 5.5.1 requires 37) ----
    // Native HTTP engine (Range resume). No separate curl binary.
    implementation("com.squareup.okhttp3:okhttp:5.4.0")

    // ---- Media engines (Phase 1 pinned) ----
    // yt-dlp via embedded CPython (Chaquopy, Python 3.13), in-process.
    // Free version: no curl-cffi, no in-app yt-dlp update (Phase 1 §A).
    implementation("dev.ffmpegkit-maintained:yt-dlp-android:2.0.2")
    // FFmpeg LGPL build (`-https` variant). NEVER use a `-gpl` variant.
    implementation("dev.ffmpegkit-maintained:ffmpeg-kit-https:8.1.7")
    // Phone test 29 Nov 2026: FFmpegKitConfig's static init needs
    // com.arthenica.smartexception.java.Exceptions, but the
    // ffmpeg-kit-https 8.1.7 POM declares NO dependencies, so Gradle
    // never pulls it in — the probe died with NoClassDefFoundError
    // ("Failed resolution of: Lcom/arthenica/smartexception/java/Exceptions;").
    // Verified: smart-exception-java 0.2.1 (latest on Maven Central)
    // contains that class.
    implementation("com.arthenica:smart-exception-java:0.2.1")

    // ---- Tests ----
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
}
