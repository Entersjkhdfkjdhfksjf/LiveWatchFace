plugins {
    id("com.android.application")
}

// Watch Face Format bundles are resource-only: no Kotlin, no code.
android {
    namespace = "com.aarav.spiralis"   // change to your own package
    compileSdk = 36

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")  // sideloadable without a keystore
        }
    }

    defaultConfig {
        applicationId = "com.aarav.spiralis"
        minSdk = 33                      // WFF 1 minimum (Wear OS 4)
        targetSdk = 36
        versionCode = 1
        versionName = "2.0"
    }
}
