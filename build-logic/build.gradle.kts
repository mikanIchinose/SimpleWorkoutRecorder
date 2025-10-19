plugins {
    `kotlin-dsl`
}

group = "com.github.mikan.workout"

dependencies {
    implementation(libs.bundles.plugins)
}

gradlePlugin {
    plugins {
        register("androidApplication") {
            id = "workout.convention.android.application"
            implementationClass = "com.github.mikan.workout.convention.AndroidApplicationPlugin"
        }
        register("androidLibrary") {
            id = "workout.convention.android.library"
            implementationClass = "com.github.mikan.workout.convention.AndroidLibraryPlugin"
        }
    }
}
