plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.kptv.launcher"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.kptv.launcher"
        // minSdk 19 + targetSdk 28 (Android 9 Pie) ensures 100% installation & runtime support on Iconic TV & Cloud TV OS firmware
        minSdk = 19
        targetSdk = 28
        versionCode = 10
        versionName = "3.0.0"
    }

    signingConfigs {
        getByName("debug") {
            enableV1Signing = true
            enableV2Signing = true
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    kotlinOptions {
        jvmTarget = "1.8"
    }

    buildFeatures {
        viewBinding = false
    }
}

dependencies {
    // Pure Android framework SDK + Kotlin stdlib -> compiles into a single ultra-fast classes.dex (~1.4 MB APK)
}
