package com.github.mikan.workout.ui.home

import androidx.compose.ui.geometry.Offset
import com.github.mikan.workout.recorder.Muscle
import kotlin.test.Test
import kotlin.test.assertEquals

class BodyMapTest {
  @Test
  fun `正面と背面で出る筋肉が分かれ、すべての筋肉がどちらかに出る`() {
    assertEquals(
      setOf(Muscle.Shoulder, Muscle.Chest, Muscle.Biceps, Muscle.Forearm, Muscle.Abs, Muscle.Quads, Muscle.Calves),
      musclesOn(BodySide.Front).toSet(),
    )
    assertEquals(
      setOf(Muscle.Shoulder, Muscle.Back, Muscle.Triceps, Muscle.Forearm, Muscle.Glutes, Muscle.Hamstrings, Muscle.Calves),
      musclesOn(BodySide.Back).toSet(),
    )
    assertEquals(Muscle.entries.toSet(), (musclesOn(BodySide.Front) + musclesOn(BodySide.Back)).toSet())
  }

  @Test
  fun `正面のタップは見えている筋肉の位置で解決する`() {
    val taps = mapOf(
      Offset(50f, 118f) to Muscle.Shoulder,
      Offset(85f, 128f) to Muscle.Chest,
      Offset(131f, 128f) to Muscle.Chest,
      Offset(41f, 181f) to Muscle.Biceps,
      Offset(183f, 245f) to Muscle.Forearm,
      Offset(108f, 205f) to Muscle.Abs,
      Offset(134f, 320f) to Muscle.Quads,
      Offset(78f, 450f) to Muscle.Calves,
    )
    taps.forEach { (point, muscle) -> assertEquals(muscle, nearestMuscle(BodySide.Front, point), "$point") }
  }

  @Test
  fun `背面のタップは背面の筋肉にだけ解決する`() {
    val taps = mapOf(
      Offset(108f, 105f) to Muscle.Back,
      Offset(131f, 160f) to Muscle.Back,
      Offset(41f, 181f) to Muscle.Triceps,
      Offset(84f, 268f) to Muscle.Glutes,
      Offset(134f, 350f) to Muscle.Hamstrings,
    )
    taps.forEach { (point, muscle) -> assertEquals(muscle, nearestMuscle(BodySide.Back, point), "$point") }
  }

  @Test
  fun `筋肉の外を押しても最も近い筋肉になる`() {
    assertEquals(Muscle.Forearm, nearestMuscle(BodySide.Front, Offset(0f, 280f)))
    assertEquals(Muscle.Calves, nearestMuscle(BodySide.Front, Offset(70f, 556f)))
  }
}
