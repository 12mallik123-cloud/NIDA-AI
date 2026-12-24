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
        versionCode = 6
        versionName = "0.4.0"

        ndk {
            abiFilters += setOf("arm64-v8a", "armeabi-v7a")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

dependencies {
    implementation("com.alphacephei:vosk-android:0.3.75@aar")
    implementation("net.java.dev.jna:jna:5.18.1@aar")
}
