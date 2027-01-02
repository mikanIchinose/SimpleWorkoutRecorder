package com.github.mikan.workout.recorder

import android.content.Context
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import arrow.core.left
import arrow.core.right
import com.github.mikan.workout.recorder.db.WorkoutDatabase
import com.github.mikan.workout.recorder.db.configured
import com.github.mikan.workout.recorder.sheet.GoogleAuth
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutRecorderTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder<WorkoutDatabase>(context).configured().build()
    private var now = Instant.parse("2026-10-31T10:00:00Z")
    private var syncRequests = 0
    private val recorder = recorderOn(db)

    private fun recorderOn(database: WorkoutDatabase) = WorkoutRecorder(
        db = database,
        clock = WallClock(object : Clock { override fun now() = this@WorkoutRecorderTest.now }) { TimeZone.UTC },
        enqueueSync = { syncRequests++ },
        auth = GoogleAuth(context),
    )

    @AfterTest
    fun close() = db.close()

    private fun at(instant: String) {
        now = Instant.parse(instant)
    }

    private fun entry(kg: String, reps: Int) = SetEntry(SetLoad.Load(Kg.parse(kg)!!), Reps.of(reps)!!)

    private fun form(name: String, muscles: Set<Muscle> = setOf(Muscle.Chest), loadTypes: Set<LoadType> = setOf(LoadType.Load)) =
        ExerciseDraft(name, muscles, loadTypes).toForm()!!

    private suspend fun exercise(name: String, muscle: Muscle = Muscle.Chest) =
        recorder.exercises(muscle).first().first { it.exercise.name == name }.exercise

    private suspend fun benchPress() = exercise("ベンチプレス").id

    @Test
    fun `複数の筋肉に属す種目は、どの筋肉から引いても同じ種目になる`() = runBlocking {
        assertEquals(exercise("ベンチプレス", Muscle.Chest).id, exercise("ベンチプレス", Muscle.Triceps).id)
        assertFalse(recorder.exercises(Muscle.Calves).first().any { it.exercise.name == "ベンチプレス" })
    }

    @Test
    fun `セットが1件もなければカレンダーは空で前回もない`() = runBlocking {
        assertEquals(SetCalendar(LocalDate(2026, 10, 31), null, emptyMap()), recorder.setCalendar().first())
    }

    @Test
    fun `カレンダーは先々月の1日から日ごとのセット数を種目をまたいで数え、削除したセットを数えない`() = runBlocking {
        val bench = benchPress()
        val dips = exercise("ディップス").id
        at("2026-07-31T23:00:00Z")
        recorder.saveSet(bench, entry("60", 8))
        at("2026-08-01T00:00:00Z")
        recorder.saveSet(bench, entry("60", 8))
        at("2026-10-31T10:00:00Z")
        repeat(2) { recorder.saveSet(bench, entry("60", 8)) }
        recorder.saveSet(dips, entry("10", 8))
        recorder.deleteSet(recorder.todaySets().first().first().id)
        assertEquals(
            mapOf(LocalDate(2026, 8, 1) to 1, LocalDate(2026, 10, 31) to 2),
            recorder.setCalendar().first().setsByDay,
        )
    }

    @Test
    fun `カレンダーの前回は全種目で今日より前の最後の日で、カレンダーの範囲より古くてもよい`() = runBlocking {
        val id = benchPress()
        at("2026-03-02T10:00:00Z")
        recorder.saveSet(id, entry("60", 8))
        at("2026-10-31T10:00:00Z")
        assertEquals(LocalDate(2026, 3, 2), recorder.setCalendar().first().previousDay)
        recorder.saveSet(id, entry("60", 8))
        assertEquals(LocalDate(2026, 3, 2), recorder.setCalendar().first().previousDay)
    }

    @Test
    fun `種目の一覧は最後の日とその日のセット数を今日を除いて示す`() = runBlocking {
        val id = benchPress()
        assertNull(recorder.exercises(Muscle.Chest).first().first { it.exercise.id == id }.previousDay)
        at("2026-10-28T10:00:00Z")
        repeat(3) { recorder.saveSet(id, entry("60", 8)) }
        at("2026-10-30T10:00:00Z")
        repeat(2) { recorder.saveSet(id, entry("60", 8)) }
        at("2026-10-31T10:00:00Z")
        recorder.saveSet(id, entry("60", 8))
        val summary = recorder.exercises(Muscle.Chest).first().first { it.exercise.id == id }
        assertEquals(LocalDate(2026, 10, 30), summary.previousDay)
        assertEquals(2, summary.previousSetCount)
    }

    @Test
    fun `今日のセットは保存順で、前回は最後の日だけ、全部消すとその前の日になる`() = runBlocking {
        val id = benchPress()
        at("2026-10-28T10:00:00Z")
        repeat(3) { recorder.saveSet(id, entry("50", 10)) }
        at("2026-10-30T10:00:00Z")
        recorder.saveSet(id, entry("60", 8))
        recorder.saveSet(id, entry("60", 7))
        at("2026-10-31T10:00:00Z")
        recorder.saveSet(id, entry("70", 5))
        recorder.saveSet(exercise("スクワット", Muscle.Quads).id, entry("80", 5))

        assertEquals(listOf(entry("70", 5)), recorder.todaySets(id).first().map { it.entry })
        assertEquals(listOf(entry("70", 5), entry("80", 5)), recorder.todaySets().first().map { it.entry })
        assertEquals(Previous(LocalDate(2026, 10, 30), listOf(entry("60", 8), entry("60", 7))), recorder.previous(id).first())

        at("2026-10-30T10:00:00Z")
        recorder.todaySets(id).first().forEach { recorder.deleteSet(it.id) }
        at("2026-10-31T10:00:00Z")
        val previous = recorder.previous(id).first()
        assertEquals(LocalDate(2026, 10, 28), previous?.day)
        assertEquals(3, previous?.sets?.size)
    }

    @Test
    fun `一度も記録がない種目には前回がない`() = runBlocking {
        assertNull(recorder.previous(benchPress()).first())
    }

    @Test
    fun `最初の下書きは最新のセットの値で、今は使えない負荷種別なら使える先頭を選ぶ`() = runBlocking {
        val id = benchPress()
        assertEquals(EntryDraft(listOf(LoadType.Load), LoadType.Load, "20", "10"), recorder.firstDraft(id))
        recorder.saveSet(id, entry("62.5", 8))
        assertEquals(EntryDraft(listOf(LoadType.Load), LoadType.Load, "62.5", "8"), recorder.firstDraft(id))

        recorder.updateExercise(id, form("ベンチプレス", loadTypes = setOf(LoadType.Bodyweight)))
        assertEquals(LoadType.Bodyweight, recorder.firstDraft(id).loadType)
    }

    @Test
    fun `更新は内容と版を変え、削除は一覧と前回から消して反映を依頼する`() = runBlocking {
        val id = benchPress()
        recorder.saveSet(id, entry("60", 8))
        val set = recorder.todaySets(id).first().single()
        assertTrue(set.pending)
        assertEquals("ベンチプレス", set.exerciseName)
        assertEquals(1, syncRequests)

        recorder.updateSet(set.id, entry("65", 6))
        assertEquals(entry("65", 6), recorder.todaySets(id).first().single().entry)
        assertEquals(2, db.sets().pending().single().version)
        assertEquals(2, syncRequests)

        recorder.deleteSet(set.id)
        assertTrue(recorder.todaySets(id).first().isEmpty())
        assertEquals(3, db.sets().pending().single().version)
        assertEquals(3, syncRequests)

        recorder.updateSet(set.id, entry("70", 1))
        recorder.deleteSet(set.id)
        assertEquals(3, db.sets().pending().single().version)
    }

    @Test
    fun `自重のセットは重量を持たない`() = runBlocking {
        val id = exercise("アブローラー", Muscle.Abs).id
        val bodyweight = SetEntry(SetLoad.Bodyweight, Reps.of(12)!!)
        recorder.saveSet(id, bodyweight)
        assertEquals(bodyweight, recorder.todaySets(id).first().single().entry)
        assertNull(db.sets().pending().single().grams)
    }

    @Test
    fun `種目を削除しても今日のセットは残り、同名の追加で同じ種目に戻って前回を引き継ぎフォームの値になる`() = runBlocking {
        val id = benchPress()
        at("2026-10-30T10:00:00Z")
        recorder.saveSet(id, entry("60", 8))
        at("2026-10-31T10:00:00Z")
        recorder.saveSet(id, entry("61", 8))

        recorder.deleteExercise(id)
        assertFalse(recorder.exercises(Muscle.Chest).first().any { it.exercise.id == id })
        assertEquals(1, recorder.todaySets(id).first().size)

        assertEquals(Unit.right(), recorder.addExercise(form("ベンチプレス", setOf(Muscle.Back), setOf(LoadType.Assist, LoadType.Load))))
        val revived = exercise("ベンチプレス", Muscle.Back)
        assertEquals(id, revived.id)
        assertEquals(listOf(LoadType.Load, LoadType.Assist), revived.loadTypes)
        assertEquals(setOf(Muscle.Back), revived.muscles)
        assertEquals(LocalDate(2026, 10, 30), recorder.previous(id).first()?.day)
    }

    @Test
    fun `新しい名前の種目を追加できる`() = runBlocking {
        assertEquals(Unit.right(), recorder.addExercise(form("新しい種目", setOf(Muscle.Back, Muscle.Abs))))
        assertEquals(setOf(Muscle.Abs, Muscle.Back), exercise("新しい種目", Muscle.Back).muscles)
        assertEquals(exercise("新しい種目", Muscle.Back).id, exercise("新しい種目", Muscle.Abs).id)
    }

    @Test
    fun `使用中の名前の追加は使えない`() = runBlocking {
        assertEquals(NameInUse.left(), recorder.addExercise(form("ベンチプレス")))
    }

    @Test
    fun `改名しても保存済みのセットの種目名は変わらず、前回を引き継ぐ`() = runBlocking {
        val id = benchPress()
        at("2026-10-30T10:00:00Z")
        recorder.saveSet(id, entry("60", 8))
        at("2026-10-31T10:00:00Z")
        recorder.saveSet(id, entry("60", 8))

        assertEquals(Unit.right(), recorder.updateExercise(id, form("胸のプレス")))
        assertEquals("ベンチプレス", recorder.todaySets(id).first().single().exerciseName)
        assertEquals(LocalDate(2026, 10, 30), recorder.previous(id).first()?.day)

        recorder.saveSet(id, entry("60", 8))
        assertEquals("胸のプレス", recorder.todaySets(id).first().last().exerciseName)
    }

    @Test
    fun `使用中や削除済みの名前には改名できず、自分の名前のままの更新はできる`() = runBlocking {
        val id = benchPress()
        val deleted = exercise("スクワット", Muscle.Quads).id
        recorder.deleteExercise(deleted)

        assertEquals(NameInUse.left(), recorder.updateExercise(id, form("ディップス")))
        assertEquals(NameInUse.left(), recorder.updateExercise(id, form("スクワット")))
        assertEquals("ベンチプレス", exercise("ベンチプレス").name)
        assertEquals(Unit.right(), recorder.updateExercise(id, form("ベンチプレス", setOf(Muscle.Chest), setOf(LoadType.Assist))))
        assertEquals(listOf(LoadType.Assist), exercise("ベンチプレス").loadTypes)
    }

    @Test
    fun `種目の負荷種別を変えると、保存済みのセットが使える負荷種別も今の値になる`() = runBlocking {
        val id = benchPress()
        recorder.saveSet(id, entry("60", 8))
        recorder.updateExercise(id, form("ベンチプレス", loadTypes = setOf(LoadType.Bodyweight)))
        assertEquals(listOf(LoadType.Bodyweight), recorder.todaySets(id).first().single().usableLoadTypes)
    }

    @Test
    fun `種目と今日のセットは、保存、更新、削除、改名、負荷種別の変更に合わせて変わり、種目を削除するとなくなる`() = runBlocking {
        val id = benchPress()
        at("2026-10-30T10:00:00Z")
        recorder.saveSet(id, entry("50", 10))
        at("2026-10-31T10:00:00Z")
        recorder.saveSet(exercise("スクワット", Muscle.Quads).id, entry("80", 5))
        val latest = MutableStateFlow<ExerciseToday?>(null)
        val scope = CoroutineScope(Dispatchers.Default)
        scope.launch { recorder.exerciseToday(id).collect { latest.value = it } }
        suspend fun await(expected: (ExerciseToday?) -> Boolean) = withTimeout(5.seconds) { latest.first(expected) }
        try {
            val empty = assertNotNull(await { it != null })
            assertEquals("ベンチプレス", empty.exercise.name)
            assertEquals(LocalDate(2026, 10, 31), empty.today)
            assertEquals(emptyList(), empty.sets)

            recorder.saveSet(id, entry("60", 8))
            recorder.saveSet(id, entry("60", 7))
            await { it?.sets == listOf(entry("60", 8), entry("60", 7)) }

            val saved = recorder.todaySets(id).first()
            recorder.updateSet(saved[0].id, entry("65", 6))
            recorder.deleteSet(saved[1].id)
            await { it?.sets == listOf(entry("65", 6)) }

            recorder.updateExercise(id, form("胸のプレス", loadTypes = setOf(LoadType.Bodyweight)))
            await { it?.exercise?.name == "胸のプレス" && it.exercise.loadTypes == listOf(LoadType.Bodyweight) }

            recorder.deleteExercise(id)
            await { it == null }
        } finally {
            scope.cancel()
        }
        Unit
    }

    @Test
    fun `保存が戻ったらデータベースを開き直してもセットがある`() = runBlocking {
        val name = "workout-recorder-test.db"
        context.deleteDatabase(name)
        fun open() = Room.databaseBuilder<WorkoutDatabase>(context, name).configured().build()

        val first = open()
        val before = recorderOn(first)
        val id = before.exercises(Muscle.Chest).first().first { it.exercise.name == "ベンチプレス" }.exercise.id
        before.saveSet(id, entry("60", 8))
        first.close()

        val second = open()
        try {
            assertEquals(entry("60", 8), recorderOn(second).todaySets(id).first().single().entry)
        } finally {
            second.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun `保存の途中で呼び出し元を取り消しても、コミットと反映の依頼は行われる`() = runBlocking {
        val id = benchPress()
        val caller = launch(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) { recorder.saveSet(id, entry("60", 8)) }
        caller.cancelAndJoin()
        assertEquals(1, recorder.todaySets(id).first().size)
        assertEquals(1, syncRequests)
    }

    @Test
    fun `日付が変わると今日のセットが空になり、前回が昨日になる`() = runBlocking {
        val scheduler = TestCoroutineScheduler()
        val start = Instant.parse("2026-10-31T23:59:00Z")
        val recorder = WorkoutRecorder(
            db = db,
            clock = WallClock(object : Clock { override fun now() = start + scheduler.currentTime.milliseconds }) { TimeZone.UTC },
            enqueueSync = {},
            auth = GoogleAuth(context),
        )
        val id = benchPress()
        recorder.saveSet(id, entry("60", 8))

        val sets = MutableStateFlow<List<WorkoutSet>?>(null)
        val previous = MutableStateFlow<Previous?>(null)
        val scope = CoroutineScope(UnconfinedTestDispatcher(scheduler))
        scope.launch { recorder.todaySets(id).collect { sets.value = it } }
        scope.launch { recorder.previous(id).collect { previous.value = it } }
        try {
            withTimeout(5.seconds) { sets.first { it?.size == 1 } }
            assertNull(previous.value)

            scheduler.advanceTimeBy(2.minutes)
            scheduler.runCurrent()

            withTimeout(5.seconds) { sets.first { it?.isEmpty() == true } }
            assertEquals(LocalDate(2026, 10, 31), assertNotNull(withTimeout(5.seconds) { previous.first { it != null } }).day)
        } finally {
            scope.cancel()
        }
    }
}
