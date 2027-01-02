package com.github.mikan.workout.recorder

import kotlinx.datetime.LocalDate

@JvmInline value class RecordId(val value: String)

@JvmInline value class ExerciseId(val value: Long)

/** 0 より大きく小数点以下2桁まで。内部はグラムの整数で、10g 単位 */
@JvmInline
value class Kg private constructor(val grams: Int) {
    /** 末尾の 0 を除いた表記。`60`、`102.5`、`12.25` */
    val text: String get() = grams.toBigDecimal().movePointLeft(3).stripTrailingZeros().toPlainString()

    companion object {
        // Android の \d は全角数字にも一致するので使わない
        private val TEXT = Regex("[0-9]+(\\.[0-9]{1,2})?")

        fun parse(text: String): Kg? {
            if (!TEXT.matches(text)) return null
            val grams = try {
                text.toBigDecimal().movePointRight(3).intValueExact()
            } catch (_: ArithmeticException) {
                return null
            }
            return ofGrams(grams)
        }

        fun ofGrams(grams: Int): Kg? = if (grams > 0 && grams % 10 == 0) Kg(grams) else null
    }
}

@JvmInline
value class Reps private constructor(val value: Int) {
    companion object {
        fun of(value: Int): Reps? = if (value >= 1) Reps(value) else null
    }
}

/** 宣言順が「使える負荷種別の先頭」を決める */
enum class LoadType { Load, Assist, Bodyweight }

/** `name` は DB に保存するので変えない */
enum class Muscle(val label: String) {
    Chest("胸"),
    Back("背中"),
    Shoulder("肩"),
    Biceps("上腕二頭筋"),
    Triceps("上腕三頭筋"),
    Forearm("前腕"),
    Abs("腹"),
    Glutes("臀部"),
    Quads("大腿四頭筋"),
    Hamstrings("ハムストリング"),
    Calves("ふくらはぎ"),
}

/** 自重に重量を持たせる表現が存在しない */
sealed interface SetLoad {
    val type: LoadType

    data class Load(val kg: Kg) : SetLoad {
        override val type get() = LoadType.Load
    }

    data class Assist(val kg: Kg) : SetLoad {
        override val type get() = LoadType.Assist
    }

    data object Bodyweight : SetLoad {
        override val type get() = LoadType.Bodyweight
    }
}

data class SetEntry(val load: SetLoad, val reps: Reps)

/** GLOSSARY の Set。kotlin.collections.Set との衝突を避ける */
data class WorkoutSet(
    val id: RecordId,
    val exerciseId: ExerciseId,
    /** 保存時の種目名 */
    val exerciseName: String,
    val entry: SetEntry,
    /** 今の種目の負荷種別(FR-11) */
    val usableLoadTypes: List<LoadType>,
    /** 導出 */
    val pending: Boolean,
)

data class Exercise(val id: ExerciseId, val name: String, val muscles: Set<Muscle>, val loadTypes: List<LoadType>)

data class ExerciseSummary(val exercise: Exercise, val previousDay: LocalDate?, val previousSetCount: Int)

data class Previous(val day: LocalDate, val sets: List<SetEntry>)

/** [sets] は [today] の分を保存順に並べる */
data class ExerciseToday(val exercise: Exercise, val today: LocalDate, val sets: List<SetEntry>)

/** [setsByDay] は先々月の1日から。[previousDay] はその範囲より古いこともある */
data class SetCalendar(val today: LocalDate, val previousDay: LocalDate?, val setsByDay: Map<LocalDate, Int>)

data class SyncStatus(val pendingCount: Int, val needsLogin: Boolean, val failed: Boolean)

class ExerciseForm internal constructor(val name: String, val muscles: Set<Muscle>, val loadTypes: List<LoadType>)

data object NameInUse
