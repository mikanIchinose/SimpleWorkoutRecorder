package com.github.mikan.workout.ui.exercise

import app.cash.molecule.RecompositionMode
import app.cash.molecule.moleculeFlow
import com.github.mikan.workout.recorder.ExerciseDraft
import com.github.mikan.workout.recorder.LoadType
import com.github.mikan.workout.recorder.Muscle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseFormPresenterTest {
  private val filled = ExerciseDraft("懸垂", setOf(Muscle.Back), setOf(LoadType.Bodyweight))

  private fun TestScope.present(
    draft: ExerciseDraft?,
    status: MutableStateFlow<SubmitStatus> = MutableStateFlow(SubmitStatus.Drafting),
  ): List<ExerciseFormState> {
    val states = mutableListOf<ExerciseFormState>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      moleculeFlow(RecompositionMode.Immediate) { exerciseFormPresenter(flowOf(draft), status) }.collect { states += it }
    }
    testScheduler.advanceUntilIdle()
    return states
  }

  @Test
  fun `読み込むまで送れない`() = runTest {
    assertFalse(present(null).last().canSubmit)
  }

  @Test
  fun `名前、筋肉、負荷種別がそろうと送れる`() = runTest {
    assertTrue(present(filled).last().canSubmit)
    assertEquals(filled, present(filled).last().draft)
  }

  @Test
  fun `どれかが欠けていると送れない`() = runTest {
    assertFalse(present(filled.copy(name = " ")).last().canSubmit)
    assertFalse(present(filled.copy(muscles = emptySet())).last().canSubmit)
    assertFalse(present(filled.copy(loadTypes = emptySet())).last().canSubmit)
  }

  @Test
  fun `送信中と名前が使えない間は送れず、失敗の後は送り直せる`() = runTest {
    val status = MutableStateFlow(SubmitStatus.Submitting)
    val states = present(filled, status)
    assertFalse(states.last().canSubmit)

    status.value = SubmitStatus.NameInUse
    testScheduler.advanceUntilIdle()
    assertFalse(states.last().canSubmit)

    status.value = SubmitStatus.Failed
    testScheduler.advanceUntilIdle()
    assertTrue(states.last().canSubmit)
  }
}
