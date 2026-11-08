package com.github.mikan.workout.recorder.db

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class WorkoutDatabaseTest {
    private val db = Room.inMemoryDatabaseBuilder<WorkoutDatabase>(ApplicationProvider.getApplicationContext<Context>())
        .configured()
        .build()

    @AfterTest
    fun close() = db.close()

    @Test
    fun `以前のデータベースのシートは読めていた扱いで引き継ぎ、記録を消さない`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-test.db"
        context.deleteDatabase(name)
        fun open() = Room.databaseBuilder<WorkoutDatabase>(context, name).configured().build()

        val created = open()
        val exercises = created.exercises().active().first()
        created.close()
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use {
            it.execSQL("DROP TABLE sync_meta")
            it.execSQL("CREATE TABLE sync_meta (id INTEGER NOT NULL, sheetId TEXT, PRIMARY KEY(id))")
            it.execSQL("INSERT INTO sync_meta (id, sheetId) VALUES (0, 'old-sheet')")
            it.version = 1
        }

        val migrated = open()
        assertEquals(SyncMetaRow(0, "old-sheet", confirmed = true), migrated.syncMeta().meta())
        assertEquals(exercises, migrated.exercises().active().first())
        migrated.close()
        context.deleteDatabase(name)
        Unit
    }

    private suspend fun exerciseId(name: String) = db.exercises().active().first().first { it.name == name }.id

    private suspend fun set(recordedAt: String, exercise: String = "懸垂", id: String = recordedAt, version: Int = 1, synced: Int = 0, deleted: Boolean = false) =
        db.sets().insert(
            SetRow(
                recordId = id,
                exerciseId = exerciseId(exercise),
                exerciseName = exercise,
                recordedAt = recordedAt,
                loadType = "Bodyweight",
                grams = null,
                reps = 8,
                version = version,
                syncedVersion = synced,
                deleted = deleted,
            ),
        )

    @Test
    fun `初回に開くと初期データの種目がそろう`() = runBlocking {
        val rows = db.exercises().active().first()
        assertEquals(22, rows.size)
        assertEquals(22, rows.map { it.name }.toSet().size)
        val pullUp = rows.first { it.name == "懸垂" }
        assertEquals("Back,Biceps", pullUp.muscles)
        assertEquals("Load,Assist,Bodyweight", pullUp.loadTypes)
        assertEquals("Bodyweight", rows.first { it.name == "アブローラー" }.loadTypes)
        assertEquals("Load,Bodyweight", rows.first { it.name == "クランチ" }.loadTypes)
    }

    @Test
    fun `その日のセットは日の境界で区切り、削除印を含めず保存順に並ぶ`() = runBlocking {
        set("2026-10-30T23:59:59")
        set("2026-10-31T00:00:00")
        set("2026-10-31T23:59:59")
        set("2026-11-01T00:00:00")
        set("2026-10-31T12:00:00", deleted = true)
        set("2026-10-31T08:00:00", exercise = "クランチ")
        assertEquals(
            listOf("2026-10-31T00:00:00", "2026-10-31T23:59:59", "2026-10-31T08:00:00"),
            db.sets().forDay("2026-10-31", "2026-11-01", null).first().map { it.recordedAt },
        )
        assertEquals(
            listOf("2026-10-31T08:00:00"),
            db.sets().forDay("2026-10-31", "2026-11-01", exerciseId("クランチ")).first().map { it.recordedAt },
        )
    }

    @Test
    fun `前回は今日より前で同じ種目の最後の日の全行を返す`() = runBlocking {
        set("2026-10-20T10:00:00")
        set("2026-10-29T10:00:00")
        set("2026-10-29T10:05:00")
        set("2026-10-30T10:00:00", deleted = true)
        set("2026-10-30T11:00:00", exercise = "クランチ")
        set("2026-10-31T10:00:00")
        assertEquals(
            listOf("2026-10-29T10:00:00", "2026-10-29T10:05:00"),
            db.sets().previous(exerciseId("懸垂"), "2026-10-31").first().map { it.recordedAt },
        )
    }

    @Test
    fun `未反映の件数は反映前の削除印を数えず、取り出しには含める`() = runBlocking {
        set("2026-10-31T10:00:00", id = "new")
        set("2026-10-31T10:01:00", id = "synced", version = 2, synced = 2)
        set("2026-10-31T10:02:00", id = "edited", version = 2, synced = 1)
        set("2026-10-31T10:03:00", id = "neverSent", version = 2, synced = 0, deleted = true)
        set("2026-10-31T10:04:00", id = "gone", version = 3, synced = 3, deleted = true)
        assertEquals(2, db.sets().pendingCount().first())
        assertEquals(listOf("new", "edited", "neverSent"), db.sets().pending().map { it.recordId })
        assertEquals(setOf("neverSent", "gone"), db.sets().tombstones().toSet())
    }

    @Test
    fun `同じ記録IDのセットは保存できない`() = runBlocking<Unit> {
        set("2026-10-31T10:00:00", id = "same")
        assertFailsWith<SQLiteException> { set("2026-10-31T10:01:00", id = "same") }
    }
}
