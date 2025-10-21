package com.github.mikan.workout.domain

data class Training(
    val name: String,
    val type: TrainingType,
)

enum class TrainingType {
    Compound,
    Isolation,
}