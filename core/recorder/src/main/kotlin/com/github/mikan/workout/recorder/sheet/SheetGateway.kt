package com.github.mikan.workout.recorder.sheet

import arrow.core.Either

@JvmInline
internal value class SheetId(val value: String)

/** シートの唯一の継ぎ目。HTTP の型を出さない */
internal interface SheetGateway {
    suspend fun createSheet(): Either<SheetFailure, SheetId>

    /** このアプリが作った、ゴミ箱にないシート。最近変更したものから順に返す */
    suspend fun findSheets(): Either<SheetFailure, List<SheetId>>

    /** シートがゴミ箱でも Missing。添字 i が i+1 行目 */
    suspend fun readRecordIds(id: SheetId): Either<SheetFailure, List<String>>

    /** 全部適用か、何も適用しないか */
    suspend fun apply(id: SheetId, write: SheetWrite): Either<SheetFailure, Unit>
}

internal sealed interface SheetFailure {
    data object NeedsLogin : SheetFailure
    data object Missing : SheetFailure
    data object Unavailable : SheetFailure
    data object Rejected : SheetFailure
}
