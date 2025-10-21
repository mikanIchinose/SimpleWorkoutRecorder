package com.github.mikan.workout.domain

import kotlin.uuid.ExperimentalUuidApi

@OptIn(ExperimentalUuidApi::class)
data class TrainingMenuItem(
    val training: Training,
    val sets: Int,
    val reps: Int,
    val interval: Int,
    val weight: Float?,
    val successCount: Int,
)