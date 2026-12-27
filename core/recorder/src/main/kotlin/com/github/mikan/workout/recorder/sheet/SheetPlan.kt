package com.github.mikan.workout.recorder.sheet

import com.github.mikan.workout.recorder.RecordId
import com.github.mikan.workout.recorder.Reps
import com.github.mikan.workout.recorder.SetEntry
import com.github.mikan.workout.recorder.SetLoad

internal data class SheetRow(val id: RecordId, val recordedAt: String, val exerciseName: String, val load: SetLoad, val reps: Reps)

internal data class PendingSet(val id: RecordId, val version: Int, val row: SheetRow, val deleted: Boolean)

internal data class RowOverwrite(val rowNumber: Int, val row: SheetRow)

/** 適用順は 上書き → 行削除 → 追記。[deleteRows] は降順なので、削除が互いにずれない */
internal data class SheetWrite(val overwrites: List<RowOverwrite>, val deleteRows: List<Int>, val appends: List<SheetRow>)

internal fun toSheetRow(id: RecordId, recordedAt: String, exerciseName: String, entry: SetEntry) =
    SheetRow(id, recordedAt, exerciseName, entry.load, entry.reps)

// 見出し、空欄、手入力の値を記録IDとして扱わない。Android の \d は全角数字にも一致するので使わない
private val RECORD_ID = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")

/** 純粋関数。行番号はこの戻り値の中でしか生きない。[recordIdColumn] の添字 i が i+1 行目 */
internal fun planWrite(pending: List<PendingSet>, tombstones: Set<RecordId>, recordIdColumn: List<String>): SheetWrite {
    val rows = recordIdColumn.withIndex()
        .filter { RECORD_ID.matches(it.value) }
        .groupBy({ RecordId(it.value) }, { it.index + 1 })
    val duplicates = rows.values.flatMap { it.drop(1) }
    val deleted = tombstones.flatMap { rows[it].orEmpty() }
    val (present, absent) = pending.filterNot { it.deleted }.partition { it.id in rows }
    return SheetWrite(
        overwrites = present.map { RowOverwrite(rows.getValue(it.id).first(), it.row) },
        deleteRows = (duplicates + deleted).distinct().sortedDescending(),
        appends = absent.map { it.row },
    )
}
