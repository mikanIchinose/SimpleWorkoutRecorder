package com.github.mikan.workout.catalog.concepts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class LiveRecordingReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != LiveRecordingNotifier.ACTION_SAVE_SAME) return
    val token = intent.getIntExtra(LiveRecordingNotifier.EXTRA_SAVE_TOKEN, -1)
    val saved = LiveRecordingStore.saveSameFromNotification(context, token)
    Log.i(TAG, "notification save token=$token saved=${saved?.label()} count=${LiveRecordingStore.sets(context).size}")
    LiveRecordingNotifier.sync(context)
  }

  companion object {
    const val TAG = "LiveRecording"
  }
}
