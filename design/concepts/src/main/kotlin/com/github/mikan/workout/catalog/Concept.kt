package com.github.mikan.workout.catalog

import androidx.compose.runtime.Composable

/** 1 つの案。タイトルは一覧に出し、開いている案を見分けるのにも使うので、重ねない */
interface Concept {
  val title: String

  @Composable fun Content()
}
