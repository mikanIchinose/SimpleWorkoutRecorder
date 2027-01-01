package com.github.mikan.workout.catalog

import androidx.compose.runtime.Composable

/** 1 つの案。タイトルは一覧に出し、開いている案を見分けるのにも使うので、重ねない */
interface Concept {
  val title: String

  /** 記録画面のように、カタログの題名と戻るを付けずに全画面で出す */
  val fullscreen: Boolean get() = false

  @Composable fun Content()
}
