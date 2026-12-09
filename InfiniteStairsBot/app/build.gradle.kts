plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.kinghyunwoo.infinitestairs"
    compileSdk = 35
    defaultConfig {
        // Separate install ID avoids conflicts with earlier test builds signed by a different CI key.
        applicationId = "com.kinghyunwoo.infinitestairs.v2"
        minSdk = 26
        targetSdk = 34
        versionCode = 2
        versionName = "1.0.1"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
}
