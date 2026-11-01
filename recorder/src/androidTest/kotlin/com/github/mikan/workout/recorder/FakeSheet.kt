package com.github.mikan.workout.recorder

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.github.mikan.workout.recorder.sheet.SheetFailure
import com.github.mikan.workout.recorder.sheet.SheetGateway
import com.github.mikan.workout.recorder.sheet.SheetId
import com.github.mikan.workout.recorder.sheet.SheetRow
import com.github.mikan.workout.recorder.sheet.SheetWrite

/** 1行目が見出しのシートをメモリで持つ。[raw] の行は記録IDだけを持つ手入力や遅れて届いた行 */
internal class FakeSheet : SheetGateway {
    data class Line(val id: String, val row: SheetRow? = null)

    val sheets = linkedMapOf<SheetId, MutableList<Line>>()
    private val missing = mutableSetOf<SheetId>()

    var creates = 0
        private set
    var reads = 0
        private set
    var applies = 0
        private set

    /** ログイン切れなど、どの呼び出しも失敗させる */
    var failure: SheetFailure? = null

    /** 適用の前に呼ぶ。失敗を返すと何も適用しない。引数は何回目の適用か */
    var beforeApply: suspend (Int) -> SheetFailure? = { null }

    /** 適用の後に呼ぶ。失敗を返すと、適用したのに失敗に見える */
    var afterApply: (Int) -> SheetFailure? = { null }

    /** true なら適用せず Unavailable を返し、次の読み取りの後に届く */
    var holdApply = false
    private var held: Pair<SheetId, SheetWrite>? = null

    val current: SheetId get() = sheets.keys.last()
    val lines: List<Line> get() = sheets.getValue(current).drop(1)
    val ids: List<String> get() = lines.map { it.id }

    fun trash(id: SheetId = current) {
        missing += id
    }

    fun raw(id: String) {
        sheets.getValue(current) += Line(id)
    }

    override suspend fun createSheet(): Either<SheetFailure, SheetId> {
        failure?.let { return it.left() }
        creates++
        val id = SheetId("sheet-$creates")
        sheets[id] = mutableListOf(Line("記録ID"))
        return id.right()
    }

    override suspend fun findSheets(): Either<SheetFailure, List<SheetId>> {
        failure?.let { return it.left() }
        return sheets.keys.filter { it !in missing }.reversed().right()
    }

    override suspend fun readRecordIds(id: SheetId): Either<SheetFailure, List<String>> {
        failure?.let { return it.left() }
        if (id in missing) return SheetFailure.Missing.left()
        reads++
        val column = sheets.getValue(id).map { it.id }
        held?.let { (heldId, write) ->
            held = null
            write(heldId, write)
        }
        return column.right()
    }

    override suspend fun apply(id: SheetId, write: SheetWrite): Either<SheetFailure, Unit> {
        failure?.let { return it.left() }
        if (id in missing) return SheetFailure.Missing.left()
        applies++
        beforeApply(applies)?.let { return it.left() }
        if (holdApply) {
            holdApply = false
            held = id to write
            return SheetFailure.Unavailable.left()
        }
        write(id, write)
        afterApply(applies)?.let { return it.left() }
        return Unit.right()
    }

    private fun write(id: SheetId, write: SheetWrite) {
        val sheet = sheets.getValue(id)
        write.overwrites.forEach { sheet[it.rowNumber - 1] = Line(it.row.id.value, it.row) }
        write.deleteRows.forEach { sheet.removeAt(it - 1) }
        write.appends.forEach { sheet += Line(it.id.value, it) }
    }
}
