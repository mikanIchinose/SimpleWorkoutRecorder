package com.github.mikan.workout.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.cash.molecule.RecompositionMode
import app.cash.molecule.moleculeFlow
import com.github.mikan.workout.recorder.ExerciseId
import com.github.mikan.workout.recorder.ExerciseSummary
import com.github.mikan.workout.recorder.Muscle
import com.github.mikan.workout.recorder.SyncStatus
import com.github.mikan.workout.recorder.WorkoutRecorder
import com.github.mikan.workout.recorder.WorkoutSet
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeState(
  /** 読み込むまでチップを出さない */
  val sync: SyncStatus? = null,
  val todaySetCount: Int = 0,
  /** null ならボトムシートを閉じている */
  val muscle: Muscle? = null,
  val exercises: List<ExerciseSummary> = emptyList(),
)

@Composable
internal fun homePresenter(
  muscle: Flow<Muscle?>,
  sync: Flow<SyncStatus>,
  todaySets: Flow<List<WorkoutSet>>,
  exercisesOf: (Muscle) -> Flow<List<ExerciseSummary>>,
): HomeState {
  val selected by muscle.collectAsState(null)
  val status by sync.collectAsState(null)
  val sets by todaySets.collectAsState(emptyList())
  // key がないと、筋肉を変えた直後に前の筋肉の種目が一瞬映る
  val exercises = key(selected) {
    remember { selected?.let(exercisesOf) ?: flowOf(emptyList()) }.collectAsState(emptyList()).value
  }
  return HomeState(status, sets.size, selected, exercises)
}

/** チップは設定を開くだけ。文言だけがここで決まる */
internal fun SyncStatus.chipLabel(): String {
  val pending = if (pendingCount > 0) "未反映 ${pendingCount}件" else ""
  return when {
    needsLogin -> "要ログイン $pending".trim()
    failed -> "反映エラー $pending".trim()
    pendingCount > 0 -> pending
    else -> "シート反映済み"
  }
}

class HomeViewModel(private val recorder: WorkoutRecorder) : ViewModel() {
  private val muscle = MutableStateFlow<Muscle?>(null)

  val state =
    moleculeFlow(RecompositionMode.Immediate) {
      homePresenter(muscle, recorder.syncStatus, remember { recorder.todaySets() }, recorder::exercises)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

  fun select(value: Muscle?) {
    muscle.value = value
  }

  fun delete(id: ExerciseId) {
    viewModelScope.launch { recorder.deleteExercise(id) }
  }
}
