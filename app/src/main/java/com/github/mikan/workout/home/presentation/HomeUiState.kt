package com.github.mikan.workout.home.presentation

import com.github.mikan.workout.domain.TodayTrainingMenu
import com.github.mikan.workout.domain.TrainingMenuItem

sealed interface HomeUiAction

sealed interface HomeUiState {
    val month: Int
    val day: Int

    data class Loading(
        override val month: Int,
        override val day: Int,
    ) : HomeUiState

    data class Success(
        override val month: Int,
        override val day: Int,
        val menu: TodayTrainingMenu,
    ) : HomeUiState {
        sealed interface UiAction : HomeUiAction {
            data class SuccessTraining(val item: TrainingMenuItem) : UiAction
            data class FailTraining(val item: TrainingMenuItem) : UiAction
            data class CompleteTraining(val item: TrainingMenuItem) : UiAction
        }
    }

    data class Error(
        override val month: Int,
        override val day: Int,
    ) : HomeUiState

    data class Finish(
        override val month: Int,
        override val day: Int,
    ) : HomeUiState {
        sealed interface UiAction : HomeUiAction {
            object Reset : UiAction
        }
    }
}
