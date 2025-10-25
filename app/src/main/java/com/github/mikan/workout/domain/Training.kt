package com.github.mikan.workout.domain

import kotlinx.serialization.Serializable

@Serializable
data class Training(
    val name: String,
    val type: TrainingType,
)

enum class TrainingType {
    Compound,
    Isolation,
}