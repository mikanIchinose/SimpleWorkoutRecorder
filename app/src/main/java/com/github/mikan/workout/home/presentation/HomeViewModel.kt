package com.github.mikan.workout.home.presentation

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.mikan.workout.home.domain.ClearTodayTrainingMenuUseCase
import com.github.mikan.workout.home.domain.CompleteTrainingUseCase
import com.github.mikan.workout.home.domain.GetTodayTrainingMenuUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import javax.inject.Inject
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@HiltViewModel
class HomeViewModel @Inject constructor(
    getTodayTrainingMenuUseCase: GetTodayTrainingMenuUseCase,
    private val completeTrainingUseCase: CompleteTrainingUseCase,
    private val clearTodayTrainingMenuUseCase: ClearTodayTrainingMenuUseCase,
) : ViewModel() {
    @OptIn(ExperimentalTime::class)
    private val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
    val uiState: StateFlow<HomeUiState> = getTodayTrainingMenuUseCase()
        .map { menu ->
            if (menu.items.isEmpty()) {
                HomeUiState.Finish(
                    month = today.month.number,
                    day = today.day,
                )
            } else {
                HomeUiState.Success(
                    month = today.month.number,
                    day = today.day,
                    menu = menu,
                )
            }
        }
        .catch {
            emit(
                HomeUiState.Error(
                    month = today.month.number,
                    day = today.day,
                )
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = HomeUiState.Loading(
                month = today.month.number,
                day = today.day,
            ),
        )

    fun onUiAction(action: HomeUiAction) {
        Log.d("HomeViewModel", "onUiAction: $action")
        when (action) {
            HomeUiState.Finish.UiAction.Reset -> {
                viewModelScope.launch {
                    clearTodayTrainingMenuUseCase()
                }
            }

            is HomeUiState.Success.UiAction.CompleteTraining -> {
                viewModelScope.launch {
                    completeTrainingUseCase(action.item)
                }
            }

            is HomeUiState.Success.UiAction.FailTraining -> {}
            is HomeUiState.Success.UiAction.SuccessTraining -> {}
        }
    }
}
