package com.github.mikan.workout.buildlogic

import com.github.mikan.workout.dsl.alias
import com.github.mikan.workout.dsl.implementation
import com.github.mikan.workout.dsl.ksp
import com.github.mikan.workout.dsl.library
import com.github.mikan.workout.dsl.libs
import com.github.mikan.workout.dsl.plugin
import com.github.mikan.workout.dsl.plugins
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

fun Project.configureDaggerHilt() {
    plugins {
        alias(libs.plugin("ksp"))
    }

    dependencies {
        implementation(libs.library("hiltAndroid"))
        ksp(libs.library("hiltCompiler"))
    }
}
