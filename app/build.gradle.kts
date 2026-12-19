import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Release builds from GitHub Actions pass the version (taken from the tag, e.g. v1.2.0)
// and the signing key through environment variables. Local builds keep the defaults
// below and the usual debug key.
val zafiroVersionName: String = System.getenv("ZAFIRO_VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "1.1.0"
val zafiroVersionCode: Int = System.getenv("ZAFIRO_VERSION_CODE")?.toIntOrNull() ?: 10100
val zafiroKeystore: String? = System.getenv("ZAFIRO_KEYSTORE_PATH")?.takeIf { file(it).exists() }

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.dremarc.grokbot"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.dremarc.grokbot"
        minSdk = 26
        targetSdk = 35
        versionCode = zafiroVersionCode
        versionName = zafiroVersionName
    }

    signingConfigs {
        // Same key for every published APK, so a new version installs over the old one.
        if (zafiroKeystore != null) {
            create("zafiro") {
                storeFile = file(zafiroKeystore)
                storePassword = System.getenv("ZAFIRO_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ZAFIRO_KEY_ALIAS")
                keyPassword = System.getenv("ZAFIRO_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            isShrinkResources = false
            // The published APK is a debug build: sign it with Zafiro's own key when available.
            if (zafiroKeystore != null) signingConfig = signingConfigs.getByName("zafiro")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        // BuildConfig.VERSION_NAME is compared with the latest GitHub release.
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.security.crypto)
    implementation(libs.androidx.exifinterface)

    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
