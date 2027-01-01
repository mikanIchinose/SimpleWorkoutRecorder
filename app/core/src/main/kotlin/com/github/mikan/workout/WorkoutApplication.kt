package com.github.mikan.workout

import android.app.Application
import com.github.mikan.workout.ui.record.LiveRecording
import com.github.mikan.workout.widget.updateWorkoutWidgets

class WorkoutApplication : Application() {
  override fun onCreate() {
    super.onCreate()
    val live = LiveRecording.get(this)
    live.onRepeated = { updateWorkoutWidgets(this) }
    live.resume()
  }
}
