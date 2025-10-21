package com.github.mikan.workout.domain

import com.github.mikan.workout.data.sampleTrainingMenuItems
import kotlinx.datetime.LocalDateTime
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalUuidApi::class)
data class TrainingRecord(
    val id: Uuid,
    val training: TrainingMenuItem,
    val isSuccess: Boolean,
    val createdAt: LocalDateTime,
)

@OptIn(ExperimentalUuidApi::class)
internal val sampleTrainingRecords = buildList {
    sampleTrainingMenuItems.forEach { item ->
        add(
            TrainingRecord(
                id = Uuid.random(),
                training = item,
                isSuccess = true,
                createdAt = LocalDateTime(2025, 1, 1, 0, 0, 0),
            )
        )

    }
    sampleTrainingMenuItems.forEach { item ->
        add(
            TrainingRecord(
                id = Uuid.random(),
                training = item,
                isSuccess = false,
                createdAt = LocalDateTime(2025, 1, 2, 0, 0, 0),
            )
        )

    }
}