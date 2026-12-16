plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// `gradle -PdsfEmulator :app:assembleDebug` makes an x86_64 build for the Android emulator on the PC
// (the phone build is arm64 only, and Gecko barely starts under the emulator's ARM translation).
val forEmulator = providers.gradleProperty("dsfEmulator").isPresent

android {
    namespace = "io.github.nike442.despotifuck"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2 // GeckoView 161 compiles against Android 37.2
        }
    }

    defaultConfig {
        // GeckoView is pulled in for 64-bit ARM only (Niko's phone); `-PdsfEmulator` builds for the PC's emulator
        ndk { abiFilters += if (forEmulator) "x86_64" else "arm64-v8a" }
        applicationId = "io.github.nike442.despotifuck"
        minSdk = 26
        targetSdk = 36
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = System.getenv("DSF_VERSION_NAME") ?: "0.0.0-dev"
    }

    signingConfigs {
        getByName("debug") {
            storeFile = rootProject.file("signing/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests.all {
            it.testLogging {
                events("passed", "failed", "skipped")
                exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
            }
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(if (forEmulator) libs.gecko.emulator else libs.geckoview)
    implementation(libs.haze)
    implementation(libs.haze.blur)
    implementation(libs.palette.ktx)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    testImplementation(libs.kotlinx.coroutines.test)
}
