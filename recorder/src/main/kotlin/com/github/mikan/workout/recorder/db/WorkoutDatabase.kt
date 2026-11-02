package com.github.mikan.workout.recorder.db

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.RoomDatabase
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "exercise", indices = [Index("name", unique = true)])
internal data class ExerciseRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** "Chest,Shoulder"。絞り込みはメモリで(100行未満) */
    val muscles: String,
    /** "Load,Bodyweight"。LoadType の宣言順で保存する */
    val loadTypes: String,
    @ColumnInfo(defaultValue = "0") val deleted: Boolean = false,
)

@Entity(
    tableName = "workout_set",
    foreignKeys = [ForeignKey(ExerciseRow::class, ["id"], ["exerciseId"], onDelete = ForeignKey.RESTRICT)],
    indices = [
        Index("recordId", unique = true),
        Index("exerciseId", "recordedAt", name = "set_by_exercise"),
        Index("recordedAt", name = "set_by_time"),
    ],
)
internal data class SetRow(
    /** 保存順。シートの書き出し順にも使う */
    @PrimaryKey(autoGenerate = true) val seq: Long = 0,
    val recordId: String,
    val exerciseId: Long,
    /** 保存時の種目名。以後変えない */
    val exerciseName: String,
    /** 壁時計の "2026-10-31T10:24:05"。以後変えない */
    val recordedAt: String,
    val loadType: String,
    /** 自重は null */
    val grams: Int?,
    val reps: Int,
    /** 内容または deleted を変えるたびに +1 */
    @ColumnInfo(defaultValue = "1") val version: Int = 1,
    /** シートへ反映済みの版。null にすると `version != NULL` が真にならず未反映を取りこぼすので 0 を未確認とする */
    @ColumnInfo(defaultValue = "0") val syncedVersion: Int = 0,
    /** 削除印。反映後も残し、遅れて届いた行を次のパスで消す */
    @ColumnInfo(defaultValue = "0") val deleted: Boolean = false,
)

@Entity(tableName = "sync_meta")
internal data class SyncMetaRow(
    @PrimaryKey val id: Int = 0,
    val sheetId: String?,
    /** このシートを一度でも読めたか。読めていないシートが見つからなくても、次のシートを作らない */
    @ColumnInfo(defaultValue = "1") val confirmed: Boolean,
)

@Dao
internal interface ExerciseDao {
    @Query("SELECT * FROM exercise WHERE deleted = 0 ORDER BY id")
    fun active(): Flow<List<ExerciseRow>>

    /** 削除済みの種目のセットも今日の一覧に残るので、負荷種別を引くときは削除済みも含める */
    @Query("SELECT * FROM exercise")
    fun all(): Flow<List<ExerciseRow>>

    @Query("SELECT * FROM exercise WHERE id = :id")
    suspend fun find(id: Long): ExerciseRow

    @Query("SELECT * FROM exercise WHERE name = :name")
    suspend fun findByName(name: String): ExerciseRow?

    @Insert
    suspend fun insert(row: ExerciseRow)

    @Query("UPDATE exercise SET name = :name, muscles = :muscles, loadTypes = :loadTypes WHERE id = :id")
    suspend fun update(id: Long, name: String, muscles: String, loadTypes: String)

    @Query("UPDATE exercise SET deleted = :deleted WHERE id = :id")
    suspend fun setDeleted(id: Long, deleted: Boolean)
}

/** 種目ごとの、[day] 以前で最後の日とその日のセット数 */
internal data class LastDay(val exerciseId: Long, val day: String, val setCount: Int)

internal data class DayCount(val day: String, val setCount: Int)

@Dao
internal interface SetDao {
    @Insert
    suspend fun insert(row: SetRow)

    /** [day] と [next] は "2026-10-31" の形。recordedAt との文字列比較で暦日を区切る */
    @Query(
        """SELECT * FROM workout_set
        WHERE deleted = 0 AND recordedAt >= :day AND recordedAt < :next
        AND (:exerciseId IS NULL OR exerciseId = :exerciseId)
        ORDER BY seq""",
    )
    fun forDay(day: String, next: String, exerciseId: Long?): Flow<List<SetRow>>

    /** 同じ種目で [today] より前の、最後の日の全行 */
    @Query(
        """SELECT * FROM workout_set
        WHERE deleted = 0 AND exerciseId = :exerciseId AND substr(recordedAt, 1, 10) = (
          SELECT max(substr(recordedAt, 1, 10)) FROM workout_set
          WHERE deleted = 0 AND exerciseId = :exerciseId AND recordedAt < :today
        )
        ORDER BY seq""",
    )
    fun previous(exerciseId: Long, today: String): Flow<List<SetRow>>

    /** SQLite は max() と一緒に選んだ列を、最大の行の値にする */
    @Query(
        """SELECT exerciseId, max(day) AS day, setCount FROM (
          SELECT exerciseId, substr(recordedAt, 1, 10) AS day, count(*) AS setCount FROM workout_set
          WHERE deleted = 0 AND recordedAt < :today
          GROUP BY exerciseId, day
        )
        GROUP BY exerciseId""",
    )
    fun lastDays(today: String): Flow<List<LastDay>>

    @Query(
        """SELECT substr(recordedAt, 1, 10) AS day, count(*) AS setCount FROM workout_set
        WHERE deleted = 0 AND recordedAt >= :from
        GROUP BY day""",
    )
    fun countsByDay(from: String): Flow<List<DayCount>>

