import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// The Guardian key is read from local.properties (guardian.apiKey=...) or the
// GUARDIAN_API_KEY environment variable. Without it the app searches GDELT only.
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val guardianKey: String = localProps.getProperty("guardian.apiKey")
    ?: System.getenv("GUARDIAN_API_KEY")
    ?: ""

android {
    namespace = "com.focusednews.app"
    compileSdk {
        // Compose 1.13 / Material3 1.5 need API 37.1 or later to compile against.
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.focusednews.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField("String", "GUARDIAN_API_KEY", "\"${guardianKey.replace("\"", "")}\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
}

dependencies {
    implementation(project(":core"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    debugImplementation(libs.compose.ui.tooling)
}
