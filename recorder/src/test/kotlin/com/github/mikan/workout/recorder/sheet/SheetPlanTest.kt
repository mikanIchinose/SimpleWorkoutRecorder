package com.github.mikan.workout.recorder.sheet

import com.github.mikan.workout.recorder.Kg
import com.github.mikan.workout.recorder.RecordId
import com.github.mikan.workout.recorder.Reps
import com.github.mikan.workout.recorder.SetEntry
import com.github.mikan.workout.recorder.SetLoad
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class SheetPlanTest {
    private val x = "00000000-0000-4000-8000-00000000000a"
    private val y = "00000000-0000-4000-8000-00000000000b"
    private val z = "00000000-0000-4000-8000-00000000000c"
    private val unknown = "00000000-0000-4000-8000-00000000000d"

    private fun rowOf(id: String) =
        SheetRow(RecordId(id), "2026-10-31T10:24:05", "ベンチプレス", SetLoad.Load(assertNotNull(Kg.parse("60"))), assertNotNull(Reps.of(8)))

    private fun live(id: String, version: Int = 1) = PendingSet(RecordId(id), version, rowOf(id), deleted = false)
    private fun tomb(id: String) = PendingSet(RecordId(id), 2, rowOf(id), deleted = true)
    private val nothing = SheetWrite(emptyList(), emptyList(), emptyList())

    @Test
    fun `手入力の値、空欄、不明な記録IDには触らない`() {
        val column = listOf("記録ID", "メモ", "", unknown, "00000000-0000-4000-8000-00000000000")
        assertEquals(nothing, planWrite(emptyList(), emptySet(), column))
        assertEquals(
            SheetWrite(emptyList(), emptyList(), listOf(rowOf(x))),
            planWrite(listOf(live(x)), emptySet(), column),
        )
    }

    @Test
    fun `全角の数字は記録IDとして扱わない`() {
        val fullWidth = "０".repeat(8) + "-0000-4000-8000-00000000000a"
        assertEquals(nothing, planWrite(emptyList(), setOf(RecordId(fullWidth)), listOf("記録ID", fullWidth)))
    }

    @Test
    fun `編集は最初の行を上書きし、削除は全行を消し、新規は追記する`() {
        val write = planWrite(
            pending = listOf(live(x, version = 2), live(z, version = 1)),
            tombstones = setOf(RecordId(y)),
            recordIdColumn = listOf("記録ID", x, y, x),
        )
        assertEquals(
            SheetWrite(overwrites = listOf(RowOverwrite(2, rowOf(x))), deleteRows = listOf(4, 3), appends = listOf(rowOf(z))),
            write,
        )
    }

    @Test
    fun `離れた行の削除と編集は読み取り時の行番号で表し、ほかの行に触らない`() {
        val write = planWrite(
            pending = listOf(tomb(x), live(z, version = 2)),
            tombstones = setOf(RecordId(x)),
            recordIdColumn = listOf("記録ID", x, y, unknown, z),
        )
        assertEquals(SheetWrite(listOf(RowOverwrite(5, rowOf(z))), listOf(2), emptyList()), write)
    }

    @Test
    fun `未反映でない重複も最初の行だけ残す`() {
        assertEquals(
            SheetWrite(emptyList(), listOf(4, 3), emptyList()),
            planWrite(emptyList(), emptySet(), listOf("記録ID", unknown, unknown, unknown)),
        )
    }

    @Test
    fun `重複した削除印の行は降順で1回ずつ消す`() {
        assertEquals(
            SheetWrite(emptyList(), listOf(6, 4, 2), emptyList()),
            planWrite(emptyList(), setOf(RecordId(x)), listOf("記録ID", x, y, x, z, x)),
        )
    }

    @Test
    fun `未反映の削除印は行がなければ何もしない`() {
        assertEquals(nothing, planWrite(listOf(tomb(x)), setOf(RecordId(x)), listOf("記録ID")))
    }

    @Test
    fun `反映済みの削除印でも遅れて届いた行を消す`() {
        assertEquals(
            SheetWrite(emptyList(), listOf(2), emptyList()),
            planWrite(emptyList(), setOf(RecordId(x)), listOf("記録ID", x)),
        )
    }

    @Test
    fun `追記は未反映の順を保つ`() {
        assertEquals(
            listOf(rowOf(z), rowOf(x)),
            planWrite(listOf(live(z), live(x)), emptySet(), listOf("記録ID")).appends,
        )
    }

    @Test
    fun `シートの空セルは行番号をずらさない`() {
        assertEquals(
            listOf(RowOverwrite(4, rowOf(x))),
            planWrite(listOf(live(x, version = 2)), emptySet(), listOf("記録ID", "", "", x)).overwrites,
        )
    }

    @Test
    fun `自重のセットは重量を持たない行になる`() {
        val entry = SetEntry(SetLoad.Bodyweight, assertNotNull(Reps.of(12)))
        assertEquals(SetLoad.Bodyweight, toSheetRow(RecordId(x), "2026-10-31T10:24:05", "懸垂", entry).load)
    }
}
