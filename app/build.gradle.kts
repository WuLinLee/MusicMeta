plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.wulinlee.musicmeta"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.wulinlee.musicmeta"
        minSdk = 29
        targetSdk = 35
        versionCode = 81
        versionName = "1.83"
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".debug.phase1b"
            versionNameSuffix = "-debug"
        }
        release { isMinifyEnabled = false }
        // Release-like preview for real-device performance checks without replacing the
        // installed formal app. It is deliberately non-debuggable but separately packaged.
        create("preview") {
            initWith(getByName("release"))
            applicationIdSuffix = ".preview"
            versionNameSuffix = "-preview"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    lint {
        // This detector crashes with the current Kotlin analysis API; the app does not use LiveData.
        disable += "NullSafeMutableLiveData"
    }
    testOptions { unitTests.isReturnDefaultValues = true }
}
dependencies {
    // Keep all Media3 modules on one verified stable version.
    val media3Version = "1.9.4"
    val workManagerVersion = "2.12.0"
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-service:2.8.7")
    // Phase 4 foundation only; no Worker is scheduled in this PR.
    implementation("androidx.work:work-runtime-ktx:$workManagerVersion")
    implementation("androidx.media3:media3-common:$media3Version")
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-session:$media3Version")
    implementation("androidx.media3:media3-datasource-okhttp:$media3Version")
    implementation("androidx.savedstate:savedstate-ktx:1.2.1")
    implementation(platform("androidx.compose:compose-bom:2025.02.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.navigation:navigation-compose:2.9.8")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // Execute GD Studio's currently published checksum script instead of guessing its hash.
    implementation("org.mozilla:rhino:1.9.2")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("net.jthink:jaudiotagger:3.0.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("com.vaadin.external.google:android-json:0.0.20131108.vaadin1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    // WorkManager Worker / scheduler integration tests are added in Phase 4 PR #76.
    androidTestImplementation("androidx.work:work-testing:$workManagerVersion")
}
