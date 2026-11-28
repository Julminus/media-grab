plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

kotlin { jvmToolchain(17) }

android {
    namespace = "dev.julminus.mediagrab"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.julminus.mediagrab"
        // shortcut: MediaStore RELATIVE_PATH needs Android 10+; add a legacy storage path if older phones matter
        minSdk = 29
        targetSdk = 34
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toInt() ?: 1
        versionName = "1.0.$versionCode"
        // shortcut: arm64 only keeps the APK small (python+ffmpeg per ABI); pass -Pabi=x86_64 for an emulator build
        ndk { abiFilters += (project.findProperty("abi") as String? ?: "arm64-v8a") }
    }

    signingConfigs {
        create("release") {
            // CI writes this file from the KEYSTORE_B64 secret
            storeFile = file("release.p12")
            storeType = "pkcs12"
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = "mediagrab"
            keyPassword = System.getenv("KEYSTORE_PASSWORD")
        }
    }

    buildTypes {
        release { signingConfig = signingConfigs.getByName("release") }
    }

    // the library runs python/ffmpeg binaries out of the extracted native lib dir
    packaging { jniLibs { useLegacyPackaging = true } }
}

dependencies {
    implementation("io.github.junkfood02.youtubedl-android:library:0.18.1")
    implementation("io.github.junkfood02.youtubedl-android:ffmpeg:0.18.1")
    testImplementation("junit:junit:4.13.2")
}
