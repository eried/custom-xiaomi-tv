import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "no.ried.riedtv"
    compileSdk = 35
    defaultConfig {
        applicationId = "no.ried.riedtv"
        minSdk = 28
        // Suggestion Machine keys from the git-ignored secrets.properties (empty when the file is missing).
        val secrets = Properties().apply { rootProject.file("secrets.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }
        // Escaped for the generated Java string (a stray quote or backslash in the file must not break the build).
        fun javaString(v: String) = "\"" + v.trim().replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        buildConfigField("String", "OMDB_KEY", javaString(secrets.getProperty("omdb.key", "")))
        buildConfigField("String", "TMDB_KEY", javaString(secrets.getProperty("tmdb.key", "")))
        targetSdk = 35
        versionCode = 1
        versionName = "0.1"
    }
    buildTypes {
        release { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("debug") }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.tv.material)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.service)
    implementation(libs.okhttp)
    implementation(libs.dadb) // RIEDTV's own debug connection to the box, for HDMI input switching
    implementation(libs.zxing.core) // QR code for the phone key page
    implementation(libs.coil.compose)
    implementation(libs.datastore.preferences)
    implementation(libs.serialization.json)
    implementation(libs.coroutines.android)
    debugImplementation(libs.compose.ui.tooling)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
}
