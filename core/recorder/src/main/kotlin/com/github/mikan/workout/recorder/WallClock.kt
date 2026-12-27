package com.github.mikan.workout.recorder

import kotlin.time.Clock
import kotlin.time.Duration
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.format.char
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

/** [zone] を毎回呼ぶので、端末のタイムゾーンの変更にも追従する */
internal class WallClock(private val clock: Clock, private val zone: () -> TimeZone) {
    fun today(): LocalDate = clock.now().toLocalDateTime(zone()).date

    /** 文字列の範囲検索と substr が桁の固定に依存するので、秒が 0 でも省かない */
    fun recordedAt(): String = RECORDED_AT.format(clock.now().toLocalDateTime(zone()))

    fun untilNextDay(): Duration {
        val zone = zone()
        val now = clock.now()
        return now.toLocalDateTime(zone).date.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone) - now
    }

    private companion object {
        val RECORDED_AT = LocalDateTime.Format {
            date(LocalDate.Formats.ISO)
            char('T')
            hour()
            char(':')
            minute()
            char(':')
            second()
        }
    }
}
