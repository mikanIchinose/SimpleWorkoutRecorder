package com.github.mikan.workout.domain

import com.github.mikan.workout.data.PersistentListSerializer
import kotlinx.collections.immutable.PersistentList
import kotlinx.serialization.Serializable

@Serializable
data class TodayTrainingMenu(
    @Serializable(with = PersistentListSerializer::class)
    val items: PersistentList<TrainingMenuItem>,
)
