package com.github.mikan.workout.ui.record

import kotlin.time.Duration
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeNotification(override var allowed: Boolean = true) : RecordingNotification {
  val content = MutableStateFlow<RecordingContent?>(null)
  override val shownTitle get() = content.value?.exerciseName

  override fun show(content: RecordingContent, untilNextDay: Duration) {
    if (allowed) this.content.value = content
  }

  override fun cancel() {
    content.value = null
  }
}
