plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.taskbartouch.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.taskbartouch.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 23
        versionName = "0.4.2-r10.2-hf1"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildTypes {
        getByName("release") { isMinifyEnabled = false }
    }
}
