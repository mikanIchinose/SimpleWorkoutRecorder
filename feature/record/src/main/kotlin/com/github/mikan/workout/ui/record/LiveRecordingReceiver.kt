package com.github.mikan.workout.ui.record

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import kotlinx.coroutines.launch

class LiveRecordingReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val live = LiveRecording.get(context)
    when (intent.action) {
      REPEAT -> {
        val result = goAsync()
        live.scope.launch {
          try {
            live.repeatLastSet()
          } finally {
            result.finish()
          }
        }
      }
      REMOVED -> live.removed(beforeNextDay = SystemClock.elapsedRealtime() < intent.getLongExtra(EXTRA_NEXT_DAY_AT, 0))
    }
  }

  internal companion object {
    private const val REPEAT = "com.github.mikan.workout.REPEAT_LAST_SET"
    private const val REMOVED = "com.github.mikan.workout.RECORDING_REMOVED"
    private const val EXTRA_NEXT_DAY_AT = "next_day_at"

    fun repeat(context: Context): Intent = Intent(context, LiveRecordingReceiver::class.java).setAction(REPEAT)

    /** [nextDayAt] は起動からの経過時間。時計を変えられても影響されない */
    fun removed(context: Context, nextDayAt: Long): Intent =
      Intent(context, LiveRecordingReceiver::class.java).setAction(REMOVED).putExtra(EXTRA_NEXT_DAY_AT, nextDayAt)
  }
}
