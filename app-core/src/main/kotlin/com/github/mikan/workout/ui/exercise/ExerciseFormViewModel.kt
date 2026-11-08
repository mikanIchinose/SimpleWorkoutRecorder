package com.github.mikan.workout.ui.exercise

import android.database.SQLException
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.cash.molecule.RecompositionMode
import app.cash.molecule.moleculeFlow
import arrow.core.Either
import com.github.mikan.workout.recorder.ExerciseDraft
import com.github.mikan.workout.recorder.ExerciseForm
import com.github.mikan.workout.recorder.ExerciseId
import com.github.mikan.workout.recorder.LoadType
import com.github.mikan.workout.recorder.Muscle
import com.github.mikan.workout.recorder.NameInUse
import com.github.mikan.workout.recorder.WorkoutRecorder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SubmitStatus { Drafting, Submitting, NameInUse, Failed, Done }

data class ExerciseFormState(
  /** 編集で種目を読み込むまで null */
  val draft: ExerciseDraft? = null,
  val status: SubmitStatus = SubmitStatus.Drafting,
) {
  /** 使えなかった名前のまま送り直しても同じ結果になるので、名前を変えるまで押せない */
  val canSubmit: Boolean
    get() = draft?.toForm() != null && (status == SubmitStatus.Drafting || status == SubmitStatus.Failed)
}

@Composable
internal fun exerciseFormPresenter(draft: Flow<ExerciseDraft?>, status: Flow<SubmitStatus>): ExerciseFormState {
  val current by draft.collectAsState(null)
  val currentStatus by status.collectAsState(SubmitStatus.Drafting)
  return ExerciseFormState(current, currentStatus)
}

/** [id] が null なら追加で、[muscle] を選んだ状態で始める */
class ExerciseFormViewModel(
  private val recorder: WorkoutRecorder,
  private val id: ExerciseId?,
  muscle: Muscle?,
) : ViewModel() {
  private val draft = MutableStateFlow(if (id == null) ExerciseDraft("", setOfNotNull(muscle), emptySet()) else null)
  private val status = MutableStateFlow(SubmitStatus.Drafting)

  val state =
    moleculeFlow(RecompositionMode.Immediate) {
      exerciseFormPresenter(draft, status)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExerciseFormState())

  init {
    if (id != null) {
      viewModelScope.launch {
        val exercise = recorder.exercise(id)
        draft.value = ExerciseDraft(exercise.name, exercise.muscles, exercise.loadTypes.toSet())
      }
    }
  }

  fun changeName(name: String) {
    draft.value = draft.value?.copy(name = name)
    if (status.value == SubmitStatus.NameInUse) status.value = SubmitStatus.Drafting
  }

  fun toggleMuscle(muscle: Muscle) {
    draft.value = draft.value?.run { copy(muscles = muscles.toggled(muscle)) }
  }

  fun toggleLoadType(loadType: LoadType) {
    draft.value = draft.value?.run { copy(loadTypes = loadTypes.toggled(loadType)) }
  }

  fun submit() {
    val form = draft.value?.toForm() ?: return
    if (status.value == SubmitStatus.Submitting || status.value == SubmitStatus.NameInUse) return
    status.value = SubmitStatus.Submitting
    viewModelScope.launch {
      status.value =
        try {
          when (send(form)) {
            is Either.Left -> SubmitStatus.NameInUse
            is Either.Right -> SubmitStatus.Done
          }
        } catch (_: SQLException) {
          SubmitStatus.Failed
        }
    }
  }

  private suspend fun send(form: ExerciseForm): Either<NameInUse, Unit> =
    if (id == null) recorder.addExercise(form) else recorder.updateExercise(id, form)
}

private fun <T> Set<T>.toggled(value: T): Set<T> = if (value in this) this - value else this + value
