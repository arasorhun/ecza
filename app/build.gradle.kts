plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.eczadolabi"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.eczadolabi"
        minSdk = 26
        targetSdk = 35
        versionCode = 24
        versionName = "0.9.1.1"
    }
    // Sabit test anahtarı: yeni APK, veriler silinmeden eskisinin üzerine kurulur.
    // Yayın için KULLANILMAZ.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

// APK adı: EczaDolabim-<sürüm>-debug.apk
base { archivesName.set("EczaDolabim-${android.defaultConfig.versionName}") }

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.datastore)
    implementation(libs.nearby)
    implementation(libs.zxing.embedded)
    implementation(libs.zxing.core)
    implementation(libs.compose.icons)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.mlkit.text)
    implementation(libs.mlkit.barcode)
    implementation(libs.mlkit.segment)
    testImplementation(libs.junit)
}
