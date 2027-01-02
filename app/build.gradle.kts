plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.spotters112.display"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.spotters112.display"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "2.0.0"

        buildConfigField("String", "IPIXEL_MAC", "\"C3:F3:AC:D2:F5:EE\"")
        buildConfigField("String", "IPIXEL_SERVICE_UUID", "\"000000fa-0000-1000-8000-00805f9b34fb\"")
        buildConfigField("String", "IPIXEL_WRITE_UUID", "\"0000fa02-0000-1000-8000-00805f9b34fb\"")
        buildConfigField("String", "IPIXEL_NOTIFY_UUID", "\"0000fa03-0000-1000-8000-00805f9b34fb\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
}
