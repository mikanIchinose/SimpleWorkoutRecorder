package com.github.mikan.workout

import com.github.mikan.workout.ui.record.RECORDING_ACTIVITY
import com.github.mikan.workout.widget.MAIN_ACTIVITY
import kotlin.test.Test
import kotlin.test.assertEquals

class MainActivityNameTest {
  @Test fun `ウィジェットが開く画面の名前は MainActivity と一致する`() = assertEquals(MainActivity::class.java.name, MAIN_ACTIVITY)

  @Test fun `記録中の通知が開く画面の名前は MainActivity と一致する`() = assertEquals(MainActivity::class.java.name, RECORDING_ACTIVITY)
}
