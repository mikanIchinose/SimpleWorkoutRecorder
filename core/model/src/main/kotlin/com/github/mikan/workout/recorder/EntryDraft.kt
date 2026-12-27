package com.github.mikan.workout.recorder

private const val KG_STEP_GRAMS = 2500
private const val DEFAULT_KG = "20"
private const val DEFAULT_REPS = "10"

/** 入力の下書き。入力画面と行の編集で同じ規則を使う */
data class EntryDraft(val usable: List<LoadType>, val loadType: LoadType, val kgText: String, val repsText: String) {
    /** 不正なら null。保存ボタンの有効、無効もこれで決める */
    fun toEntry(): SetEntry? {
        val reps = repsText.toIntOrNull()?.let(Reps::of) ?: return null
        val load = when (loadType) {
            LoadType.Load -> SetLoad.Load(Kg.parse(kgText) ?: return null)
            LoadType.Assist -> SetLoad.Assist(Kg.parse(kgText) ?: return null)
            LoadType.Bodyweight -> SetLoad.Bodyweight
        }
        return SetEntry(load, reps)
    }

    /** ±2.5。0 以下になるなら変えない */
    fun stepKg(direction: Int): EntryDraft {
        val current = Kg.parse(kgText) ?: return this
        val next = Kg.ofGrams(current.grams + direction * KG_STEP_GRAMS) ?: return this
        return copy(kgText = next.text)
    }

    /** ±1。1 未満になるなら変えない */
    fun stepReps(direction: Int): EntryDraft {
        val current = repsText.toIntOrNull() ?: return this
        val next = Reps.of(current + direction) ?: return this
        return copy(repsText = next.value.toString())
    }

    companion object {
        /** FR-3 */
        fun from(latest: SetEntry?, usable: List<LoadType>): EntryDraft {
            val load = latest?.load
            val latestType = when (load) {
                is SetLoad.Load -> LoadType.Load
                is SetLoad.Assist -> LoadType.Assist
                SetLoad.Bodyweight -> LoadType.Bodyweight
                null -> null
            }
            val latestKg = when (load) {
                is SetLoad.Load -> load.kg
                is SetLoad.Assist -> load.kg
                SetLoad.Bodyweight, null -> null
            }
            return EntryDraft(
                usable = usable,
                loadType = latestType?.takeIf { it in usable } ?: usable.first(),
                kgText = latestKg?.text ?: DEFAULT_KG,
                repsText = latest?.reps?.value?.toString() ?: DEFAULT_REPS,
            )
        }
    }
}
