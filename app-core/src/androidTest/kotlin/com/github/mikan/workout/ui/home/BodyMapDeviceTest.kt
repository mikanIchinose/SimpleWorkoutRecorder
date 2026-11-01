package com.github.mikan.workout.ui.home

import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import com.github.mikan.workout.recorder.Muscle
import com.github.mikan.workout.theme.WorkoutTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule

class BodyMapDeviceTest {
  @get:Rule val rule = createComposeRule()

  private val tapped = mutableListOf<Muscle>()

  private fun show(side: BodySide) = rule.setContent {
    WorkoutTheme { BodyMap(side, emptySet(), { tapped += it }, Modifier.height(556.dp)) }
  }

  @Test
  fun 正面の筋肉は読み上げの名前で押せる() {
    show(BodySide.Front)

    musclesOn(BodySide.Front).forEach {
      rule.onNodeWithContentDescription(it.label).performSemanticsAction(SemanticsActions.OnClick)
    }

    assertEquals(musclesOn(BodySide.Front), tapped)
  }

  @Test
  fun 背面には背面の筋肉の名前だけがある() {
    show(BodySide.Back)

    rule.onNodeWithContentDescription(Muscle.Back.label).assertExists()
    rule.onNodeWithContentDescription(Muscle.Chest.label).assertDoesNotExist()
  }

  @Test
  fun 指で押した位置が絵の倍率に合わせて筋肉へ解決する() {
    show(BodySide.Front)

    rule.onRoot().performTouchInput {
      val unit = width / 216f
      click(Offset(85f, 128f) * unit)
    }

    rule.runOnIdle { assertEquals(listOf(Muscle.Chest), tapped) }
  }

  @Test
  fun 切り替えの途中も筋肉の名前は片面分だけで_終わると新しい面になる() {
    var side by mutableStateOf(BodySide.Front)
    rule.setContent {
      WorkoutTheme { BodyMap(side, emptySet(), { tapped += it }, Modifier.height(556.dp)) }
    }
    rule.mainClock.autoAdvance = false

    rule.runOnIdle { side = BodySide.Back }
    rule.mainClock.advanceTimeByFrame()
    rule.onNodeWithContentDescription(Muscle.Chest.label).assertExists()
    repeat(30) {
      rule.onAllNodesWithContentDescription(Muscle.Shoulder.label).assertCountEquals(1)
      rule.mainClock.advanceTimeByFrame()
    }

    rule.onNodeWithContentDescription(Muscle.Back.label).assertExists()
    rule.onNodeWithContentDescription(Muscle.Chest.label).assertDoesNotExist()
  }

  @Test
  fun 切り替えた直後に押しても筋肉は選ばれない() {
    var side by mutableStateOf(BodySide.Front)
    rule.setContent {
      WorkoutTheme { BodyMap(side, emptySet(), { tapped += it }, Modifier.height(556.dp)) }
    }
    rule.mainClock.autoAdvance = false

    rule.runOnIdle { side = BodySide.Back }
    rule.mainClock.advanceTimeByFrame()
    rule.onRoot().performTouchInput {
      val unit = width / 216f
      down(Offset(85f, 128f) * unit)
      up()
    }
    rule.mainClock.advanceTimeByFrame()

    rule.runOnIdle { assertEquals(emptyList(), tapped) }
  }
}
