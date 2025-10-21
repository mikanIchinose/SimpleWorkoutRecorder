package com.github.mikan.workout.home.presentation

import com.github.mikan.workout.domain.TrainingMenuItem

sealed interface HomeUiAction {
    data class SuccessTraining(val item: TrainingMenuItem) : HomeUiAction
    data class FailTraining(val item: TrainingMenuItem) : HomeUiAction
    data class CompleteTraining(val item: TrainingMenuItem) : HomeUiAction
}