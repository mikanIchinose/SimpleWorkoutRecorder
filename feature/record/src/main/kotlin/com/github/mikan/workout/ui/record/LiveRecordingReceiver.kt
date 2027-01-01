package com.github.mikan.workout.ui.record

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import kotlinx.coroutines.launch

/** 記録中の通知のボタンと、通知が消えたことを受ける。プロセスがなくても動く */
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

    /** [nextDayAt] は日付が変わる時刻。起動からの経過時間で渡し、時計の変更に影響されないようにする */
    fun removed(context: Context, nextDayAt: Long): Intent =
      Intent(context, LiveRecordingReceiver::class.java).setAction(REMOVED).putExtra(EXTRA_NEXT_DAY_AT, nextDayAt)
  }
}
