package com.github.mikan.workout

import androidx.navigation3.runtime.NavKey
import com.github.mikan.workout.recorder.Muscle
import kotlinx.serialization.Serializable

@Serializable data object Home : NavKey

@Serializable data class Record(val exerciseId: Long) : NavKey

@Serializable data object TodaySets : NavKey

/** [exerciseId] が null なら追加で、[muscle] を選んだ状態で開く */
@Serializable data class ExerciseEdit(val exerciseId: Long? = null, val muscle: Muscle? = null) : NavKey

@Serializable data object Settings : NavKey

@Serializable data object Licenses : NavKey
