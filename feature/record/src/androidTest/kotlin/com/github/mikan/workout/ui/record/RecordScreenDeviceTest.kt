package com.github.mikan.workout.ui.record

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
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
  private val restoration = StateRestorationTester(compose)

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val recorder = WorkoutRecorder.get(context)
  private val viewModels = ViewModelStore()
  private val store = RecordingStore(context)
  private lateinit var viewModel: RecordViewModel

  @After
  fun stop() {
    compose.runOnUiThread { viewModels.clear() }
    store.askedPermission = false
  }

  /** 前の実行のセットが残っていても影響しないよう、毎回新しい種目で試す */
  private fun open(vararg loadTypes: LoadType, allowed: Boolean = true, fontScale: Float = 1f): ExerciseId {
    val name = UUID.randomUUID().toString()
    val id = runBlocking {
      recorder.addExercise(ExerciseDraft(name, setOf(Muscle.Chest), loadTypes.toSet()).toForm()!!)
      recorder.exercises(Muscle.Chest).first().first { it.exercise.name == name }.exercise.id
    }
    viewModel = viewModels.create { RecordViewModel(recorder, id) }
    val live = LiveRecording(recorder::exerciseToday, recorder::saveSet, recorder::untilNextDay, store, FakeNotification(allowed))
    restoration.setContent {
      CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
        RecordScreen(viewModel, onClose = {}, live)
      }
    }
    compose.waitUntil(5_000) { compose.onAllNodes(hasText("1セット目を保存")).fetchSemanticsNodes().isNotEmpty() }
    return id
  }

  private fun waitForButton(text: String) =
    compose.waitUntil(5_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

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
  fun 通知が許可されていなければ保存したときに説明を出し出したままでも保存できる() {
    open(LoadType.Load, allowed = false)
    compose.onNodeWithText("あとで").assertDoesNotExist()

    compose.onNodeWithText("1セット目を保存").performClick()
    waitForButton("通知を許可")
    compose.onNodeWithText("2セット目を保存").performClick()
    waitForButton("3セット目を保存")
    compose.onNodeWithText("あとで").assertIsDisplayed()
  }

  @Test
  fun 説明を出したままプロセスが終了しても戻ると説明が残っている() {
    val id = open(LoadType.Load, allowed = false)
    compose.onNodeWithText("1セット目を保存").performClick()
    waitForButton("通知を許可")

    compose.runOnUiThread { viewModels.clear() }
    viewModel = viewModels.create { RecordViewModel(recorder, id) }
    restoration.emulateSavedInstanceStateRestore()
    waitForButton("2セット目を保存")
    compose.onNodeWithText("通知を許可").assertIsDisplayed()
  }

  @Test
  fun あとでを押すとこの画面では保存しても説明を出さない() {
    open(LoadType.Load, allowed = false)
    compose.onNodeWithText("1セット目を保存").performClick()
    waitForButton("あとで")
    compose.onNodeWithText("あとで").performClick()
    compose.onNodeWithText("2セット目を保存").performClick()
    waitForButton("3セット目を保存")
    compose.onNodeWithText("あとで").assertDoesNotExist()
  }

  @Test
  fun 文字を2倍にしても説明と保存ボタンを操作できる() {
    open(LoadType.Load, LoadType.Assist, LoadType.Bodyweight, allowed = false, fontScale = 2f)
    compose.onNodeWithText("1セット目を保存").performScrollTo().performClick()
    waitForButton("通知を許可")
    compose.onNodeWithText("通知を許可").assertIsDisplayed()
    compose.onNodeWithText("2セット目を保存").performScrollTo().performClick()
    waitForButton("3セット目を保存")
    compose.onNodeWithText("あとで").assertIsDisplayed().performClick()
    compose.onNodeWithText("あとで").assertDoesNotExist()
  }

  @Test
  fun 許可の確認を断った後は設定への案内を出し文字を2倍にしても操作できる() {
    store.askedPermission = true
    open(LoadType.Load, LoadType.Assist, LoadType.Bodyweight, allowed = false, fontScale = 2f)
    compose.onNodeWithText("設定を開く").performScrollTo().assertIsDisplayed()
    compose.onNodeWithText("1セット目を保存").performScrollTo().performClick()
    waitForButton("2セット目を保存")
    compose.onNodeWithText("通知を許可").assertDoesNotExist()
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
