package com.github.mikan.workout.recorder.sheet

import kotlin.test.Test
import kotlin.test.assertEquals

class GoogleSheetsResponseTest {
    @Test
    fun `通信の問題と混雑は、後で再試行できる失敗になる`() {
        listOf(429, 500, 502, 503, 599).forEach { assertEquals(SheetFailure.Unavailable, failureOf(it, ""), "$it") }
    }

    @Test
    fun `403 は混雑の理由があるときだけ再試行できる`() {
        assertEquals(SheetFailure.Unavailable, failureOf(403, """{"error":{"errors":[{"reason":"rateLimitExceeded"}]}}"""))
        assertEquals(SheetFailure.Unavailable, failureOf(403, """{"error":{"errors":[{"reason":"userRateLimitExceeded"}]}}"""))
        assertEquals(SheetFailure.Rejected, failureOf(403, """{"error":{"errors":[{"reason":"insufficientPermissions"}]}}"""))
    }

    @Test
    fun `400 は再試行しても変わらないので拒否になる`() {
        assertEquals(SheetFailure.Rejected, failureOf(400, ""))
    }

    @Test
    fun `404 はシートが見つからない`() {
        assertEquals(SheetFailure.Missing, failureOf(404, ""))
    }

    @Test
    fun `再取得しても 401 ならログインが要る`() {
        assertEquals(SheetFailure.NeedsLogin, failureOf(401, ""))
    }

    @Test
    fun `日時は 1899年12月30日からの日数になる`() {
        assertEquals(25_569.0, sheetSerial("1970-01-01T00:00:00"))
        assertEquals(46_326.5, sheetSerial("2026-10-31T12:00:00"))
    }
}
