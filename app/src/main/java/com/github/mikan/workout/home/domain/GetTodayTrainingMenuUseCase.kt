package com.github.mikan.workout.home.domain

import com.github.mikan.workout.domain.TodayTrainingMenu
import com.github.mikan.workout.domain.TrainingRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetTodayTrainingMenuUseCase @Inject constructor(
    private val repository: TrainingRepository,
) {
    operator fun invoke(): Flow<TodayTrainingMenu> = repository.todayMenuFlow
}

