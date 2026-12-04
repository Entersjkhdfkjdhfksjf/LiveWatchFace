plugins {
    id("com.android.application")
}

// Watch Face Format bundle: resource-only, no Kotlin and no code.
android {
    namespace = "com.watchsky"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.watchsky"
        minSdk = 36                      // WFF 4 minimum; confirm the WFF 5 value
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
