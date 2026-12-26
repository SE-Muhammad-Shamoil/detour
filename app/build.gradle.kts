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
        versionCode = 3
        versionName = "0.1.2"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
