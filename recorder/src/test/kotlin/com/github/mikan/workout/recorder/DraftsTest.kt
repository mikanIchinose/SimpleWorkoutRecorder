package com.github.mikan.workout.recorder

import com.github.mikan.workout.recorder.LoadType.Assist
import com.github.mikan.workout.recorder.LoadType.Bodyweight
import com.github.mikan.workout.recorder.LoadType.Load
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class DraftsTest {
    private fun kg(text: String) = assertNotNull(Kg.parse(text))
    private fun reps(value: Int) = assertNotNull(Reps.of(value))
    private fun load(text: String, count: Int) = SetEntry(SetLoad.Load(kg(text)), reps(count))
    private fun draft(kgText: String, repsText: String = "8", loadType: LoadType = Load) =
        EntryDraft(listOf(Load, Assist, Bodyweight), loadType, kgText, repsText)

    private fun set(id: String, entry: SetEntry, usable: List<LoadType>) =
        WorkoutSet(RecordId(id), ExerciseId(1), "ベンチプレス", entry, usable, pending = false)

    @Test
    fun `最新のセットと同じ値から始まる`() {
        val latest = load("60", 8)
        val draft = EntryDraft.from(latest, listOf(Load, Assist))
        assertEquals(Load, draft.loadType)
        assertEquals("60", draft.kgText)
        assertEquals("8", draft.repsText)
        assertEquals(latest, draft.toEntry())
    }

    @Test
    fun `小数の重量も同じ値に戻る`() {
        val latest = SetEntry(SetLoad.Assist(kg("12.25")), reps(5))
        assertEquals(latest, EntryDraft.from(latest, listOf(Assist)).toEntry())
    }

    @Test
    fun `今は使えない負荷種別なら使える先頭に移り回数と重量は残す`() {
        val draft = EntryDraft.from(load("60", 8), listOf(Assist, Bodyweight))
        assertEquals(SetEntry(SetLoad.Assist(kg("60")), reps(8)), draft.toEntry())
    }

    @Test
    fun `自重から重量のある負荷種別に移ると重量は初期値になる`() {
        val draft = EntryDraft.from(SetEntry(SetLoad.Bodyweight, reps(12)), listOf(Load))
        assertEquals(load("20", 12), draft.toEntry())
    }

    @Test
    fun `セットがなければ先頭の負荷種別で20kg×10回`() {
        assertEquals(load("20", 10), EntryDraft.from(null, listOf(Load, Bodyweight)).toEntry())
        assertEquals(
            SetEntry(SetLoad.Bodyweight, reps(10)),
            EntryDraft.from(null, listOf(Bodyweight)).toEntry(),
        )
    }

    @Test
    fun `編集中の行が一覧から消えると編集モードも消える`() {
        val a = set("a", load("60", 8), listOf(Load))
        val b = set("b", load("60", 8), listOf(Load))
        val edit = RowEdit.start(a)
        assertEquals(edit, edit.visibleIn(listOf(a, b)))
        assertNull(edit.visibleIn(listOf(b)))
    }

    @Test
    fun `行の編集は削除確認なしで始まる`() {
        assertEquals(false, RowEdit.start(set("a", load("60", 8), listOf(Load))).confirmingDelete)
    }

    @Test
    fun `重量は0より大きく小数点以下2桁まで`() {
        assertNull(Kg.parse("0"))
        assertNull(Kg.parse("-1"))
        assertNull(Kg.parse("12.345"))
        assertNull(Kg.parse("12.340"))
        assertEquals(12250, Kg.parse("12.25")?.grams)
        assertEquals(10, Kg.parse("0.01")?.grams)
    }

    @Test
    fun `グラムからの重量も10g単位`() {
        assertEquals(10, Kg.ofGrams(10)?.grams)
        assertNull(Kg.ofGrams(5))
        assertNull(Kg.ofGrams(0))
    }

    @Test
    fun `回数は1以上`() {
        assertNull(Reps.of(0))
        assertEquals(1, Reps.of(1)?.value)
    }

    @Test
    fun `重量にならない文字列は null`() {
        listOf("", ".", "12.", ".5", "1e2", "abc", "0.00", "99999999999").forEach {
            assertNull(Kg.parse(it), it)
        }
    }

    @Test
    fun `Int に収まらない重量は切り詰めず null`() {
        // 21474836490 g は下位32ビットだけ見ると 10 g になる
        assertNull(Kg.parse("21474836.49"))
    }

    @Test
    fun `重量のステップは0以下にならない`() {
        assertEquals("2.5", draft("2.5").stepKg(-1).kgText)
        assertEquals("102.5", draft("100").stepKg(+1).kgText)
        assertEquals("2.5", draft("5").stepKg(-1).kgText)
    }

    @Test
    fun `回数のステップは1未満にならない`() {
        assertEquals("1", draft("20", repsText = "1").stepReps(-1).repsText)
        assertEquals("9", draft("20", repsText = "8").stepReps(+1).repsText)
    }

    @Test
    fun `不正な文字列ではステップしない`() {
        assertEquals("", draft("").stepKg(+1).kgText)
        assertEquals("", draft("20", repsText = "").stepReps(+1).repsText)
    }

    @Test
    fun `不正な入力では保存できない`() {
        assertNull(draft("").toEntry())
        assertNull(draft("20", repsText = "").toEntry())
        assertNull(draft("20", repsText = "0").toEntry())
    }

    @Test
    fun `自重は重量の文字列を見ない`() {
        assertEquals(
            SetEntry(SetLoad.Bodyweight, reps(8)),
            draft("", loadType = Bodyweight).toEntry(),
        )
    }

    @Test
    fun `名前が空、筋肉なし、負荷種別なしはフォームにならない`() {
        val muscles = setOf(Muscle.Chest)
        val loads = setOf(Load)
        assertNull(ExerciseDraft("", muscles, loads).toForm())
        assertNull(ExerciseDraft("  ", muscles, loads).toForm())
        assertNull(ExerciseDraft("ベンチプレス", emptySet(), loads).toForm())
        assertNull(ExerciseDraft("ベンチプレス", muscles, emptySet()).toForm())
    }

    @Test
    fun `負荷種別は宣言順に並ぶ`() {
        val form = assertNotNull(
            ExerciseDraft(" ベンチプレス ", setOf(Muscle.Chest), setOf(Bodyweight, Assist, Load)).toForm(),
        )
        assertEquals("ベンチプレス", form.name)
        assertEquals(setOf(Muscle.Chest), form.muscles)
        assertEquals(listOf(Load, Assist, Bodyweight), form.loadTypes)
    }

    @Test
    fun `種目が自重のみになったら自重が選ばれ選択肢も自重のみ`() {
        val edit = RowEdit.start(set("a", load("60", 8), listOf(Bodyweight)))
        assertEquals(Bodyweight, edit.draft.loadType)
        assertEquals(listOf(Bodyweight), edit.draft.usable)
        assertEquals(SetEntry(SetLoad.Bodyweight, reps(8)), edit.draft.toEntry())
    }

    @Test
    fun `筋肉は11部位`() {
        assertEquals(
            listOf("胸", "背中", "肩", "上腕二頭筋", "上腕三頭筋", "前腕", "腹", "臀部", "大腿四頭筋", "ハムストリング", "ふくらはぎ"),
            Muscle.entries.map { it.label },
        )
    }

    @Test
    fun `DB に保存する筋肉の name は変わらない`() {
        assertEquals(
            listOf("Chest", "Back", "Shoulder", "Biceps", "Triceps", "Forearm", "Abs", "Glutes", "Quads", "Hamstrings", "Calves"),
            Muscle.entries.map { it.name },
        )
    }
}
