package com.github.mikan.workout.domain

import kotlinx.serialization.Serializable
import kotlin.uuid.ExperimentalUuidApi

@OptIn(ExperimentalUuidApi::class)
@Serializable
data class TrainingMenuItem(
    val training: Training,
    val sets: Int,
    val reps: Int,
    val interval: Int,
    val weight: Float?,
)