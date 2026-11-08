package com.github.mikan.workout.recorder

data class ExerciseDraft(val name: String, val muscles: Set<Muscle>, val loadTypes: Set<LoadType>) {
    /** 名前が空、筋肉なし、負荷種別なしは null(FR-10) */
    fun toForm(): ExerciseForm? {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || muscles.isEmpty() || loadTypes.isEmpty()) return null
        return ExerciseForm(trimmed, muscles, LoadType.entries.filter { it in loadTypes })
    }
}
