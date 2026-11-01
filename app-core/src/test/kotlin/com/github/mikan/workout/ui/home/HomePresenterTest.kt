package com.github.mikan.workout.ui.home

import app.cash.molecule.RecompositionMode
import app.cash.molecule.moleculeFlow
import com.github.mikan.workout.recorder.Exercise
import com.github.mikan.workout.recorder.ExerciseId
import com.github.mikan.workout.recorder.ExerciseSummary
import com.github.mikan.workout.recorder.LoadType
import com.github.mikan.workout.recorder.Muscle
import com.github.mikan.workout.recorder.RecordId
import com.github.mikan.workout.recorder.Reps
import com.github.mikan.workout.recorder.SetEntry
import com.github.mikan.workout.recorder.SetLoad
import com.github.mikan.workout.recorder.SyncStatus
import com.github.mikan.workout.recorder.WorkoutSet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class HomePresenterTest {
  private fun summary(name: String, day: LocalDate? = null, count: Int = 0) =
    ExerciseSummary(Exercise(ExerciseId(name.length.toLong()), name, setOf(Muscle.Chest), listOf(LoadType.Load)), day, count)

  @Test
  fun `筋肉を選ぶとその種目が出て、閉じると消える`() = runTest {
    val muscle = MutableStateFlow<Muscle?>(null)
    val exercises = mapOf(
      Muscle.Chest to flowOf(listOf(summary("ベンチプレス"))),
      Muscle.Back to flowOf(listOf(summary("懸垂"))),
    )
    val states = mutableListOf<HomeState>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      moleculeFlow(RecompositionMode.Immediate) {
        homePresenter(muscle, emptyFlow(), emptyFlow(), { exercises.getValue(it) })
      }.collect { states += it }
    }

    assertNull(states.last().muscle)
    assertTrue(states.last().exercises.isEmpty())

    muscle.value = Muscle.Chest
    testScheduler.advanceUntilIdle()
    assertEquals(listOf("ベンチプレス"), states.last().exercises.map { it.exercise.name })

    muscle.value = Muscle.Back
    testScheduler.advanceUntilIdle()
    assertEquals(listOf("懸垂"), states.last().exercises.map { it.exercise.name })

    muscle.value = null
    testScheduler.advanceUntilIdle()
    assertTrue(states.last().exercises.isEmpty())
  }

  @Test
  fun `筋肉を変えた直後に前の筋肉の種目が残らない`() = runTest {
    val muscle = MutableStateFlow<Muscle?>(Muscle.Chest)
    val exercisesOf: (Muscle) -> Flow<List<ExerciseSummary>> = {
      if (it == Muscle.Chest) flowOf(listOf(summary("ベンチプレス"))) else emptyFlow()
    }
    val states = mutableListOf<HomeState>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      moleculeFlow(RecompositionMode.Immediate) {
        homePresenter(muscle, emptyFlow(), emptyFlow(), exercisesOf)
      }.collect { states += it }
    }
    testScheduler.advanceUntilIdle()
    assertEquals(1, states.last().exercises.size)

    muscle.value = Muscle.Back
    testScheduler.advanceUntilIdle()
    assertEquals(Muscle.Back, states.last().muscle)
    assertTrue(states.last().exercises.isEmpty())
  }

  @Test
  fun `読み込むまでチップは出ず、届くと件数と今日のセット数を返す`() = runTest {
    val status = SyncStatus(3, needsLogin = false, failed = false)
    val set = WorkoutSet(RecordId("x"), ExerciseId(1), "懸垂", SetEntry(SetLoad.Bodyweight, Reps.of(8)!!), listOf(LoadType.Bodyweight), pending = true)
    val states = mutableListOf<HomeState>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      moleculeFlow(RecompositionMode.Immediate) {
        homePresenter(flowOf(null), flowOf(status), flowOf(listOf(set, set)), { emptyFlow() })
      }.collect { states += it }
    }
    assertNull(states.first().sync)
    testScheduler.advanceUntilIdle()
    assertEquals(status, states.last().sync)
    assertEquals(2, states.last().todaySetCount)
  }

  @Test
  fun `チップの文言は要ログイン、エラー、未反映、反映済みの順に決まる`() {
    assertEquals("シート反映済み", SyncStatus(0, needsLogin = false, failed = false).chipLabel())
    assertEquals("未反映 3件", SyncStatus(3, needsLogin = false, failed = false).chipLabel())
    assertEquals("要ログイン 未反映 3件", SyncStatus(3, needsLogin = true, failed = false).chipLabel())
    assertEquals("要ログイン", SyncStatus(0, needsLogin = true, failed = false).chipLabel())
    assertEquals("反映エラー 未反映 2件", SyncStatus(2, needsLogin = false, failed = true).chipLabel())
    assertEquals("要ログイン 未反映 1件", SyncStatus(1, needsLogin = true, failed = true).chipLabel())
  }

  @Test
  fun `前回の表示は月と日とセット数で、記録がなければなしと出す`() {
    assertEquals("前回 10/28 4セット", summary("x", LocalDate(2026, 10, 28), 4).previousLabel())
    assertEquals("前回 1/5 1セット", summary("x", LocalDate(2026, 1, 5), 1).previousLabel())
    assertEquals("前回の記録なし", summary("x").previousLabel())
  }
}
