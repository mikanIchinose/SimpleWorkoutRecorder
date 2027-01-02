package com.github.mikan.workout.ui.record

import android.content.Context
import android.database.SQLException
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.mikan.workout.recorder.ExerciseDraft
import com.github.mikan.workout.recorder.ExerciseId
import com.github.mikan.workout.recorder.Kg
import com.github.mikan.workout.recorder.LoadType
import com.github.mikan.workout.recorder.Muscle
import com.github.mikan.workout.recorder.Reps
import com.github.mikan.workout.recorder.SetEntry
import com.github.mikan.workout.recorder.SetLoad
import com.github.mikan.workout.recorder.WorkoutRecorder
import java.util.UUID
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.minus
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LiveRecordingTest {
  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val recorder = WorkoutRecorder.get(context)
  private val store = RecordingStore(context)
  private val notification = FakeNotification()
  private var readFails = false
  private var saveFails = false
  private var readFailsAfterSave = false
  private var live = newLive()

  @AfterTest
  fun stop() = onMain {
    live.close()
    live.scope.cancel()
  }

  private fun newLive() = LiveRecording(
    exerciseToday = { id -> recorder.exerciseToday(id).onStart { if (readFails) throw SQLException() } },
    saveSet = { id, entry ->
      if (saveFails) throw SQLException()
      recorder.saveSet(id, entry)
      if (readFailsAfterSave) readFails = true
    },
    untilNextDay = recorder::untilNextDay,
    store = RecordingStore(context),
    notification = notification,
  )

  private fun onMain(block: suspend CoroutineScope.() -> Unit) = runBlocking { withContext(Dispatchers.Main, block) }

  private suspend fun newExercise(vararg loadTypes: LoadType = arrayOf(LoadType.Load)): ExerciseId {
    val name = UUID.randomUUID().toString()
    recorder.addExercise(ExerciseDraft(name, setOf(Muscle.Chest), loadTypes.toSet()).toForm()!!)
    return recorder.exercises(Muscle.Chest).first().first { it.exercise.name == name }.exercise.id
  }

  private fun load(kg: String, reps: Int) = SetEntry(SetLoad.Load(Kg.parse(kg)!!), Reps.of(reps)!!)

  private suspend fun entries(id: ExerciseId) = recorder.todaySets(id).first().map { it.entry }

  private suspend fun awaitText(text: String?) = withTimeout(5.seconds) { notification.content.first { it?.text == text } }

  @Test
  fun 入力画面を開くとセットがなくてもすぐ出て閉じると消える() = onMain {
    live.open(newExercise())
    awaitText("まだ記録がありません")
    live.close()
    assertNull(notification.content.value)
  }

  @Test
  fun 保存と更新と削除に合わせて変わる() = onMain {
    val id = newExercise()
    live.open(id)
    awaitText("まだ記録がありません")
    recorder.saveSet(id, load("40", 10))
    awaitText("1セット: 負荷 40kg × 10回")
    val saved = recorder.todaySets(id).first().single()
    recorder.updateSet(saved.id, load("42.5", 8))
    awaitText("1セット: 負荷 42.5kg × 8回")
    recorder.deleteSet(saved.id)
    awaitText("まだ記録がありません")
  }

  @Test
  fun 別の種目を開くとその種目の内容に置き換わる() = onMain {
    val first = newExercise()
    val second = newExercise()
    recorder.saveSet(second, load("60", 5))
    live.open(first)
    awaitText("まだ記録がありません")
    live.open(second)
    assertEquals(second, awaitText("1セット: 負荷 60kg × 5回")?.exerciseId)
  }

  @Test
  fun 横に払うとセットを保存しても出直さず開き直すと出る() = onMain {
    val id = newExercise()
    live.open(id)
    awaitText("まだ記録がありません")
    notification.cancel()
    live.removed(id, beforeNextDay = true)
    recorder.saveSet(id, load("40", 10))
    delay(500)
    assertNull(notification.content.value)
    live.open(id)
    awaitText("1セット: 負荷 40kg × 10回")
  }

  @Test
  fun 日付が変わって消えた後は次に保存したときにまた出る() = onMain {
    val id = newExercise()
    val today = assertNotNull(recorder.exerciseToday(id).first()).today
    store.recording = Recording(id, shownOn = today.minus(1, DateTimeUnit.DAY))
    live.removed(id, beforeNextDay = false)
    delay(500)
    assertNull(notification.content.value)
    recorder.saveSet(id, load("40", 10))
    awaitText("1セット: 負荷 40kg × 10回")
  }

  @Test
  fun 設定で通知を切っている間に消えても許可し直すと出る() = onMain {
    val id = newExercise()
    live.open(id)
    awaitText("まだ記録がありません")
    notification.allowed = false
    notification.cancel()
    live.removed(id, beforeNextDay = true)
    notification.allowed = true
    live.refresh()
    awaitText("まだ記録がありません")
  }

  @Test
  fun 同じ内容を1件だけ保存し続けて押した2回目は無視する() = onMain {
    val id = newExercise()
    recorder.saveSet(id, load("50", 5))
    recorder.saveSet(id, load("40", 10))
    live.open(id)
    awaitText("2セット: 負荷 40kg × 10回")
    live.repeatLastSet(id)
    live.repeatLastSet(id)
    assertEquals("3セット: 負荷 40kg × 10回", notification.content.value?.text)
    assertEquals(listOf(load("50", 5), load("40", 10), load("40", 10)), entries(id))

    delay(900.milliseconds)
    live.repeatLastSet(id)
    assertEquals(4, entries(id).size)
  }

  @Test
  fun 通知から保存している間に別の種目を開くとその種目の内容のままになる() = onMain {
    val first = newExercise()
    val second = newExercise()
    recorder.saveSet(first, load("40", 10))
    recorder.saveSet(second, load("60", 5))
    live.open(first)
    awaitText("1セット: 負荷 40kg × 10回")
    val repeat = launch(start = CoroutineStart.UNDISPATCHED) { live.repeatLastSet(first) }
    live.open(second)
    repeat.join()
    awaitText("1セット: 負荷 60kg × 5回")
    assertEquals(2, entries(first).size)
    assertEquals(1, entries(second).size)
  }

  @Test
  fun 前の種目の通知のボタンを押しても今の種目に保存しない() = onMain {
    val first = newExercise()
    val second = newExercise()
    recorder.saveSet(first, load("40", 10))
    recorder.saveSet(second, load("60", 5))
    live.open(second)
    awaitText("1セット: 負荷 60kg × 5回")
    live.repeatLastSet(first)
    assertEquals(1, entries(first).size)
    assertEquals(1, entries(second).size)
  }

  @Test
  fun 前の種目の通知を払った知らせが遅れて届いても今の種目の通知は更新を続ける() = onMain {
    val first = newExercise()
    val second = newExercise()
    live.open(second)
    awaitText("まだ記録がありません")
    live.removed(first, beforeNextDay = true)
    recorder.saveSet(second, load("60", 5))
    awaitText("1セット: 負荷 60kg × 5回")
  }

  @Test
  fun 通知からの保存に失敗すると知らせてもう一度押して保存できると消える() = onMain {
    val id = newExercise()
    recorder.saveSet(id, load("40", 10))
    live.open(id)
    awaitText("1セット: 負荷 40kg × 10回")
    saveFails = true
    live.repeatLastSet(id)
    assertEquals("1セット: 負荷 40kg × 10回\n保存できませんでした", notification.content.value?.expandedText)
    assertEquals(1, entries(id).size)

    saveFails = false
    live.repeatLastSet(id)
    assertEquals("1セット: 負荷 40kg × 10回\n2セット: 負荷 40kg × 10回", notification.content.value?.expandedText)
    assertEquals(2, entries(id).size)
  }

  @Test
  fun 保存に失敗した表示はセットを足すと消えてそのセットを消しても出直さない() = onMain {
    val id = newExercise()
    recorder.saveSet(id, load("40", 10))
    live.open(id)
    awaitText("1セット: 負荷 40kg × 10回")
    saveFails = true
    live.repeatLastSet(id)
    awaitText("保存できませんでした")

    recorder.saveSet(id, load("50", 5))
    awaitText("2セット: 負荷 50kg × 5回")
    recorder.deleteSet(recorder.todaySets(id).first().last().id)
    withTimeout(5.seconds) { notification.content.first { it?.sets?.size == 1 } }
    assertEquals("1セット: 負荷 40kg × 10回", notification.content.value?.text)
  }

  @Test
  fun 読み込みに失敗すると種目の名前を残して知らせて読めるようになると元に戻る() = onMain {
    val id = newExercise()
    recorder.saveSet(id, load("40", 10))
    live.open(id)
    val name = awaitText("1セット: 負荷 40kg × 10回")?.exerciseName
    readFails = true
    live.repeatLastSet(id)
    assertEquals("保存できませんでした", notification.content.value?.text)
    assertEquals(name, notification.content.value?.exerciseName)
    assertEquals(1, entries(id).size)

    readFails = false
    live.refresh()
    awaitText("1セット: 負荷 40kg × 10回")
  }

  @Test
  fun 更新の読み込みに失敗しても落ちずに読めるようになると続きから更新する() = onMain {
    val id = newExercise()
    recorder.saveSet(id, load("40", 10))
    live.open(id)
    awaitText("1セット: 負荷 40kg × 10回")
    readFails = true
    live.refresh()
    recorder.saveSet(id, load("50", 5))
    delay(100.milliseconds)
    assertEquals("1セット: 負荷 40kg × 10回", notification.content.value?.text)

    readFails = false
    live.refresh()
    awaitText("2セット: 負荷 50kg × 5回")
  }

  @Test
  fun 保存した後の読み直しに失敗しても保存した内容を表示する() = onMain {
    val id = newExercise()
    recorder.saveSet(id, load("40", 10))
    live.open(id)
    awaitText("1セット: 負荷 40kg × 10回")
    readFailsAfterSave = true
    live.repeatLastSet(id)
    assertEquals("2セット: 負荷 40kg × 10回", notification.content.value?.text)
    assertEquals(2, entries(id).size)
  }

  @Test
  fun 通知から保存するとウィジェットの更新が終わるまで待つ() = onMain {
    val id = newExercise()
    recorder.saveSet(id, load("40", 10))
    live.open(id)
    var updated = false
    live.onRepeated = {
      delay(100)
      updated = true
    }
    live.repeatLastSet(id)
    assertTrue(updated)
  }

  @Test
  fun 今日のセットがなければ保存しない() = onMain {
    val id = newExercise()
    live.open(id)
    awaitText("まだ記録がありません")
    live.repeatLastSet(id)
    assertEquals(emptyList(), entries(id))
  }

  @Test
  fun 種目を削除すると通知が消えて保存もしない() = onMain {
    val id = newExercise()
    recorder.saveSet(id, load("40", 10))
    live.open(id)
    awaitText("1セット: 負荷 40kg × 10回")
    recorder.deleteExercise(id)
    live.repeatLastSet(id)
    awaitText(null)
    assertEquals(1, entries(id).size)
  }

  @Test
  fun 最後のセットの負荷種別を使えなくするとボタンが消えて保存もしない() = onMain {
    val id = newExercise(LoadType.Load, LoadType.Bodyweight)
    recorder.saveSet(id, load("40", 10))
    live.open(id)
    awaitText("1セット: 負荷 40kg × 10回")
    recorder.updateExercise(id, ExerciseDraft(UUID.randomUUID().toString(), setOf(Muscle.Chest), setOf(LoadType.Bodyweight)).toForm()!!)
    withTimeout(5.seconds) { notification.content.first { it?.canRepeat == false } }
    live.repeatLastSet(id)
    assertEquals(1, entries(id).size)
  }

  @Test
  fun プロセスが作り直されても残った通知の続きから更新する() = onMain {
    val id = newExercise()
    live.open(id)
    awaitText("まだ記録がありません")
    live.scope.cancel()

    live = newLive()
    live.resume()
    recorder.saveSet(id, load("40", 10))
    awaitText("1セット: 負荷 40kg × 10回")
  }
}
