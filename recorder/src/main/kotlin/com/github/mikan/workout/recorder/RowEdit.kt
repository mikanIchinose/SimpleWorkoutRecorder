package com.github.mikan.workout.recorder

data class RowEdit(val id: RecordId, val draft: EntryDraft, val confirmingDelete: Boolean = false) {
    /** 行が一覧にないなら null(日付またぎ) */
    fun visibleIn(sets: List<WorkoutSet>): RowEdit? = takeIf { sets.any { it.id == id } }

    companion object {
        fun start(set: WorkoutSet): RowEdit = RowEdit(set.id, EntryDraft.from(set.entry, set.usableLoadTypes))
    }
}
