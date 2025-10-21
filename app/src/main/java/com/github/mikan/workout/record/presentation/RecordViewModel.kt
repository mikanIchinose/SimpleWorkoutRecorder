package com.github.mikan.workout.record.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.mikan.workout.domain.TrainingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class RecordViewModel @Inject constructor(
    repository: TrainingRepository,
) : ViewModel() {
    val uiState: StateFlow<RecordUiState> = repository.recordFlow
        .map { records ->
            RecordUiState.Success(records.groupBy { it.createdAt.date })
        }
        .catch<RecordUiState> {
            RecordUiState.Error(it.message ?: "unknown error")
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = RecordUiState.Loading
        )
}