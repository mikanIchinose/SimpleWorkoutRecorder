package com.github.mikan.workout.buildlogic

import com.github.mikan.workout.dsl.library
import com.github.mikan.workout.dsl.libs
import com.github.mikan.workout.dsl.testImplementation
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

fun Project.configureUnitTest() {
    dependencies {
        testImplementation(libs.library("junit"))
    }
}
