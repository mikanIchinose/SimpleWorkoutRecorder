package com.github.mikan.workout.widget

import com.github.mikan.workout.recorder.SetCalendar
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate

class WidgetContentTest {
  private val today = LocalDate(2026, 11, 2)

  private fun calendar(previousDay: LocalDate? = null, vararg sets: Pair<LocalDate, Int>) = SetCalendar(today, previousDay, sets.toMap())

  @Test
  fun 今日セットがあれば今日のセット数を出す() {
    assertEquals(Header("今日", "3 セット", "やった", done = true), calendar(LocalDate(2026, 11, 1), today to 3).header())
  }

  @Test
  fun 今日セットがなければ前回の日付と経過日数を出す() {
    assertEquals(Header("前回", "10/28(水)", "5日前"), calendar(LocalDate(2026, 10, 28)).header())
  }

  @Test
  fun 前回が昨日なら昨日と出す() {
    assertEquals(Header("前回", "11/1(日)", "昨日"), calendar(LocalDate(2026, 11, 1)).header())
  }

  @Test
  fun セットが一度もなければその旨だけ出す() {
    assertEquals(Header(null, "まだセットがない", null), calendar().header())
  }

  @Test
  fun セット数で色の段階が決まる() {
    val day = LocalDate(2026, 11, 1)
    fun cellOf(count: Int) = calendar(null, day to count).cell(day)
    assertEquals(Cell.Few, cellOf(1))
    assertEquals(Cell.Few, cellOf(9))
    assertEquals(Cell.Some, cellOf(10))
    assertEquals(Cell.Some, cellOf(19))
    assertEquals(Cell.Many, cellOf(20))
  }

  @Test
  fun 今日はセットがなければ枠でセットがあれば段階になる() {
    assertEquals(Cell.Today, calendar().cell(today))
    assertEquals(Cell.Few, calendar(null, today to 1).cell(today))
  }

  @Test
  fun 過去の空の日と未来の日を区別する() {
    assertEquals(Cell.Empty, calendar().cell(LocalDate(2026, 11, 1)))
    assertEquals(Cell.Future, calendar().cell(LocalDate(2026, 11, 3)))
  }

  @Test
  fun 年をまたいでも今月までの3か月を返す() {
    val months = SetCalendar(LocalDate(2027, 1, 15), null, emptyMap()).months()
    assertEquals(listOf(LocalDate(2026, 11, 1), LocalDate(2026, 12, 1), LocalDate(2027, 1, 1)), months)
  }

  @Test
  fun 日曜始まりの列を返す() {
    assertEquals(0, sundayColumn(LocalDate(2026, 11, 1)))
    assertEquals(3, sundayColumn(LocalDate(2026, 7, 1)))
    assertEquals(6, sundayColumn(LocalDate(2026, 8, 1)))
  }

  @Test
  fun 月の日数を返す() {
    assertEquals(30, daysIn(LocalDate(2026, 11, 1)))
    assertEquals(31, daysIn(LocalDate(2026, 12, 1)))
    assertEquals(28, daysIn(LocalDate(2026, 2, 1)))
    assertEquals(29, daysIn(LocalDate(2028, 2, 1)))
  }
}
