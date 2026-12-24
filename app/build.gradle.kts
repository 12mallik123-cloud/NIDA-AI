plugins {
    id("com.android.application")
}

android {
    namespace = "com.nida.ai"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.nida.ai"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "0.2.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
