package com.github.mikan.workout.recorder

import android.content.Context
import androidx.room3.Room
import androidx.room3.withWriteTransaction
import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.github.mikan.workout.recorder.db.ExerciseRow
import com.github.mikan.workout.recorder.db.SetRow
import com.github.mikan.workout.recorder.db.WorkoutDatabase
import com.github.mikan.workout.recorder.db.configured
import com.github.mikan.workout.recorder.sheet.Reconciler
import com.github.mikan.workout.recorder.sheet.SheetGateway
import com.github.mikan.workout.recorder.sheet.SyncOutcome
import java.util.UUID
import kotlin.time.Clock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus

/** 画面が触る唯一の入口。反映、日付、スキーマを隠す */
@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutRecorder internal constructor(
    private val db: WorkoutDatabase,
    private val clock: WallClock,
    private val enqueueSync: () -> Unit,
) {
    private val exerciseDao = db.exercises()
    private val setDao = db.sets()

    /** 日付またぎはここで隠す。スリープで delay が遅れても、再購読で評価し直す */
    private val today: Flow<LocalDate> = flow {
        while (true) {
            emit(clock.today())
            delay(clock.untilNextDay())
        }
    }.distinctUntilChanged()

    fun exercises(muscle: Muscle): Flow<List<ExerciseSummary>> =
        today.flatMapLatest { day ->
            combine(exerciseDao.active(), setDao.lastDays(day.toString())) { rows, lastDays ->
                val byExercise = lastDays.associateBy { it.exerciseId }
                rows.map { it.toExercise() }
                    .filter { muscle in it.muscles }
                    .map { exercise ->
                        val last = byExercise[exercise.id.value]
                        ExerciseSummary(exercise, last?.day?.let(LocalDate::parse), last?.setCount ?: 0)
                    }
            }
        }

    /** 同じ名前の削除済みの種目があれば、同じ id で復活させて前回を引き継ぐ */
    suspend fun addExercise(form: ExerciseForm): Either<NameInUse, Unit> =
        db.withWriteTransaction {
            val sameName = exerciseDao.findByName(form.name)
            when {
                sameName == null -> {
                    exerciseDao.insert(ExerciseRow(name = form.name, muscles = form.musclesColumn(), loadTypes = form.loadTypesColumn()))
                    Unit.right()
                }
                sameName.deleted -> {
                    exerciseDao.update(sameName.id, form.name, form.musclesColumn(), form.loadTypesColumn())
                    exerciseDao.setDeleted(sameName.id, false)
                    Unit.right()
                }
                else -> NameInUse.left()
            }
        }

    suspend fun updateExercise(id: ExerciseId, form: ExerciseForm): Either<NameInUse, Unit> =
        db.withWriteTransaction {
            val sameName = exerciseDao.findByName(form.name)
            if (sameName != null && sameName.id != id.value) {
                NameInUse.left()
            } else {
                exerciseDao.update(id.value, form.name, form.musclesColumn(), form.loadTypesColumn())
                Unit.right()
            }
        }

    /** セットとシートの行は残す */
    suspend fun deleteExercise(id: ExerciseId) = exerciseDao.setDeleted(id.value, true)

    fun todaySets(exerciseId: ExerciseId? = null): Flow<List<WorkoutSet>> =
        today.flatMapLatest { day ->
            combine(
                setDao.forDay(day.toString(), day.plus(1, DateTimeUnit.DAY).toString(), exerciseId?.value),
                exerciseDao.all(),
            ) { sets, exercises ->
                val loadTypes = exercises.associate { it.id to it.loadTypes }
                sets.map { it.toWorkoutSet(parseLoadTypes(loadTypes.getValue(it.exerciseId))) }
            }
        }

    fun previous(exerciseId: ExerciseId): Flow<Previous?> =
        today.flatMapLatest { day -> setDao.previous(exerciseId.value, day.toString()) }
            .map { rows ->
                rows.firstOrNull()?.let { first ->
                    Previous(LocalDate.parse(first.recordedAt.take(DAY_LENGTH)), rows.map { it.toEntry() })
                }
            }

    suspend fun firstDraft(exerciseId: ExerciseId): EntryDraft =
        EntryDraft.from(
            latest = setDao.latest(exerciseId.value)?.toEntry(),
            usable = parseLoadTypes(exerciseDao.find(exerciseId.value).loadTypes),
        )

    suspend fun saveSet(exerciseId: ExerciseId, entry: SetEntry) = commit {
        db.withWriteTransaction {
            setDao.insert(
                SetRow(
                    recordId = UUID.randomUUID().toString(),
                    exerciseId = exerciseId.value,
                    exerciseName = exerciseDao.find(exerciseId.value).name,
                    recordedAt = clock.recordedAt(),
                    loadType = entry.load.typeColumn(),
                    grams = entry.load.gramsColumn(),
                    reps = entry.reps.value,
                ),
            )
        }
    }

    suspend fun updateSet(id: RecordId, entry: SetEntry) = commit {
        setDao.update(id.value, entry.load.typeColumn(), entry.load.gramsColumn(), entry.reps.value)
    }

    suspend fun deleteSet(id: RecordId) = commit { setDao.markDeleted(id.value) }

    /** ログインと失敗の状態は保存しない。パスごとに決まるメモリ上の値 */
    private val lastOutcome = MutableStateFlow(SyncOutcome.Converged)

    val syncStatus: Flow<SyncStatus> = combine(setDao.pendingCount(), lastOutcome) { count, outcome ->
        SyncStatus(count, outcome == SyncOutcome.NeedsLogin, outcome == SyncOutcome.Failed)
    }

    internal suspend fun reconcile(sheets: SheetGateway): SyncOutcome =
        Reconciler(db, sheets).run().also { lastOutcome.value = it }

    /** 呼び出し元が取り消されても、コミットと反映の依頼を走りきる。DB の失敗は SQLiteException で呼び出し側へ */
    private suspend fun commit(write: suspend () -> Unit) = withContext(NonCancellable) {
        write()
        enqueueSync()
    }

    companion object {
        private var instance: WorkoutRecorder? = null

        /** プロセスで1個 */
        @Synchronized
        fun get(context: Context): WorkoutRecorder = instance ?: WorkoutRecorder(
            db = Room.databaseBuilder<WorkoutDatabase>(context.applicationContext, "workout.db").configured().build(),
            clock = WallClock(Clock.System) { TimeZone.currentSystemDefault() },
            // ponytail: シートへの書き込みができるまで依頼先がない。SyncWorker を作るときにつなぐ
            enqueueSync = {},
        ).also { instance = it }
    }
}

