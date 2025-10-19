package com.github.mikan.workout.buildlogic

import com.github.mikan.workout.dsl.android
import com.github.mikan.workout.dsl.androidTestImplementation
import com.github.mikan.workout.dsl.library
import com.github.mikan.workout.dsl.libs
import com.github.mikan.workout.dsl.testImplementation
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

fun Project.configureInstrumentationTest() {
    android {
        defaultConfig {
            testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
    }
    dependencies {
        testImplementation(libs.library("junit"))
        androidTestImplementation(libs.library("androidxJunit"))
        androidTestImplementation(libs.library("androidxEspressoCore"))
        androidTestImplementation(platform(libs.library("androidxComposeBom")))
        androidTestImplementation(libs.library("androidxComposeUiTestJunit4"))
    }
}
