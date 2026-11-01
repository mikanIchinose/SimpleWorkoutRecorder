package com.github.mikan.workout.ui.today

import app.cash.molecule.RecompositionMode
import app.cash.molecule.moleculeFlow
import com.github.mikan.workout.recorder.ExerciseId
import com.github.mikan.workout.recorder.LoadType
import com.github.mikan.workout.recorder.RecordId
import com.github.mikan.workout.recorder.Reps
import com.github.mikan.workout.recorder.RowEdit
import com.github.mikan.workout.recorder.SetEntry
import com.github.mikan.workout.recorder.SetLoad
import com.github.mikan.workout.recorder.WorkoutSet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class TodaySetsPresenterTest {
  private fun set(id: String) =
    WorkoutSet(RecordId(id), ExerciseId(1), "懸垂", SetEntry(SetLoad.Bodyweight, Reps.of(8)!!), listOf(LoadType.Bodyweight), pending = true)

  private fun TestScope.present(
    sets: Flow<List<WorkoutSet>>,
    edit: Flow<RowEdit?>,
    failed: Flow<Boolean> = flowOf(false),
  ): List<TodaySetsState> {
    val states = mutableListOf<TodaySetsState>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      moleculeFlow(RecompositionMode.Immediate) { todaySetsPresenter(sets, edit, failed) }.collect { states += it }
    }
    testScheduler.advanceUntilIdle()
    return states
  }

  @Test
  fun `編集していなければ全行を閲覧する`() = runTest {
    val states = present(flowOf(listOf(set("a"), set("b"))), flowOf(null))
    assertEquals(2, states.last().sets.size)
    assertNull(states.last().editing)
  }

  @Test
  fun `一覧にある行を編集できる`() = runTest {
    val edit = RowEdit.start(set("a"))
    val states = present(flowOf(listOf(set("a"), set("b"))), flowOf(edit))
    assertEquals(edit, states.last().editing)
  }

  @Test
  fun `編集中の行が一覧から消えると閲覧に戻る`() = runTest {
    val sets = MutableStateFlow(listOf(set("a"), set("b")))
    val states = present(sets, flowOf(RowEdit.start(set("a"))))
    assertEquals(RecordId("a"), states.last().editing?.id)

    sets.value = listOf(set("b"))
    testScheduler.advanceUntilIdle()
    assertNull(states.last().editing)
  }

  @Test
  fun `失敗を画面に伝え、編集は閉じない`() = runTest {
    val failed = MutableStateFlow(false)
    val states = present(flowOf(listOf(set("a"))), flowOf(RowEdit.start(set("a"))), failed)
    assertFalse(states.last().failed)

    failed.value = true
    testScheduler.advanceUntilIdle()
    assertTrue(states.last().failed)
    assertEquals(RecordId("a"), states.last().editing?.id)
  }
}
