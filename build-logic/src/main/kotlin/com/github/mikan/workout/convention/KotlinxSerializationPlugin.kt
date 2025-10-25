package com.github.mikan.workout.convention

import com.github.mikan.workout.buildlogic.configureKotlinxSerialization
import org.gradle.api.Plugin
import org.gradle.api.Project

@Suppress("unused")
class KotlinxSerializationPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            configureKotlinxSerialization()
        }
    }
}
