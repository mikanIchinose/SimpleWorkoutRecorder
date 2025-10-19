package com.github.mikan.workout.buildlogic

import com.github.mikan.workout.dsl.alias
import com.github.mikan.workout.dsl.android
import com.github.mikan.workout.dsl.libs
import com.github.mikan.workout.dsl.plugin
import com.github.mikan.workout.dsl.plugins
import com.github.mikan.workout.dsl.version
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension

fun Project.configureAndroid() {
    plugins {
        alias(libs.plugin("kotlinAndroid"))
    }

    configure<KotlinAndroidProjectExtension> {
        jvmToolchain(21)
        compilerOptions {
            // Treat all Kotlin warning as errors
            allWarningsAsErrors.set(properties["warningsAsErrors"] as? Boolean ?: false)
        }
    }

    android {
        compileSdk {
            version = release(libs.version("compileSdk").toInt())
        }

        defaultConfig {
            minSdk = libs.version("minSdk").toInt()
        }

        compileOptions {
            sourceCompatibility = JavaVersion.VERSION_21
            targetCompatibility = JavaVersion.VERSION_21
        }
    }
}
