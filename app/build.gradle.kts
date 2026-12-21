plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.epm.inviterextractor"
    compileSdk = 35

    defaultConfig {
        // Fresh package ID prevents conflicts with any earlier test build.
        applicationId = "com.epm.inviterextractor.v2"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "2.1"
        // Do not restrict the APK to one CPU ABI. Package every ABI supplied
        // by the native ML Kit dependency and let Android select the right one.
    }

    packaging {
        jniLibs {
            // Use extraction-compatible native library packaging for broader
            // compatibility with Android package installers and OEM builds.
            useLegacyPackaging = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-ktx:1.10.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")
}
