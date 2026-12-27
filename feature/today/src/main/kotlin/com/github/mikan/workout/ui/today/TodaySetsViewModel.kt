package com.github.mikan.workout.ui.today

import android.database.SQLException
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.cash.molecule.RecompositionMode
import app.cash.molecule.moleculeFlow
import com.github.mikan.workout.recorder.EntryDraft
import com.github.mikan.workout.recorder.RowEdit
import com.github.mikan.workout.recorder.WorkoutRecorder
import com.github.mikan.workout.recorder.WorkoutSet
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TodaySetsState(
  val sets: List<WorkoutSet> = emptyList(),
  /** null なら閲覧中。1つしか持てないので2行同時には編集できない */
  val editing: RowEdit? = null,
  val failed: Boolean = false,
)

@Composable
internal fun todaySetsPresenter(
  todaySets: Flow<List<WorkoutSet>>,
  edit: Flow<RowEdit?>,
  failed: Flow<Boolean>,
): TodaySetsState {
  val sets by todaySets.collectAsState(emptyList())
  val current by edit.collectAsState(null)
  val isFailed by failed.collectAsState(false)
  return TodaySetsState(sets, current?.visibleIn(sets), isFailed)
}

class TodaySetsViewModel(private val recorder: WorkoutRecorder) : ViewModel() {
  private val todaySets = recorder.todaySets()
  private val edit = MutableStateFlow<RowEdit?>(null)
  private val failed = MutableStateFlow(false)

  val state =
    moleculeFlow(RecompositionMode.Immediate) {
      todaySetsPresenter(todaySets, edit, failed)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodaySetsState())

  fun startEdit(set: WorkoutSet) {
    failed.value = false
    edit.value = RowEdit.start(set)
  }

  fun changeDraft(draft: EntryDraft) {
    edit.value = edit.value?.copy(draft = draft)
  }

  fun cancel() {
    failed.value = false
    edit.value = null
  }

  fun update() {
    val current = state.value.editing ?: return
    val entry = current.draft.toEntry() ?: return
    commit { recorder.updateSet(current.id, entry) }
  }

  fun askDelete() {
    edit.value = edit.value?.copy(confirmingDelete = true)
  }

  fun keepRow() {
    edit.value = edit.value?.copy(confirmingDelete = false)
  }

  fun delete() {
    val current = state.value.editing ?: return
    commit { recorder.deleteSet(current.id) }
  }

  /** 失敗したら編集を閉じない。入力した値を失わせない */
  private fun commit(block: suspend () -> Unit) {
    failed.value = false
    viewModelScope.launch {
      try {
        block()
        edit.value = null
      } catch (_: SQLException) {
        failed.value = true
      }
    }
  }
}
