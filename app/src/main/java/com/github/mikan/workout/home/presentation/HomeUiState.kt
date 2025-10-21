package com.github.mikan.workout.home.presentation

import com.github.mikan.workout.domain.TodayTrainingMenu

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
    ) : HomeUiState

    data class Error(
        override val month: Int,
        override val day: Int,
    ) : HomeUiState

    data class Finish(
        override val month: Int,
        override val day: Int,
    ) : HomeUiState
}
