package com.github.mikan.workout.buildlogic

import com.github.mikan.workout.dsl.alias
import com.github.mikan.workout.dsl.debugImplementation
import com.github.mikan.workout.dsl.implementation
import com.github.mikan.workout.dsl.library
import com.github.mikan.workout.dsl.libs
import com.github.mikan.workout.dsl.plugin
import com.github.mikan.workout.dsl.plugins
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

fun Project.configureCompose() {
    plugins {
        alias(libs.plugin("kotlinCompose"))
    }

    dependencies {
        implementation(platform(libs.library("androidxComposeBom")))
        implementation(libs.library("androidxComposeUi"))
        implementation(libs.library("androidxComposeUiGraphics"))
        implementation(libs.library("androidxComposeUiToolingPreview"))
        implementation(libs.library("androidxHiltLifecycleViewmodelCompose"))
        implementation(libs.library("androidxComposeMaterial3"))
        debugImplementation(libs.library("androidxComposeUiTooling"))
        debugImplementation(libs.library("androidxComposeUiTestManifest"))
    }
}
