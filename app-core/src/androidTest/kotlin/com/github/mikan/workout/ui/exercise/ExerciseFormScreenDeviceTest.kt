package com.github.mikan.workout.ui.exercise

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.mikan.workout.recorder.Exercise
import com.github.mikan.workout.recorder.ExerciseDraft
import com.github.mikan.workout.recorder.ExerciseId
import com.github.mikan.workout.recorder.LoadType
import com.github.mikan.workout.recorder.Muscle
import com.github.mikan.workout.recorder.WorkoutRecorder
import com.github.mikan.workout.ui.create
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExerciseFormScreenDeviceTest {
  @get:Rule val compose = createComposeRule()

  private val recorder = WorkoutRecorder.get(ApplicationProvider.getApplicationContext<Context>())
  private val viewModels = ViewModelStore()
  private var closed = false

  @After
  fun stopPresenter() = compose.runOnUiThread { viewModels.clear() }

  private fun name() = UUID.randomUUID().toString()

  private fun find(name: String): Exercise? =
    runBlocking { recorder.exercises(Muscle.Chest).first() }.map { it.exercise }.firstOrNull { it.name == name }

  private fun add(name: String): Exercise {
    runBlocking { recorder.addExercise(ExerciseDraft(name, setOf(Muscle.Chest), setOf(LoadType.Load)).toForm()!!) }
    return find(name)!!
  }

  private fun open(id: ExerciseId? = null, muscle: Muscle? = null) {
    val viewModel = viewModels.create { ExerciseFormViewModel(recorder, id, muscle) }
    compose.setContent { ExerciseFormScreen(viewModel, isNew = id == null, onClose = { closed = true }) }
  }

  private fun waitForText(text: String) =
    compose.waitUntil(15_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

  private fun click(text: String) = compose.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)

  private fun nameField() = compose.onNodeWithContentDescription("種目名")

  @Test
  fun 追加すると一覧に増えて閉じる() {
    val name = name()
    open(muscle = Muscle.Chest)
    waitForText("胸")
    nameField().performTextReplacement(name)
    compose.onNodeWithText("追加").assertIsNotEnabled()
    click("負荷")
    click("追加")
    compose.waitUntil(15_000) { closed }

    val added = find(name)!!
    assertEquals(setOf(Muscle.Chest), added.muscles)
    assertEquals(listOf(LoadType.Load), added.loadTypes)
  }

  @Test
  fun 筋肉はタップで選択と解除ができる() {
    open(muscle = Muscle.Chest)
    waitForText("胸")
    compose.onNodeWithContentDescription("胸").performSemanticsAction(SemanticsActions.OnClick)
    compose.waitUntil(15_000) { compose.onAllNodes(hasText("胸")).fetchSemanticsNodes().isEmpty() }
    compose.onNodeWithContentDescription("胸").performSemanticsAction(SemanticsActions.OnClick)
    waitForText("胸")
  }

  @Test
  fun 編集は今の値から始まり改名しても同じ種目のまま() {
    val before = add(name())
    val renamed = name()
    open(before.id)
    waitForText(before.name)
    waitForText("胸")
    nameField().performTextReplacement(renamed)
    click("更新")
    compose.waitUntil(15_000) { closed }

    assertEquals(before.id, find(renamed)?.id)
    assertEquals(null, find(before.name))
  }

  @Test
  fun 同じ名前のまま更新できる() {
    val exercise = add(name())
    open(exercise.id)
    waitForText(exercise.name)
    click("アシスト")
    click("更新")
    compose.waitUntil(15_000) { closed }

    assertEquals(listOf(LoadType.Load, LoadType.Assist), find(exercise.name)?.loadTypes)
  }

  @Test
  fun 使用中の名前では追加できず名前を変えると送り直せる() {
    val used = add(name()).name
    val free = name()
    open(muscle = Muscle.Chest)
    waitForText("胸")
    nameField().performTextReplacement(used)
    click("負荷")
    click("追加")
    waitForText("この種目名は使えません")
    compose.onNodeWithText("追加").assertIsNotEnabled()
    assertTrue(!closed)

    nameField().performTextReplacement(free)
    compose.waitUntil(15_000) { compose.onAllNodes(hasText("この種目名は使えません")).fetchSemanticsNodes().isEmpty() }
    compose.onNodeWithText("追加").assertIsEnabled()
    click("追加")
    compose.waitUntil(15_000) { closed }
    assertEquals(free, find(free)?.name)
  }

  @Test
  fun 削除済みの名前へは改名できない() {
    val deleted = add(name())
    runBlocking { recorder.deleteExercise(deleted.id) }
    val other = add(name())
    open(other.id)
    waitForText(other.name)
    nameField().performTextReplacement(deleted.name)
    click("更新")
    waitForText("この種目名は使えません")
    assertEquals(other.name, find(other.name)?.name)
  }
}
