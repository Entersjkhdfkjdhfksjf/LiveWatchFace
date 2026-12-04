plugins {
    id("com.android.application")
}

// Watch Face Format bundles are resource-only: no Kotlin, no code.
android {
    namespace = "com.aarav.spiralis"   // change to your own package
    compileSdk = 36

    signingConfigs {
        create("release") {
            // Set by the workflow from the RELEASE_* secrets; absent locally, so debug is used
            System.getenv("RELEASE_KEYSTORE_FILE")?.let { path ->
                storeFile = file(path)
                storePassword = System.getenv("RELEASE_STORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (System.getenv("RELEASE_KEYSTORE_FILE") != null)
                signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }

    defaultConfig {
        applicationId = "com.aarav.spiralis"
        minSdk = 33                      // WFF 1 minimum (Wear OS 4)
        targetSdk = 36
        versionCode = 4
        versionName = "2.3"
    }
}