    /** 全種目で [today] より前の、最後の日 */
    @Query("SELECT max(substr(recordedAt, 1, 10)) FROM workout_set WHERE deleted = 0 AND recordedAt < :today")
    fun previousDay(today: String): Flow<String?>

    @Query("SELECT * FROM workout_set WHERE deleted = 0 AND exerciseId = :exerciseId ORDER BY seq DESC LIMIT 1")
    suspend fun latest(exerciseId: Long): SetRow?

    @Query("UPDATE workout_set SET loadType = :loadType, grams = :grams, reps = :reps, version = version + 1 WHERE recordId = :id AND deleted = 0")
    suspend fun update(id: String, loadType: String, grams: Int?, reps: Int)

    @Query("UPDATE workout_set SET deleted = 1, version = version + 1 WHERE recordId = :id AND deleted = 0")
    suspend fun markDeleted(id: String)

    // ponytail: 未反映の判定は全行走査。10年分(7万行)でも数 ms の見込み。遅くなったら部分インデックスを足す
    @Query("SELECT * FROM workout_set WHERE version != syncedVersion ORDER BY seq LIMIT 500")
    suspend fun pending(): List<SetRow>

    /** 一度も反映していない削除印は、シートに行がないので数えない */
    @Query("SELECT count(*) FROM workout_set WHERE version != syncedVersion AND NOT (deleted = 1 AND syncedVersion = 0)")
    fun pendingCount(): Flow<Int>

    @Query("SELECT recordId FROM workout_set WHERE deleted = 1")
    suspend fun tombstones(): List<String>

    /** 編集で版が進んでいても、送った版までしか確定しない */
    @Query("UPDATE workout_set SET syncedVersion = :sent WHERE recordId = :id AND syncedVersion < :sent")
    suspend fun ack(id: String, sent: Int)

    @Query("DELETE FROM workout_set WHERE deleted = 1")
    suspend fun deleteTombstones()

    @Query("UPDATE workout_set SET syncedVersion = 0")
    suspend fun resetSynced()
}

@Dao
internal interface SyncMetaDao {
    @Query("SELECT * FROM sync_meta WHERE id = 0")
    suspend fun meta(): SyncMetaRow?

    @Query("INSERT OR REPLACE INTO sync_meta (id, sheetId, confirmed) VALUES (0, :sheetId, 0)")
    suspend fun setSheetId(sheetId: String)

    @Query("UPDATE sync_meta SET confirmed = 1 WHERE id = 0")
    suspend fun confirmSheet()
}

@Database(entities = [ExerciseRow::class, SetRow::class, SyncMetaRow::class], version = 2, exportSchema = false)
internal abstract class WorkoutDatabase : RoomDatabase() {
    abstract fun exercises(): ExerciseDao
    abstract fun sets(): SetDao
    abstract fun syncMeta(): SyncMetaDao
}

internal fun RoomDatabase.Builder<WorkoutDatabase>.configured(): RoomDatabase.Builder<WorkoutDatabase> =
    setDriver(AndroidSQLiteDriver()).addCallback(SeedExercises).addMigrations(AddSheetConfirmed)

/** 既存のシートは読めていた扱いにする。さもないと、既に失われたシートで同期が止まり続ける */
private object AddSheetConfirmed : Migration(1, 2) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE sync_meta ADD COLUMN confirmed INTEGER NOT NULL DEFAULT 1")
    }
}

/** onCreate で投入するので、自動バックアップから復元した DB には走らない */
private object SeedExercises : RoomDatabase.Callback() {
    override suspend fun onCreate(connection: SQLiteConnection) {
        SEED.forEach { (name, muscles, loadTypes) ->
            connection.execSQL("INSERT INTO exercise (name, muscles, loadTypes) VALUES ('$name', '$muscles', '$loadTypes')")
        }
    }
}

private const val LOAD = "Load"
private const val BODYWEIGHT = "Bodyweight"
private const val ALL = "Load,Assist,Bodyweight"

private val SEED = listOf(
    Triple("ベンチプレス", "Chest,Triceps", LOAD),
    Triple("ディップス", "Chest,Triceps", ALL),
    Triple("デッドリフト", "Back,Glutes,Hamstrings", LOAD),
    Triple("懸垂", "Back,Biceps", ALL),
    Triple("ラットプルダウン", "Back", LOAD),
    Triple("ベントオーバーロウ", "Back", LOAD),
    Triple("ショルダープレス", "Shoulder", LOAD),
    Triple("サイドレイズ", "Shoulder", LOAD),
    Triple("アームカール", "Biceps", LOAD),
    Triple("バイセプスカール", "Biceps", LOAD),
    Triple("ケーブルカール", "Biceps", LOAD),
    Triple("ケーブルプレスダウン", "Triceps", LOAD),
    Triple("リストカール", "Forearm", LOAD),
    Triple("アブローラー", "Abs", BODYWEIGHT),
    Triple("クランチ", "Abs", "Load,Bodyweight"),
    Triple("アブドミナルクランチ", "Abs", LOAD),
    Triple("スクワット", "Glutes,Quads", LOAD),
    Triple("ヒップスラスト", "Glutes", LOAD),
    Triple("レッグプレス", "Quads", LOAD),
    Triple("レッグエクステンション", "Quads", LOAD),
    Triple("レッグカール", "Hamstrings", LOAD),
    Triple("カーフレイズ", "Calves", LOAD),
)
