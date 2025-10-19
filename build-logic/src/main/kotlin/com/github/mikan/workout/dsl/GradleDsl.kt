package com.github.mikan.workout.dsl

import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.plugins.PluginManager
import org.gradle.api.provider.Provider
import org.gradle.kotlin.dsl.DependencyHandlerScope
import org.gradle.kotlin.dsl.getByType
import org.gradle.plugin.use.PluginDependency

val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>()
        .named("libs")

fun VersionCatalog.version(name: String) = findVersion(name).get().requiredVersion

fun VersionCatalog.library(name: String) = findLibrary(name).get()

fun VersionCatalog.plugin(name: String) = findPlugin(name).get()

fun DependencyHandlerScope.implementation(artifact: Any) {
    add("implementation", artifact)
}

fun DependencyHandlerScope.debugImplementation(artifact: Any) {
    add("debugImplementation", artifact)
}

fun DependencyHandlerScope.testImplementation(artifact: Any) {
    add("testImplementation", artifact)
}

fun DependencyHandlerScope.ksp(artifact: Any) {
    add("ksp", artifact)
}


fun Project.plugins(action: PluginManager.() -> Unit) {
    pluginManager.action()
}

fun PluginManager.alias(plugin: Provider<PluginDependency>) {
    apply(plugin.get().pluginId)
}
