package com.github.mikan.workout

import androidx.navigation3.runtime.NavKey
import com.github.mikan.workout.recorder.ExerciseId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OpenRecordTest {
  @Test
  fun `種目の入力画面が開いていれば、二重に開かない`() {
    val backStack = mutableListOf<NavKey>(Home, Record(1))
    assertFalse(backStack.openRecord(ExerciseId(1)))
    assertEquals(listOf(Home, Record(1)), backStack)
  }

  @Test
  fun `別の種目の入力画面が開いていれば、置き換える`() {
    val backStack = mutableListOf<NavKey>(Home, Record(1))
    assertTrue(backStack.openRecord(ExerciseId(2)))
    assertEquals(listOf(Home, Record(2)), backStack)
  }
}
