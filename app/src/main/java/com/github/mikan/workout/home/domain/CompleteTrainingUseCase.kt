package com.github.mikan.workout.home.domain

import com.github.mikan.workout.domain.TrainingMenuItem
import com.github.mikan.workout.domain.TrainingRepository
import javax.inject.Inject

class CompleteTrainingUseCase @Inject constructor(
    private val repository: TrainingRepository,
) {
    suspend operator fun invoke(item: TrainingMenuItem) {
        repository.completeTraining(item)
    }
}