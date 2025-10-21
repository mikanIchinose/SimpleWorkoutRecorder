package com.github.mikan.workout.buildlogic

import com.github.mikan.workout.dsl.implementation
import com.github.mikan.workout.dsl.library
import com.github.mikan.workout.dsl.libs
import com.github.mikan.workout.dsl.plugins
import com.google.protobuf.gradle.ProtobufExtension
import com.google.protobuf.gradle.id
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

fun Project.configureDataStore() {
    plugins {
        apply("com.google.protobuf")
    }

    dependencies {
        implementation(libs.library("androidxDataStore"))
        implementation(libs.library("protobufJavaLite"))
    }

    configure<ProtobufExtension> {
        protoc {
            artifact = "com.google.protobuf:protoc:4.33.0"
        }
        generateProtoTasks {
            all().forEach { task ->
                task.builtins {
                    id("java") {
                        option("lite")
                    }
                }
            }
        }
    }
}
