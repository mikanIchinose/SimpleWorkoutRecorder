package com.github.mikan.workout.ui.record

import com.github.mikan.workout.recorder.Exercise
import com.github.mikan.workout.recorder.ExerciseId
import com.github.mikan.workout.recorder.ExerciseToday
import com.github.mikan.workout.recorder.Kg
import com.github.mikan.workout.recorder.LoadType
import com.github.mikan.workout.recorder.Muscle
import com.github.mikan.workout.recorder.Reps
import com.github.mikan.workout.recorder.SetEntry
import com.github.mikan.workout.recorder.SetLoad
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class RecordingContentTest {
  private val today = LocalDate(2026, 10, 31)
  private val yesterday = LocalDate(2026, 10, 30)
  private val opened = Recording(ExerciseId(1))

  private fun load(kg: String, reps: Int) = SetEntry(SetLoad.Load(Kg.parse(kg)!!), Reps.of(reps)!!)

  private fun record(vararg sets: SetEntry, usable: List<LoadType> = LoadType.entries) =
    ExerciseToday(Exercise(ExerciseId(1), "ベンチプレス", setOf(Muscle.Chest), usable), today, sets.toList())

  private fun Recording.shown(record: ExerciseToday, saveFailed: Boolean = false) = assertNotNull(content(record, saveFailed))

  @Test
  fun `今日のセットがなければ、まだ記録がないことだけを出す`() {
    val content = opened.shown(record())
    assertEquals("ベンチプレス", content.exerciseName)
    assertEquals("まだ記録がありません", content.text)
    assertEquals("まだ記録がありません", content.expandedText)
    assertNull(content.statusText)
    assertFalse(content.canRepeat)
  }

  @Test
  fun `閉じた通知は最後のセット、開いた通知は新しい方から4セットを保存順に出す`() {
    val content = opened.shown(record(load("40", 10), load("42.5", 9), load("45", 8), load("47.5", 7), load("50", 6)))
    assertEquals("5セット: 負荷 50kg × 6回", content.text)
    assertEquals(
      """
      2セット: 負荷 42.5kg × 9回
      3セット: 負荷 45kg × 8回
      4セット: 負荷 47.5kg × 7回
      5セット: 負荷 50kg × 6回
      """.trimIndent(),
      content.expandedText,
    )
    assertTrue(content.canRepeat)
  }

  @Test
  fun `ステータスバーには最後のセットの重量と回数を出し、自重は回数だけを出す`() {
    assertEquals("102.5×10", opened.shown(record(load("40", 8), load("102.5", 10))).statusText)
    assertEquals("20×8", opened.shown(record(SetEntry(SetLoad.Assist(Kg.parse("20")!!), Reps.of(8)!!))).statusText)
    assertEquals("10回", opened.shown(record(SetEntry(SetLoad.Bodyweight, Reps.of(10)!!))).statusText)
  }

  @Test
  fun `最後のセットの負荷種別を種目で使えなくすると、同じ内容では記録できない`() {
    val bodyweightOnly = listOf(LoadType.Bodyweight)
    assertFalse(opened.shown(record(load("40", 10), usable = bodyweightOnly)).canRepeat)
    assertTrue(opened.shown(record(load("40", 10), SetEntry(SetLoad.Bodyweight, Reps.of(8)!!), usable = bodyweightOnly)).canRepeat)
  }

  @Test
  fun `横に払われた通知は、セットが増えても出さない`() {
    val swiped = opened.copy(shownOn = today, swipedAway = true)
    assertNull(swiped.content(record(), saveFailed = false))
    assertNull(swiped.content(record(load("40", 10)), saveFailed = false))
  }

  @Test
  fun `日付が変わると出さず、次のセットを保存するとまた出す`() {
    val shownYesterday = opened.copy(shownOn = yesterday)
    assertNull(shownYesterday.content(record(), saveFailed = false))
    assertEquals("1セット: 負荷 40kg × 10回", shownYesterday.shown(record(load("40", 10))).text)
  }

  @Test
  fun `保存に失敗したら本文で知らせ、もう一度押せる`() {
    val content = opened.shown(record(load("40", 10)), saveFailed = true)
    assertEquals("保存できませんでした", content.text)
    assertEquals("1セット: 負荷 40kg × 10回\n保存できませんでした", content.expandedText)
    assertTrue(content.canRepeat)
  }
}
