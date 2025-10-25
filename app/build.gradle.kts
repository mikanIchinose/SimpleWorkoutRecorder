plugins {
    id("workout.convention.android.application")
    id("workout.convention.kotlinx.serialization")
}

android {
    namespace = "com.github.mikan.workout"

    defaultConfig {
        applicationId = "com.github.mikan.workout"
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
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
}

dependencies {
    implementation(libs.androidxCoreKtx)
    implementation(libs.androidxLifecycleRuntimeKtx)
    implementation(libs.androidxActivityCompose)
    implementation(libs.kotlinxDatetime)
}
