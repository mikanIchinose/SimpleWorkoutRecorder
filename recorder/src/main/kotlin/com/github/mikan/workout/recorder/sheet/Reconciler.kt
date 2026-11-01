package com.github.mikan.workout.recorder.sheet

import androidx.room3.withWriteTransaction
import arrow.core.Either
import arrow.core.flatMap
import arrow.core.raise.either
import com.github.mikan.workout.recorder.RecordId
import com.github.mikan.workout.recorder.db.SetRow
import com.github.mikan.workout.recorder.db.WorkoutDatabase
import com.github.mikan.workout.recorder.toEntry

internal enum class SyncOutcome { Converged, NeedsLogin, Unavailable, Failed }

/** 未反映をシートへ届ける。どこで止まっても、次のパスで重複なく収束する */
internal class Reconciler(private val db: WorkoutDatabase, private val sheets: SheetGateway) {
    private val setDao = db.sets()
    private val metaDao = db.syncMeta()

    suspend fun run(): SyncOutcome = attempt().fold(
        ifLeft = { failure ->
            when (failure) {
                SheetFailure.NeedsLogin -> SyncOutcome.NeedsLogin
                SheetFailure.Rejected -> SyncOutcome.Failed
                // Missing がここへ来るのは移った先のシートも見つからないとき。シートを増やし続けず、後で試す
                SheetFailure.Unavailable, SheetFailure.Missing -> SyncOutcome.Unavailable
            }
        },
        ifRight = { SyncOutcome.Converged },
    )

    private suspend fun attempt(): Either<SheetFailure, Unit> {
        val meta = metaDao.meta()
        val stored = meta?.sheetId?.let(::SheetId) ?: return moveToSheet(current = null, mayCreate = true)
        val result = if (meta.confirmed) converge(stored) else confirm(stored).flatMap { converge(stored) }
        if (result.leftOrNull() != SheetFailure.Missing) return result
        // 一度も読めていないシートの Missing は、削除より Drive から見えていないだけの方を疑う
        return moveToSheet(current = stored, mayCreate = meta.confirmed)
    }

    /** シートの作成は冪等にできないので、応答を失って孤児になったシートを探して引き取り、重複を防ぐ */
    private suspend fun moveToSheet(current: SheetId?, mayCreate: Boolean): Either<SheetFailure, Unit> = either {
        val orphan = sheets.findSheets().bind().firstOrNull { it != current }
        val id = when {
            orphan != null -> orphan.also { adopt(it, keepTombstones = true) }
            mayCreate -> sheets.createSheet().bind().also { adopt(it, keepTombstones = false) }
            else -> raise(SheetFailure.Unavailable)
        }
        confirm(id).bind()
        converge(id).bind()
    }

    private suspend fun confirm(id: SheetId): Either<SheetFailure, Unit> =
        sheets.readRecordIds(id).map { metaDao.confirmSheet() }

    private suspend fun converge(id: SheetId): Either<SheetFailure, Unit> = either {
        var pending = setDao.pending()
        while (pending.isNotEmpty()) {
            val column = sheets.readRecordIds(id).bind()
            val write = planWrite(pending.map { it.toPendingSet() }, setDao.tombstones().map(::RecordId).toSet(), column)
            if (write.overwrites.isNotEmpty() || write.deleteRows.isNotEmpty() || write.appends.isNotEmpty()) {
                sheets.apply(id, write).bind()
            }
            // 適用の成功の後にだけ、送った版で確定する。送信中の編集は未反映のまま残る
            db.withWriteTransaction { pending.forEach { setDao.ack(it.recordId, it.version) } }
            pending = setDao.pending()
        }
    }

    /** 引き取るシートには消すべき行が残っているかもしれないので、削除印を残す */
    private suspend fun adopt(id: SheetId, keepTombstones: Boolean) = db.withWriteTransaction {
        metaDao.setSheetId(id.value)
        if (!keepTombstones) setDao.deleteTombstones()
        setDao.resetSynced()
    }
}

private fun SetRow.toPendingSet() = PendingSet(
    id = RecordId(recordId),
    version = version,
    row = toSheetRow(RecordId(recordId), recordedAt, exerciseName, toEntry()),
    deleted = deleted,
)
