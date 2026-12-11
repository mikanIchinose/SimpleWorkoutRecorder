package com.github.mikan.workout.ui.today

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.mikan.workout.recorder.ExerciseDraft
import com.github.mikan.workout.recorder.Kg
import com.github.mikan.workout.recorder.LoadType
import com.github.mikan.workout.recorder.Muscle
import com.github.mikan.workout.recorder.Reps
import com.github.mikan.workout.recorder.SetEntry
import com.github.mikan.workout.recorder.SetLoad
import com.github.mikan.workout.recorder.WorkoutRecorder
import com.github.mikan.workout.ui.create
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TodaySetsScreenDeviceTest {
  @get:Rule val compose = createComposeRule()

  private val recorder = WorkoutRecorder.get(ApplicationProvider.getApplicationContext<Context>())
  private val viewModels = ViewModelStore()

  @After
  fun stopPresenter() = compose.runOnUiThread { viewModels.clear() }

  private fun entry(kg: String, reps: Int) = SetEntry(SetLoad.Load(Kg.parse(kg)!!), Reps.of(reps)!!)

  /** 今日のセットは全種目が対象なので、前の実行の分を消してから2セットだけ置く */
  private fun open() {
    runBlocking {
      recorder.todaySets().first().forEach { recorder.deleteSet(it.id) }
      val name = UUID.randomUUID().toString()
      recorder.addExercise(ExerciseDraft(name, setOf(Muscle.Chest), setOf(LoadType.Load)).toForm()!!)
      val id = recorder.exercises(Muscle.Chest).first().first { it.exercise.name == name }.exercise.id
      recorder.saveSet(id, entry("40", 10))
      recorder.saveSet(id, entry("50", 5))
    }
    val viewModel = viewModels.create { TodaySetsViewModel(recorder) }
    compose.setContent { TodaySetsScreen(viewModel, onClose = {}) }
    waitForText("負荷 50kg × 5回")
  }

  private fun waitForText(text: String) =
    compose.waitUntil(15_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

  private fun waitUntilGone(text: String) =
    compose.waitUntil(15_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isEmpty() }

  private fun edits() = compose.onAllNodesWithText("編集")

  private fun saved() = runBlocking { recorder.todaySets().first().map { it.entry } }

  @Test
  fun 編集中はほかの行を編集できない() {
    open()
    edits()[0].performClick()
    waitForText("キャンセル")
    edits().assertCountEquals(1)
    edits()[0].assertIsNotEnabled()
  }

  @Test
  fun 更新すると値が変わって閲覧に戻る() {
    open()
    edits()[0].performClick()
    waitForText("更新")
    compose.onNodeWithContentDescription("重量 (kg)").performTextReplacement("42.5")
    compose.onNodeWithText("更新").performClick()
    waitForText("負荷 42.5kg × 10回")
    waitUntilGone("キャンセル")

    edits().assertCountEquals(2)
    edits()[1].assertIsEnabled()
    assertEquals(listOf(entry("42.5", 10), entry("50", 5)), saved())
  }

  @Test
  fun キャンセルすると値は変わらない() {
    open()
    edits()[0].performClick()
    waitForText("更新")
    compose.onNodeWithContentDescription("重量 (kg)").performTextReplacement("99")
    compose.onNodeWithText("キャンセル").performClick()
    waitUntilGone("更新")

    assertEquals(listOf(entry("40", 10), entry("50", 5)), saved())
  }

  @Test
  fun 入力が不正なら更新を押せない() {
    open()
    edits()[0].performClick()
    waitForText("更新")
    compose.onNodeWithContentDescription("回数").performTextReplacement("")
    compose.onNodeWithText("更新").assertIsNotEnabled()
  }

  @Test
  fun 削除は再確認してから消える() {
    open()
    edits()[0].performClick()
    waitForText("削除")
    compose.onNodeWithText("削除").performClick()
    waitForText("本当に削除")
    assertEquals(2, saved().size)

    compose.onNodeWithText("やめる").performClick()
    waitForText("更新")
    assertEquals(2, saved().size)

    compose.onNodeWithText("削除").performClick()
    waitForText("本当に削除")
    compose.onNodeWithText("本当に削除").performClick()
    waitUntilGone("負荷 40kg × 10回")

    edits().assertCountEquals(1)
    assertEquals(listOf(entry("50", 5)), saved())
  }
}
