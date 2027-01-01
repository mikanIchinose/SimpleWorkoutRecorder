package com.github.mikan.workout.ui.record

import android.database.SQLException
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.cash.molecule.RecompositionMode
import app.cash.molecule.moleculeFlow
import com.github.mikan.workout.recorder.EntryDraft
import com.github.mikan.workout.recorder.ExerciseId
import com.github.mikan.workout.recorder.Previous
import com.github.mikan.workout.recorder.WorkoutRecorder
import com.github.mikan.workout.recorder.WorkoutSet
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RecordState(
  val exerciseName: String = "",
  val sets: List<WorkoutSet> = emptyList(),
  val previous: Previous? = null,
  /** null は読み込み中 */
  val draft: EntryDraft? = null,
  val saving: Boolean = false,
  val saveFailed: Boolean = false,
  /** この画面を開いてから保存したか */
  val saved: Boolean = false,
) {
  val nextSetNumber: Int get() = sets.size + 1
  val canSave: Boolean get() = !saving && draft?.toEntry() != null
}

@Composable
internal fun recordPresenter(
  exerciseName: Flow<String>,
  todaySets: Flow<List<WorkoutSet>>,
  previous: Flow<Previous?>,
  draft: Flow<EntryDraft?>,
  saving: Flow<Boolean>,
  saveFailed: Flow<Boolean>,
  saved: Flow<Boolean>,
): RecordState {
  val name by exerciseName.collectAsState("")
  val sets by todaySets.collectAsState(emptyList())
  val last by previous.collectAsState(null)
  val entry by draft.collectAsState(null)
  val isSaving by saving.collectAsState(false)
  val failed by saveFailed.collectAsState(false)
  val hasSaved by saved.collectAsState(false)
  return RecordState(name, sets, last, entry, isSaving, failed, hasSaved)
}

class RecordViewModel(private val recorder: WorkoutRecorder, private val exerciseId: ExerciseId) : ViewModel() {
  private val exerciseName = flow { emit(recorder.exercise(exerciseId).name) }
  private val todaySets = recorder.todaySets(exerciseId)
  private val previous = recorder.previous(exerciseId)

  /** 購読が切れても残るよう ViewModel に置く */
  private val draft = MutableStateFlow<EntryDraft?>(null)
  private val saving = MutableStateFlow(false)
  private val saveFailed = MutableStateFlow(false)
  private val saved = MutableStateFlow(false)

  val state =
    moleculeFlow(RecompositionMode.Immediate) {
      recordPresenter(exerciseName, todaySets, previous, draft, saving, saveFailed, saved)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecordState())

  init {
    viewModelScope.launch { draft.value = recorder.firstDraft(exerciseId) }
  }

  fun edit(value: EntryDraft) {
    draft.value = value
  }

  /** 下書きは残す。同じ内容の次のセットは保存の1タップで済む */
  fun save() {
    val entry = draft.value?.toEntry() ?: return
    if (!saving.compareAndSet(expect = false, update = true)) return
    saveFailed.value = false
    viewModelScope.launch {
      try {
        recorder.saveSet(exerciseId, entry)
        saved.value = true
      } catch (_: SQLException) {
        saveFailed.value = true
      } finally {
        saving.value = false
      }
    }
  }
}
