plugins {
    id("com.android.application")
}

// Watch Face Format bundle: resource-only, no Kotlin and no code.
android {
    namespace = "com.aarav.watchsky"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.aarav.watchsky"
        minSdk = 33                      // WFF 1 minimum (Wear OS 4)
        targetSdk = 36
        versionCode = 20
        versionName = "2.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")  // sideloadable without a keystore
        }
    }
}
