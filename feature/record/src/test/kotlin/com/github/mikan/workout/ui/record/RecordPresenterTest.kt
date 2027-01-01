package com.github.mikan.workout.ui.record

import app.cash.molecule.RecompositionMode
import app.cash.molecule.moleculeFlow
import com.github.mikan.workout.recorder.EntryDraft
import com.github.mikan.workout.recorder.ExerciseId
import com.github.mikan.workout.recorder.Kg
import com.github.mikan.workout.recorder.LoadType
import com.github.mikan.workout.recorder.Previous
import com.github.mikan.workout.recorder.RecordId
import com.github.mikan.workout.recorder.Reps
import com.github.mikan.workout.recorder.SetEntry
import com.github.mikan.workout.recorder.SetLoad
import com.github.mikan.workout.recorder.WorkoutSet
import com.github.mikan.workout.ui.label
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class RecordPresenterTest {
  private val entry = SetEntry(SetLoad.Load(Kg.parse("40")!!), Reps.of(10)!!)
  private val valid = EntryDraft(listOf(LoadType.Load), LoadType.Load, "40", "10")
  private val set = WorkoutSet(RecordId("x"), ExerciseId(1), "ベンチプレス", entry, listOf(LoadType.Load), pending = true)

  private fun TestScope.present(
    name: Flow<String> = emptyFlow(),
    sets: Flow<List<WorkoutSet>> = emptyFlow(),
    previous: Flow<Previous?> = emptyFlow(),
    draft: Flow<EntryDraft?> = emptyFlow(),
    saving: Flow<Boolean> = emptyFlow(),
    saveFailed: Flow<Boolean> = emptyFlow(),
    saved: Flow<Boolean> = emptyFlow(),
  ): List<RecordState> {
    val states = mutableListOf<RecordState>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      moleculeFlow(RecompositionMode.Immediate) { recordPresenter(name, sets, previous, draft, saving, saveFailed, saved) }
        .collect { states += it }
    }
    return states
  }

  @Test
  fun `読み込むまで下書きはなく保存できない`() = runTest {
    val states = present()
    assertNull(states.last().draft)
    assertFalse(states.last().canSave)
  }

  @Test
  fun `種目名と今日のセットと前回と下書きを返す`() = runTest {
    val previous = Previous(LocalDate(2026, 10, 28), listOf(entry))
    val states = present(flowOf("ベンチプレス"), flowOf(listOf(set)), flowOf(previous), flowOf(valid))
    testScheduler.advanceUntilIdle()
    assertEquals(RecordState("ベンチプレス", listOf(set), previous, valid), states.last())
  }

  @Test
  fun `次のセットの番号は今日のセットの数に1を足したもの`() = runTest {
    val sets = MutableStateFlow(emptyList<WorkoutSet>())
    val states = present(sets = sets)
    testScheduler.advanceUntilIdle()
    assertEquals(1, states.last().nextSetNumber)
    sets.value = listOf(set, set)
    testScheduler.advanceUntilIdle()
    assertEquals(3, states.last().nextSetNumber)
  }

  @Test
  fun `入力が不正なら保存できず、直すと保存できる`() = runTest {
    val draft = MutableStateFlow<EntryDraft?>(valid)
    val states = present(draft = draft)
    testScheduler.advanceUntilIdle()
    assertTrue(states.last().canSave)
    draft.value = valid.copy(kgText = "")
    testScheduler.advanceUntilIdle()
    assertFalse(states.last().canSave)
    draft.value = valid.copy(repsText = "0")
    testScheduler.advanceUntilIdle()
    assertFalse(states.last().canSave)
    draft.value = valid
    testScheduler.advanceUntilIdle()
    assertTrue(states.last().canSave)
  }

  @Test
  fun `保存中は押せず、終わると同じ下書きでまた押せる`() = runTest {
    val saving = MutableStateFlow(true)
    val states = present(draft = flowOf(valid), saving = saving)
    testScheduler.advanceUntilIdle()
    assertFalse(states.last().canSave)
    saving.value = false
    testScheduler.advanceUntilIdle()
    assertTrue(states.last().canSave)
    assertEquals(valid, states.last().draft)
  }

  @Test
  fun `開いてから保存したかを返す`() = runTest {
    val saved = MutableStateFlow(false)
    val states = present(saved = saved)
    testScheduler.advanceUntilIdle()
    assertFalse(states.last().saved)
    saved.value = true
    testScheduler.advanceUntilIdle()
    assertTrue(states.last().saved)
  }

  @Test
  fun `保存の失敗を返す`() = runTest {
    val states = present(saveFailed = flowOf(true))
    testScheduler.advanceUntilIdle()
    assertTrue(states.last().saveFailed)
  }

  @Test
  fun `セットの文言は負荷種別ごとに決まり、自重に重量は出ない`() {
    assertEquals("負荷 42.5kg × 8回", entry.copy(SetLoad.Load(Kg.parse("42.5")!!), Reps.of(8)!!).label())
    assertEquals("アシスト 20kg × 8回", entry.copy(SetLoad.Assist(Kg.parse("20")!!), Reps.of(8)!!).label())
    assertEquals("自重 8回", entry.copy(SetLoad.Bodyweight, Reps.of(8)!!).label())
  }

  @Test
  fun `前回の日付は月と日で出す`() {
    assertEquals("前回 10/28", Previous(LocalDate(2026, 10, 28), listOf(entry)).dayLabel())
    assertEquals("前回 1/5", Previous(LocalDate(2026, 1, 5), listOf(entry)).dayLabel())
  }
}
