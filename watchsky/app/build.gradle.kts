plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.watchsky"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.watchsky"
        minSdk = 30            // Wear OS 3+; Galaxy Watch 7 ships Wear OS 5
        targetSdk = 35
        versionCode = 14
        versionName = "1.4"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")  // sideloadable without a keystore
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
    implementation("androidx.wear.watchface:watchface:1.2.0")
    implementation("androidx.wear.watchface:watchface-complications-data:1.2.0")
    implementation("androidx.wear.watchface:watchface-complications-rendering:1.2.0")
    implementation("androidx.wear.watchface:watchface-editor:1.2.0")
    implementation("androidx.wear.watchface:watchface-complications-data-source:1.2.0")
    implementation("androidx.core:core-ktx:1.13.1")
}
