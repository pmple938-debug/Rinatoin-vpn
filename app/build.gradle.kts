plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.rination.vpn"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.rination.vpn"
        minSdk = 23
        targetSdk = 35
        versionCode = 2
        versionName = "1.1"
        // Нативные библиотеки ByeByeDPI (v1.8.3) лежат в src/main/jniLibs только для arm64-v8a.
        ndk { abiFilters += "arm64-v8a" }
    }

    signingConfigs {
        create("rination") {
            storeFile = file("rination.jks")
            storePassword = "rination123"
            keyAlias = "rination"
            keyPassword = "rination123"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("rination")
        }
        debug {
            signingConfig = signingConfigs.getByName("rination")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        jniLibs { useLegacyPackaging = true }
    }
}

kotlin {
    jvmToolchain(17)
}
