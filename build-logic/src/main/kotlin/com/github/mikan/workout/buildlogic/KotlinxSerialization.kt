package com.github.mikan.workout.buildlogic

import com.github.mikan.workout.dsl.implementation
import com.github.mikan.workout.dsl.library
import com.github.mikan.workout.dsl.libs
import com.github.mikan.workout.dsl.plugins
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

fun Project.configureKotlinxSerialization() {
    plugins {
        apply("org.jetbrains.kotlin.plugin.serialization")
    }

    dependencies {
        implementation(libs.library("kotlinxSerializationJson"))
    }
}
