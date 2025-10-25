package com.github.mikan.workout.buildlogic

import com.github.mikan.workout.dsl.implementation
import com.github.mikan.workout.dsl.library
import com.github.mikan.workout.dsl.libs
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

fun Project.configureDataStore() {
    dependencies {
        implementation(libs.library("androidxDataStore"))
    }
}
