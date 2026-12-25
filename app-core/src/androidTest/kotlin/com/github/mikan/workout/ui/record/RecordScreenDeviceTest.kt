package com.github.mikan.workout.ui.record

import android.content.Context
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.mikan.workout.recorder.ExerciseDraft
import com.github.mikan.workout.recorder.ExerciseId
import com.github.mikan.workout.recorder.LoadType
import com.github.mikan.workout.recorder.Muscle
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
class RecordScreenDeviceTest {
  @get:Rule val compose = createComposeRule()

  private val recorder = WorkoutRecorder.get(ApplicationProvider.getApplicationContext<Context>())
  private val viewModels = ViewModelStore()

  @After
  fun stopPresenter() = compose.runOnUiThread { viewModels.clear() }

  /** 前の実行のセットが残っていても影響しないよう、毎回新しい種目で試す */
  private fun open(vararg loadTypes: LoadType): ExerciseId {
    val name = UUID.randomUUID().toString()
    val id = runBlocking {
      recorder.addExercise(ExerciseDraft(name, setOf(Muscle.Chest), loadTypes.toSet()).toForm()!!)
      recorder.exercises(Muscle.Chest).first().first { it.exercise.name == name }.exercise.id
    }
    val viewModel = viewModels.create { RecordViewModel(recorder, id) }
    compose.setContent { RecordScreen(viewModel, onClose = {}) }
    compose.waitUntil(15_000) { compose.onAllNodes(hasText("1セット目を保存")).fetchSemanticsNodes().isNotEmpty() }
    return id
  }

  private fun waitForButton(text: String) =
    compose.waitUntil(15_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

  @Test
  fun 保存しても下書きが残り次のセットを1タップで保存できる() {
    val id = open(LoadType.Load)
    compose.onNodeWithContentDescription("重量 (kg)").performTextReplacement("42.5")
    compose.onNodeWithText("+1").performClick()

    compose.onNodeWithText("1セット目を保存").performClick()
    waitForButton("2セット目を保存")
    compose.onNodeWithText("2セット目を保存").performClick()
    waitForButton("3セット目を保存")

    compose.onNodeWithContentDescription("重量 (kg)").assert(hasText("42.5"))
    compose.onNodeWithContentDescription("回数").assert(hasText("11"))
    val saved = runBlocking { recorder.todaySets(id).first() }
    assertEquals(2, saved.size)
    assertEquals(saved[0].entry, saved[1].entry)
  }

  @Test
  fun 入力が不正なら保存ボタンを押せない() {
    open(LoadType.Load)
    compose.onNodeWithContentDescription("回数").performTextReplacement("")
    compose.onNodeWithText("1セット目を保存").assertIsNotEnabled()
  }

  @Test
  fun 使える負荷種別が1つなら切り替えを出さない() {
    open(LoadType.Load)
    assertEquals(0, compose.onAllNodes(hasText("負荷")).fetchSemanticsNodes().size)
  }

  @Test
  fun 自重を選ぶと重量の入力が消える() {
    open(LoadType.Load, LoadType.Assist, LoadType.Bodyweight)
    assertEquals(1, compose.onAllNodes(hasContentDescription("重量 (kg)")).fetchSemanticsNodes().size)
    compose.onNodeWithText("自重").performClick()
    compose.waitForIdle()
    assertEquals(0, compose.onAllNodes(hasContentDescription("重量 (kg)")).fetchSemanticsNodes().size)
  }
}
