plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "app.schwa.voice"
    compileSdk = 36

    defaultConfig {
        // Can still be renamed until the first Play Store upload, never after it.
        applicationId = "app.schwa.voice"
        minSdk = 28
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        ndk { abiFilters += "arm64-v8a" }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        // The Kotlin API only needs the JNI library; the C and C++ wrappers are dead weight.
        jniLibs.excludes += setOf("**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so")
    }

    androidResources {
        noCompress += "onnx"
        // Lists the app's languages in Android's own settings (Android 13 and later).
        generateLocaleConfig = true
        localeFilters += listOf(
            "cs", "da", "de", "et", "en", "es", "fr", "hr", "it", "lv", "lt", "hu", "mt",
            "nl", "pl", "pt", "ro", "sk", "sl", "fi", "sv", "tr", "el", "bg", "ru", "uk",
        )
    }

    // Ship every language to everyone: they are tiny, and people can switch inside the app.
    bundle { language { enableSplit = false } }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(files("libs/sherpa-onnx-2.0.4.aar"))
    implementation(platform("androidx.compose:compose-bom:2026.02.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    testImplementation("junit:junit:4.13.2")
}
