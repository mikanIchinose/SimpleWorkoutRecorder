package com.github.mikan.workout.home.domain

import com.github.mikan.workout.domain.TrainingRepository
import javax.inject.Inject

class ClearTodayTrainingMenuUseCase @Inject constructor(
    private val repository: TrainingRepository
) {
    suspend operator fun invoke() {
        repository.clearTodayTrainingMenu()
    }
}