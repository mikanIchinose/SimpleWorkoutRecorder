package com.github.mikan.workout.recorder

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext

class WallClockTest {
    private val tokyo = TimeZoneContext.System.get("Asia/Tokyo")
    private val newYork = TimeZoneContext.System.get("America/New_York")

    private fun clockAt(instant: String, zone: () -> TimeZone) =
        WallClock(object : Clock { override fun now() = Instant.parse(instant) }, zone)

    @Test
    fun `記録日時は秒が0でも省かず、秒より細かい値を落とす`() {
        assertEquals("2026-10-31T10:24:00", clockAt("2026-10-31T01:24:00Z") { tokyo }.recordedAt())
        assertEquals("2026-10-31T10:24:05", clockAt("2026-10-31T01:24:05.999Z") { tokyo }.recordedAt())
    }

    @Test
    fun `今日は端末のタイムゾーンの暦日で決まる`() {
        assertEquals(LocalDate(2026, 11, 1), clockAt("2026-10-31T15:00:00Z") { tokyo }.today())
        assertEquals(LocalDate(2026, 10, 31), clockAt("2026-10-31T15:00:00Z") { newYork }.today())
    }

    @Test
    fun `夏時間が始まる日は23時間で翌日になる`() {
        assertEquals(23.hours, clockAt("2026-03-08T05:00:00Z") { newYork }.untilNextDay())
    }

    @Test
    fun `夏時間が終わる日は25時間で翌日になる`() {
        assertEquals(25.hours, clockAt("2026-11-01T04:00:00Z") { newYork }.untilNextDay())
    }

    @Test
    fun `タイムゾーンの変更に追従する`() {
        var zone = tokyo
        val clock = clockAt("2026-10-31T15:00:00Z") { zone }
        assertEquals(LocalDate(2026, 11, 1), clock.today())
        zone = newYork
        assertEquals(LocalDate(2026, 10, 31), clock.today())
    }
}