/** "2026-10-31T10:24:05" の日付の部分 */
private const val DAY_LENGTH = 10

private fun ExerciseForm.musclesColumn() = muscles.sorted().joinToString(",") { it.name }

private fun ExerciseForm.loadTypesColumn() = loadTypes.joinToString(",") { it.name }

private fun parseLoadTypes(column: String) = column.split(",").map(LoadType::valueOf)

private fun ExerciseRow.toExercise() = Exercise(
    id = ExerciseId(id),
    name = name,
    muscles = muscles.split(",").map(Muscle::valueOf).toSet(),
    loadTypes = parseLoadTypes(loadTypes),
)

private fun SetLoad.typeColumn() = when (this) {
    is SetLoad.Load -> LoadType.Load
    is SetLoad.Assist -> LoadType.Assist
    SetLoad.Bodyweight -> LoadType.Bodyweight
}.name

private fun SetLoad.gramsColumn() = when (this) {
    is SetLoad.Load -> kg.grams
    is SetLoad.Assist -> kg.grams
    SetLoad.Bodyweight -> null
}

internal fun SetRow.toEntry(): SetEntry {
    val kg = grams?.let { checkNotNull(Kg.ofGrams(it)) }
    val load = when (LoadType.valueOf(loadType)) {
        LoadType.Load -> SetLoad.Load(checkNotNull(kg))
        LoadType.Assist -> SetLoad.Assist(checkNotNull(kg))
        LoadType.Bodyweight -> SetLoad.Bodyweight
    }
    return SetEntry(load, checkNotNull(Reps.of(reps)))
}

private fun SetRow.toWorkoutSet(usable: List<LoadType>) = WorkoutSet(
    id = RecordId(recordId),
    exerciseId = ExerciseId(exerciseId),
    exerciseName = exerciseName,
    entry = toEntry(),
    usableLoadTypes = usable,
    pending = version != syncedVersion,
)
