package com.github.mikan.workout.widget

import com.github.mikan.workout.recorder.SetCalendar
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus

internal data class Header(val label: String?, val title: String, val pill: String?, val done: Boolean = false)

internal fun SetCalendar.header(): Header {
  setsByDay[today]?.let { return Header("今日", "$it セット", "やった", done = true) }
  val last = previousDay ?: return Header(null, "まだセットがない", null)
  val days = last.daysUntil(today)
  return Header("前回", last.text(), if (days == 1) "昨日" else "${days}日前")
}

private fun LocalDate.text() = "${month.ordinal + 1}/$day(${"月火水木金土日"[dayOfWeek.isoDayNumber - 1]})"

internal enum class Cell { Future, Empty, Today, Few, Some, Many }

internal fun SetCalendar.cell(day: LocalDate): Cell {
  val count = setsByDay[day] ?: 0
  return when {
    day > today -> Cell.Future
    count >= 20 -> Cell.Many
    count >= 10 -> Cell.Some
    count >= 1 -> Cell.Few
    day == today -> Cell.Today
    else -> Cell.Empty
  }
}

/** 今月までの3か月の1日 */
internal fun SetCalendar.months(): List<LocalDate> {
  val first = LocalDate(today.year, today.month, 1)
  return listOf(first.minus(2, DateTimeUnit.MONTH), first.minus(1, DateTimeUnit.MONTH), first)
}

/** 日曜始まりの週の中で [first] が何列目か */
internal fun sundayColumn(first: LocalDate): Int = first.dayOfWeek.isoDayNumber % 7

internal fun daysIn(first: LocalDate): Int = first.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY).day
