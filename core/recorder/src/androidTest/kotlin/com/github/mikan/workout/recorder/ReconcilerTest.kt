package com.github.mikan.workout.recorder

import android.content.Context
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import com.github.mikan.workout.recorder.db.WorkoutDatabase
import com.github.mikan.workout.recorder.db.configured
import com.github.mikan.workout.recorder.sheet.GoogleAuth
import com.github.mikan.workout.recorder.sheet.SheetFailure
import com.github.mikan.workout.recorder.sheet.SheetGateway
import com.github.mikan.workout.recorder.sheet.SyncOutcome
import java.util.UUID
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone

class ReconcilerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder<WorkoutDatabase>(context).configured().build()
    private var now = Instant.parse("2026-10-31T10:00:00Z")
    private var syncRequests = 0
    private val sheet = FakeSheet()
    private val recorder = WorkoutRecorder(
        db = db,
        clock = WallClock(object : Clock { override fun now() = this@ReconcilerTest.now }) { TimeZone.UTC },
        enqueueSync = { syncRequests++ },
        auth = GoogleAuth(context),
    )

    @AfterTest
    fun close() = db.close()

    private fun entry(reps: Int) = SetEntry(SetLoad.Load(Kg.parse("60")!!), Reps.of(reps)!!)

    private suspend fun benchPress() =
        recorder.exercises(Muscle.Chest).first().first { it.exercise.name == "ベンチプレス" }.exercise.id

    /** 保存して、その記録IDを返す */
    private suspend fun save(reps: Int): RecordId {
        now += 1.seconds
        recorder.saveSet(benchPress(), entry(reps))
        return recorder.todaySets().first().last().id
    }

    private suspend fun pass() = recorder.reconcile(sheet)

    private suspend fun status() = recorder.syncStatus.first()

    private fun sheetReps() = sheet.lines.map { it.row!!.reps.value }

    @Test
    fun `適用できたのに失敗に見えても、次のパスで行は増えない`() = runBlocking {
        val id = save(8)
        sheet.afterApply = { SheetFailure.Unavailable }
        assertEquals(SyncOutcome.Unavailable, pass())
        assertEquals(1, status().pendingCount)
        sheet.afterApply = { null }
        assertEquals(SyncOutcome.Converged, pass())
        assertEquals(listOf(id.value), sheet.ids)
        assertEquals(0, status().pendingCount)
    }

    @Test
    fun `遅れて届いた適用で増えた行は、次の保存のパスで1つになる`() = runBlocking {
        val first = save(8)
        sheet.holdApply = true
        assertEquals(SyncOutcome.Unavailable, pass())
        assertEquals(SyncOutcome.Converged, pass())
        assertEquals(listOf(first.value, first.value), sheet.ids)
        val second = save(9)
        assertEquals(SyncOutcome.Converged, pass())
        assertEquals(listOf(first.value, second.value), sheet.ids)
    }

    @Test
    fun `シートがなければ未反映がなくても作り、見出しだけを置く`() = runBlocking {
        assertEquals(SyncOutcome.Converged, pass())
        assertEquals(1, sheet.creates)
        assertEquals(listOf("記録ID"), sheet.sheets.getValue(sheet.current).map { it.id })
        assertEquals(0, sheet.applies)
    }

    @Test
    fun `シートがあって未反映がなければ通信しない`() = runBlocking {
        pass()
        val reads = sheet.reads
        assertEquals(SyncOutcome.Converged, pass())
        assertEquals(1, sheet.creates)
        assertEquals(reads, sheet.reads)
        assertEquals(0, sheet.applies)
    }

    @Test
    fun `未ログインのあいだセットは溜まり、ログイン後に全部届く`() = runBlocking {
        repeat(3) { save(8 + it) }
        sheet.failure = SheetFailure.NeedsLogin
        assertEquals(SyncOutcome.NeedsLogin, pass())
        assertEquals(SyncStatus(3, needsLogin = true, failed = false), status())
        sheet.failure = null
        assertEquals(SyncOutcome.Converged, pass())
        assertEquals(listOf(8, 9, 10), sheetReps())
        assertEquals(SyncStatus(0, needsLogin = false, failed = false), status())
    }

    @Test
    fun `書き込みの通信エラーは未反映のまま残り、次のパスで収束する`() = runBlocking {
        save(8)
        sheet.beforeApply = { SheetFailure.Unavailable }
        assertEquals(SyncOutcome.Unavailable, pass())
        assertEquals(SyncStatus(1, needsLogin = false, failed = false), status())
        assertTrue(sheet.ids.isEmpty())
        sheet.beforeApply = { null }
        assertEquals(SyncOutcome.Converged, pass())
        assertEquals(listOf(8), sheetReps())
    }

    @Test
    fun `未反映の件数は、一度も届いていない削除を数えない`() = runBlocking {
        val edited = save(1)
        val deleted = save(2)
        pass()
        save(3)
        recorder.updateSet(edited, entry(4))
        recorder.deleteSet(deleted)
        recorder.deleteSet(save(5))
        assertEquals(3, status().pendingCount)
    }

    @Test
    fun `離れた行の削除と編集は同じパスで正しい行に効く`() = runBlocking {
        val ids = (1..5).map { save(it) }
        pass()
        recorder.deleteSet(ids[1])
        recorder.updateSet(ids[3], entry(40))
        assertEquals(SyncOutcome.Converged, pass())
        assertEquals(listOf(ids[0], ids[2], ids[3], ids[4]).map { it.value }, sheet.ids)
        assertEquals(listOf(1, 3, 40, 5), sheetReps())
    }

    @Test
    fun `適用の途中で編集すると、最後は新しい値になる`() = runBlocking {
        val id = save(8)
        sheet.beforeApply = { attempt ->
            if (attempt == 1) recorder.updateSet(id, entry(9))
            null
        }
        assertEquals(SyncOutcome.Converged, pass())
        assertEquals(listOf(9), sheetReps())
        assertEquals(2, sheet.applies)
        assertEquals(0, status().pendingCount)
    }

    @Test
    fun `適用の途中で削除すると、最後は行がなくなる`() = runBlocking {
        val id = save(8)
        sheet.beforeApply = { attempt ->
            if (attempt == 1) recorder.deleteSet(id)
            null
        }
        assertEquals(SyncOutcome.Converged, pass())
        assertTrue(sheet.ids.isEmpty())
        assertEquals(0, status().pendingCount)
    }

    @Test
    fun `届く前に削除したセットは書かず、遅れて届いた行は次の保存のパスで消す`() = runBlocking {
        val id = save(8)
        pass()
        val deleted = save(9)
        recorder.deleteSet(deleted)
        val appliesBefore = sheet.applies
        assertEquals(SyncOutcome.Converged, pass())
        assertEquals(appliesBefore, sheet.applies)
        assertEquals(listOf(id.value), sheet.ids)
        assertEquals(0, status().pendingCount)

        sheet.raw(deleted.value)
        val next = save(10)
        assertEquals(SyncOutcome.Converged, pass())
        assertEquals(listOf(id.value, next.value), sheet.ids)
    }

    @Test
    fun `シートが消えると新しいシートに全セットが順に並び、削除したセットは書かない`() = runBlocking {
        val kept = (1..3).map { save(it) }
        val deleted = save(4)
        pass()
        recorder.deleteSet(deleted)
        pass()
        sheet.trash()
        val added = save(5)
        assertEquals(SyncOutcome.Converged, pass())
        assertEquals(2, sheet.creates)
        assertEquals((kept + added).map { it.value }, sheet.ids)
        assertEquals(0, status().pendingCount)
        assertTrue(db.sets().tombstones().isEmpty())
    }

    @Test
    fun `全書き出しが途中で止まっても、次のパスで重複なくそろう`() = runBlocking {
        val ids = (1..502).map { save(it) }
        pass()
        sheet.trash()
        val appliesBefore = sheet.applies
        sheet.beforeApply = { attempt -> if (attempt == appliesBefore + 2) SheetFailure.Unavailable else null }
        recorder.updateSet(ids[0], entry(600))
        assertEquals(SyncOutcome.Unavailable, pass())
        assertEquals(500, sheet.ids.size)
        sheet.beforeApply = { null }
        assertEquals(SyncOutcome.Converged, pass())
        assertEquals(2, sheet.creates)
        assertEquals(ids.map { it.value }, sheet.ids)
    }

    @Test
    fun `新しいシートも見つからなければ、シートを増やさず後で試す`() = runBlocking {
        save(8)
        pass()
        sheet.trash()
        save(9)
        val trashFresh = object : SheetGateway by sheet {
            override suspend fun createSheet() = sheet.createSheet().onRight { sheet.trash(it) }
        }
        assertEquals(SyncOutcome.Unavailable, recorder.reconcile(trashFresh))
        assertEquals(SyncOutcome.Unavailable, recorder.reconcile(trashFresh))
        assertEquals(2, sheet.creates)
    }

    @Test
    fun `シートを失ったとき、ゴミ箱にない別のシートがあれば作らずに引き取る`() = runBlocking {
        val first = save(8)
        pass()
        val lost = sheet.current
        sheet.createSheet()
        sheet.trash(lost)
        val second = save(9)
        assertEquals(SyncOutcome.Converged, pass())
        assertEquals(2, sheet.creates)
        assertEquals(listOf(first.value, second.value), sheet.ids)
    }

    @Test
    fun `引き取ったシートに残っていた削除済みの行は消える`() = runBlocking {
        val kept = save(8)
        val deleted = save(9)
        pass()
        recorder.deleteSet(deleted)
        pass()
        val lost = sheet.current
        sheet.createSheet()
        sheet.raw(deleted.value)
        sheet.trash(lost)
        val added = save(10)
        assertEquals(SyncOutcome.Converged, pass())
        assertEquals(listOf(kept.value, added.value), sheet.ids)
    }

    @Test
    fun `読めたことのあるシートを失い、ほかにシートがなければ新しく作る`() = runBlocking {
        val id = save(8)
        pass()
        sheet.trash()
        save(9)
        assertEquals(SyncOutcome.Converged, pass())
        assertEquals(2, sheet.creates)
        assertEquals(id.value, sheet.ids.first())
    }

    @Test
    fun `知らない記録IDや手入力の行には触らず、未反映だけ収束する`() = runBlocking {
        val id = save(8)
        pass()
        val restored = UUID.randomUUID().toString()
        sheet.raw(restored)
        sheet.raw("メモ")
        recorder.updateSet(id, entry(9))
        val added = save(10)
        assertEquals(SyncOutcome.Converged, pass())
        assertEquals(listOf(id.value, restored, "メモ", added.value), sheet.ids)
        assertEquals(9, sheet.lines[0].row!!.reps.value)
    }

    @Test
    fun `拒否されたら失敗を示して未反映のまま再試行せず、次のパスが通れば消える`() = runBlocking {
        save(8)
        sheet.beforeApply = { SheetFailure.Rejected }
        assertEquals(SyncOutcome.Failed, pass())
        assertEquals(1, sheet.applies)
        assertEquals(SyncStatus(1, needsLogin = false, failed = true), status())
        sheet.beforeApply = { null }
        assertEquals(SyncOutcome.Converged, pass())
        assertEquals(SyncStatus(0, needsLogin = false, failed = false), status())
    }

    @Test
    fun `保存はシートを呼ばずに戻り、反映の依頼は1回`() = runBlocking {
        save(8)
        assertEquals(1, syncRequests)
        assertEquals(0, sheet.creates + sheet.reads + sheet.applies)
    }

    @Test
    fun `種目を削除して同名で追加しても、行と前回を引き継ぐ`() = runBlocking {
        val exercise = benchPress()
        now = Instant.parse("2026-10-30T10:00:00Z")
        recorder.saveSet(exercise, entry(8))
        pass()
        now = Instant.parse("2026-10-31T10:00:00Z")
        recorder.deleteExercise(exercise)
        assertFalse(recorder.exercises(Muscle.Chest).first().any { it.exercise.id == exercise })
        assertEquals(1, sheet.ids.size)
        val form = ExerciseDraft("ベンチプレス", setOf(Muscle.Chest), setOf(LoadType.Load, LoadType.Bodyweight)).toForm()!!
        recorder.addExercise(form)
        val back = recorder.exercises(Muscle.Chest).first().first { it.exercise.name == "ベンチプレス" }.exercise
        assertEquals(exercise, back.id)
        assertEquals(listOf(LoadType.Load, LoadType.Bodyweight), back.loadTypes)
        assertEquals(1, recorder.previous(exercise).first()!!.sets.size)
        assertEquals(SyncOutcome.Converged, pass())
        assertEquals(1, sheet.ids.size)
    }

    @Test
    fun `種目を改名してセットを編集しても、シートの種目名は保存時のまま数値だけ変わる`() = runBlocking {
        val id = save(8)
        pass()
        val form = ExerciseDraft("胸プレス", setOf(Muscle.Chest), setOf(LoadType.Load)).toForm()!!
        recorder.updateExercise(benchPress(), form)
        recorder.updateSet(id, entry(9))
        assertEquals(SyncOutcome.Converged, pass())
        assertEquals("ベンチプレス", sheet.lines.single().row!!.exerciseName)
        assertEquals(listOf(9), sheetReps())
    }
}
