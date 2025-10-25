package com.github.mikan.workout.convention

import com.github.mikan.workout.buildlogic.configureAndroid
import com.github.mikan.workout.buildlogic.configureCompose
import com.github.mikan.workout.buildlogic.configureDaggerHilt
import com.github.mikan.workout.buildlogic.configureDataStore
import com.github.mikan.workout.buildlogic.configureInstrumentationTest
import com.github.mikan.workout.buildlogic.configureUnitTest
import com.github.mikan.workout.dsl.alias
import com.github.mikan.workout.dsl.implementation
import com.github.mikan.workout.dsl.library
import com.github.mikan.workout.dsl.libs
import com.github.mikan.workout.dsl.plugin
import com.github.mikan.workout.dsl.plugins
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

@Suppress("unused")
class AndroidApplicationPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            plugins {
                alias(libs.plugin("androidApplication"))
                alias(libs.plugin("hiltAndroid"))
            }

            configureAndroid()
            configureCompose()
            configureDaggerHilt()
            configureUnitTest()
            configureInstrumentationTest()
            configureDataStore()

            dependencies {
                implementation(libs.library("kotlinxCollectionsImmutable"))
            }
        }
    }
}
