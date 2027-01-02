package com.github.mikan.workout.ui.record

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.github.mikan.workout.recorder.ExerciseId
import kotlinx.coroutines.launch

class LiveRecordingReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val live = LiveRecording.get(context)
    val id = intent.recordingExerciseId ?: return
    when (intent.action) {
      REPEAT -> {
        val result = goAsync()
        live.scope.launch {
          try {
            live.repeatLastSet(id)
          } finally {
            result.finish()
          }
        }
      }
      REMOVED ->
        live.removed(id, beforeNextDay = SystemClock.elapsedRealtime() < intent.getLongExtra(EXTRA_NEXT_DAY_AT, 0))
    }
  }

  internal companion object {
    private const val REPEAT = "com.github.mikan.workout.REPEAT_LAST_SET"
    private const val REMOVED = "com.github.mikan.workout.RECORDING_REMOVED"
    private const val EXTRA_NEXT_DAY_AT = "next_day_at"

    fun repeat(context: Context, id: ExerciseId): Intent = intent(context, REPEAT, id)

    /** [nextDayAt] は起動からの経過時間。時計を変えられても影響されない */
    fun removed(context: Context, id: ExerciseId, nextDayAt: Long): Intent =
      intent(context, REMOVED, id).putExtra(EXTRA_NEXT_DAY_AT, nextDayAt)

    private fun intent(context: Context, action: String, id: ExerciseId) =
      Intent(context, LiveRecordingReceiver::class.java).setAction(action).putExtra(EXTRA_EXERCISE_ID, id.value)
  }
}
