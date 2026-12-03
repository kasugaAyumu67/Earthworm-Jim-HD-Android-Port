plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Signing is optional: without these variables the release APK is unsigned.
val keystorePath: String? = System.getenv("EWJ_KEYSTORE")

android {
    namespace = "com.ewj.hd"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ewj.hd"
        minSdk = 29
        targetSdk = 35
        versionCode = (System.getenv("EWJ_VERSION_CODE") ?: "1").toInt()
        versionName = System.getenv("EWJ_VERSION_NAME") ?: "0.1.0"
        // Mali Valhall (G52 and newer) and Immortalis devices. Mali Midgard (T-series)
        // has no Vulkan, so the game cannot run there.
        ndk { abiFilters += "arm64-v8a" }
    }

    signingConfigs {
        create("release") {
            if (keystorePath != null) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("EWJ_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("EWJ_KEY_ALIAS")
                keyPassword = System.getenv("EWJ_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (keystorePath != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    sourceSets["main"].jniLibs.srcDirs("src/main/jniLibs")

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
