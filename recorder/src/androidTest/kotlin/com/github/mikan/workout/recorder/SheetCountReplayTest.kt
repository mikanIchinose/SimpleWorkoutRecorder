package com.github.mikan.workout.recorder

import android.content.Context
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import arrow.core.left
import com.github.mikan.workout.recorder.db.WorkoutDatabase
import com.github.mikan.workout.recorder.db.configured
import com.github.mikan.workout.recorder.sheet.GoogleAuth
import com.github.mikan.workout.recorder.sheet.SheetFailure
import com.github.mikan.workout.recorder.sheet.SheetGateway
import com.github.mikan.workout.recorder.sheet.SheetId
import com.github.mikan.workout.recorder.sheet.SyncOutcome
import arrow.core.Either
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone

class SheetCountReplayTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder<WorkoutDatabase>(context).configured().build()
    private val sheet = FakeSheet()
    private val recorder = WorkoutRecorder(
        db = db,
        clock = WallClock(object : Clock { override fun now() = Instant.parse("2026-10-31T10:00:00Z") }) { TimeZone.UTC },
        enqueueSync = {},
        auth = GoogleAuth(context),
    )

    @AfterTest
    fun close() = db.close()

    private suspend fun save(reps: Int) {
        val id = recorder.exercises(Muscle.Chest).first().first { it.exercise.name == "ベンチプレス" }.exercise.id
        recorder.saveSet(id, SetEntry(SetLoad.Load(Kg.parse("60")!!), Reps.of(reps)!!))
    }

    /** 作ったシートの応答を、最初の1回だけ失う */
    private inner class LosesFirstCreateResponse(private val inner: SheetGateway) : SheetGateway by inner {
        private var lost = false
        override suspend fun createSheet(): Either<SheetFailure, SheetId> {
            val created = inner.createSheet()
            if (lost) return created
            lost = true
            return SheetFailure.Unavailable.left()
        }
    }

    /** 作ったシートも含めて、どのシートも読めない */
    private inner class FindsNoSheet : SheetGateway by sheet {
        override suspend fun createSheet() = sheet.createSheet().onRight { sheet.trash(it) }
        override suspend fun readRecordIds(id: SheetId) = sheet.trash(id).let { sheet.readRecordIds(id) }
    }

    @Test
    fun `シートを作った応答が届かなくても、再試行でシートは増えない`() = runBlocking {
        save(8)
        val gateway = LosesFirstCreateResponse(sheet)
        assertEquals(SyncOutcome.Unavailable, recorder.reconcile(gateway))
        assertEquals(1, sheet.creates)
        assertEquals(SyncOutcome.Converged, recorder.reconcile(gateway))
        assertEquals(1, sheet.creates, "シートごとの行数: ${sheet.sheets.mapValues { it.value.size - 1 }}")
    }

    @Test
    fun `シートを作った直後にプロセスが死んでも、再実行でシートは増えない`() = runBlocking {
        save(8)
        val dies = object : SheetGateway by sheet {
            override suspend fun createSheet(): Either<SheetFailure, SheetId> {
                sheet.createSheet()
                error("プロセスの死亡の代わり")
            }
        }
        runCatching { recorder.reconcile(dies) }
        assertEquals(1, sheet.creates)
        assertEquals(SyncOutcome.Converged, recorder.reconcile(sheet))
        assertEquals(1, sheet.creates, "シートごとの行数: ${sheet.sheets.mapValues { it.value.size - 1 }}")
    }

    @Test
    fun `Driveがどのシートも見つけられないとき、再試行してもシートは増えない`() = runBlocking {
        save(8)
        val gateway = FindsNoSheet()
        val outcomes = List(5) { recorder.reconcile(gateway) }
        assertEquals(List(5) { SyncOutcome.Unavailable }, outcomes)
        assertEquals(1, sheet.creates, "5回の再試行の後のシート数")
    }

    @Test
    fun `応答の喪失とDriveが見えない状態が重なっても、シートは2つで止まる`() = runBlocking {
        save(8)
        val gateway = LosesFirstCreateResponse(FindsNoSheet())
        val outcomes = List(5) { recorder.reconcile(gateway) }
        assertEquals(List(5) { SyncOutcome.Unavailable }, outcomes)
        // 応答を失ったシートは Drive から見えないので、1つは作り直すしかない
        assertEquals(2, sheet.creates, "5回の再試行の後のシート数")
    }
}
