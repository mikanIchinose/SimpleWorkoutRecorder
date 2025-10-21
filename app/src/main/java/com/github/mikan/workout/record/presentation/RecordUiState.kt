package com.github.mikan.workout.record.presentation

import com.github.mikan.workout.domain.TrainingRecord
import kotlinx.datetime.LocalDate

sealed interface RecordUiState {
    data object Loading : RecordUiState
    data class Success(val records: Map<LocalDate, List<TrainingRecord>>) : RecordUiState
    data class Error(val message: String) : RecordUiState
}
