package com.github.mikan.workout.domain

import kotlinx.coroutines.flow.Flow

interface TrainingRepository {
    val recordFlow: Flow<List<TrainingRecord>>
    val todayMenuFlow: Flow<TodayTrainingMenu>
    suspend fun completeTraining(item: TrainingMenuItem)
    suspend fun clearTodayTrainingMenu()
}