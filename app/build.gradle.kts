plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "org.lumos.torch"
    compileSdk = 34

    defaultConfig {
        applicationId = "org.lumos.torch"
        minSdk = 23          // Android 6.0+: first version with setTorchMode(); covers nearly every active phone
        targetSdk = 34
        versionCode = 3
        versionName = "1.2"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Personal use: sign with the local debug key so assembleRelease just works.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    // No signing-metadata blob for Google to read.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

// Intentionally no dependencies: framework APIs only (Kotlin stdlib is added by the plugin).
