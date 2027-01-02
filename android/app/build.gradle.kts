import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.formeofficial.ciunas"
    compileSdk = 36

    defaultConfig {
        // Can never change once the app is on the Play Store.
        applicationId = "com.formeofficial.ciunas"
        minSdk = 26
        targetSdk = 36
        // Google Play needs a higher number every time. The release workflow sets it.
        versionCode = System.getenv("VERSION_CODE")?.toInt() ?: 1
        versionName = "1.0"
    }

    signingConfigs {
        getByName("debug") {
            // For test builds only. Not secret, and not used for the Play Store.
            storeFile = rootProject.file("test-signing.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        // The real key, which only the release workflow has.
        System.getenv("UPLOAD_KEYSTORE")?.let { path ->
            create("upload") {
                storeFile = file(path)
                storePassword = System.getenv("UPLOAD_KEYSTORE_PASSWORD")
                keyAlias = "upload"
                keyPassword = System.getenv("UPLOAD_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // A separate app from the Play Store one.
            applicationIdSuffix = ".test"
        }
        release {
            // Without the real key it is signed for testing, which Google Play refuses.
            signingConfig = signingConfigs.findByName("upload") ?: signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // The stamp list, discount codes, fonts and schedule video, shared with the iPhone app.
    sourceSets["main"].assets.srcDir("../../Ciunas/Resources")

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        abortOnError = true
        // Newer library versions are taken on purpose, not because lint says so.
        disable += setOf("GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable")
    }
}

kotlin {
    compilerOptions { jvmTarget = JvmTarget.JVM_17 }
}

// Google's own toolkit, and its payment library for emergency unblocks (see the manifest
// for what is switched off in it). No network, analytics or crash reporting libraries.
dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.06.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("com.android.billingclient:billing:9.2.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
