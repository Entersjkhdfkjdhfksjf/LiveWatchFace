plugins {
    id("com.android.application")
}

// Watch Face Format bundles are resource-only: no Kotlin, no code.
android {
    namespace = "com.example.spiralis"   // change to your own package
    compileSdk = 36

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")  // sideloadable without a keystore
        }
    }

    defaultConfig {
        applicationId = "com.example.spiralis"
        minSdk = 36                      // WFF 4 minimum; confirm the WFF 5 value
        targetSdk = 36
        versionCode = 1
        versionName = "2.0"
    }
}
