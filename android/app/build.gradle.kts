plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Signing is optional: without these variables the release APK is unsigned.
val keystorePath: String? = System.getenv("EWJ_KEYSTORE")

// SDL3's Java side (org.libsdl.app.SDLActivity) comes from the ReXGlue SDK build: the folder
// that contains org/libsdl/app. The workflow passes it with -Psdl.java.dir=...
val sdlJavaDir: String = providers.gradleProperty("sdl.java.dir").orNull
    ?: throw GradleException("Falta -Psdl.java.dir=<carpeta que contiene org/libsdl/app>")

android {
    namespace = "com.ewj.hd"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ewj.hd"
        // GWP-ASan (Android's sampled heap checker, works on release builds): "always" in the diagnosis
        // build (android-gwpasan.yml, EWJ_GWP_ASAN=1), the platform default otherwise.
        manifestPlaceholders["gwpAsanMode"] = if (System.getenv("EWJ_GWP_ASAN") == "1") "always" else "default"
        minSdk = 29
        targetSdk = 35
        versionCode = (System.getenv("EWJ_VERSION_CODE") ?: "1").toInt()
        versionName = System.getenv("EWJ_VERSION_NAME") ?: "2.0.0"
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
    // Extract the native libraries to the app's lib folder as real files. Inside the APK, the GPU plugin is
    // "base.apk!/lib/..." and the runtime cannot find it there (log 2026-12-07: "GPU plugin 'xenos' not found").
    packaging { jniLibs { useLegacyPackaging = true } }
    sourceSets["main"].java.srcDir(sdlJavaDir)

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
