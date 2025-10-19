package com.github.mikan.workout.dsl

import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.CommonExtension
import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Project
import org.gradle.kotlin.dsl.DependencyHandlerScope
import org.gradle.kotlin.dsl.getByType

fun DependencyHandlerScope.androidTestImplementation(artifact: Any) {
    add("androidTestImplementation", artifact)
}

fun Project.androidLibrary(actions: LibraryExtension.() -> Unit) {
    androidLibrary.actions()
}

fun Project.android(action: CommonExtension<*, *, *, *, *, *>.() -> Unit) {
    runCatching { androidLibrary }
        .recoverCatching { androidApplication }
        .onFailure { println("Could not find Library or Application extension from this project") }
        .getOrThrow()
        .action()
}

private val Project.androidApplication: ApplicationExtension
    get() = extensions.getByType<ApplicationExtension>()

private val Project.androidLibrary: LibraryExtension
    get() = extensions.getByType<LibraryExtension>()

internal fun Project.androidApplication(actions: ApplicationExtension.() -> Unit) {
    androidApplication.actions()
}
