plugins {
    id("com.android.application")
}

android {
    namespace = "app.detour"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.detour"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
