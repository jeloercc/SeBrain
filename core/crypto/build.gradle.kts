// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

plugins {
    id("com.android.library")
}

android {
    namespace = "com.sebrain.core.crypto"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        minSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    // android.jar only has stubs of org.json.
    testImplementation("org.json:json:20240303")

    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    // Post-quantum provider probe only (docs/design-post-quantum.md); not shipped in the app.
    androidTestImplementation("org.bouncycastle:bcprov-jdk18on:1.86")
}
