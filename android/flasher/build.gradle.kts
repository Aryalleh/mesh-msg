// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Copyright (c) 2026 Aryalleh (https://github.com/Aryalleh)
// Required Notice: keep this header in all copies. Noncommercial use only; see LICENSE and NOTICE. [id: 2aefc1dc-32b4-4cd8-b686-cc0f162fb19c]
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Mava Board for Android: the board flasher (docs/flashing.md: writes the board
// images over USB-OTG, sets Wi-Fi and LoRa) and, in pre-releases, the Screen tab
// (docs/screen.md: the board's screen, keys, speaker and microphone over USB).
// The images come from the board build (scripts/build-flasher.sh writes
// dist/board-images/); pass -PboardImages=<dir>. Without them the app builds and
// tells the user this copy carries no firmware.
val boardImages = (findProperty("boardImages") as String?)?.let { file(it) }
    ?: rootProject.file("../dist/board-images")
val boardAssets = layout.buildDirectory.dir("generated/boardAssets")
val copyBoardImages by tasks.registering(Sync::class) {
    from(boardImages) { include("images.txt", "variants.txt", "VERSION", "*.bin") }
    into(boardAssets.map { it.dir("board") })
}

android {
    namespace = "org.meshmsg.flasher"
    compileSdk = 35

    defaultConfig {
        applicationId = "org.meshmsg.flasher"
        minSdk = 26
        targetSdk = 35
        versionCode = (findProperty("versionCode") as String?)?.toInt() ?: 1
        versionName = (findProperty("versionName") as String?) ?: "0.1.0-dev"
        androidResources.localeFilters += listOf("en", "fa")
        // The Screen tab drives the firmware's pre-release hardware simulators:
        // pre-releases ("-" in the version) and dev builds only, as the firmware.
        buildConfigField("boolean", "SIMULATORS", (versionName?.contains('-') ?: true).toString())
    }
    sourceSets["main"].assets.srcDir(boardAssets)

    // The same public debug key as the app (android/debug.keystore): CI builds
    // install over each other.
    signingConfigs {
        getByName("debug") {
            storeFile = rootProject.file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    lint {
        abortOnError = true
        warningsAsErrors = false
        disable += setOf("MissingTranslation")
    }
}

tasks.named("preBuild") { dependsOn(copyBoardImages) }

dependencies {
    implementation(project(":boardlink"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)

    testImplementation(libs.junit)
}
