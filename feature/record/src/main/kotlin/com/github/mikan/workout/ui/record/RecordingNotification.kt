package com.github.mikan.workout.ui.record

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.github.mikan.workout.feature.record.R
import com.github.mikan.workout.recorder.ExerciseId
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** MainActivity はこのモジュールを参照する側にいるので、名前で指す。app/core のテストで一致を確かめる */
const val RECORDING_ACTIVITY = "com.github.mikan.workout.MainActivity"

val Intent.recordingExerciseId: ExerciseId?
  get() = if (hasExtra(EXTRA_EXERCISE_ID)) ExerciseId(getLongExtra(EXTRA_EXERCISE_ID, 0)) else null

internal interface RecordingNotification {
  val allowed: Boolean

  val shownTitle: String?

  fun show(content: RecordingContent, untilNextDay: Duration)

  fun cancel()
}

internal class AndroidRecordingNotification(private val context: Context) : RecordingNotification {
  private val manager = context.getSystemService(NotificationManager::class.java)

  init {
    manager.createNotificationChannel(
      NotificationChannel(CHANNEL_ID, "記録中", NotificationManager.IMPORTANCE_DEFAULT).apply {
        description = "記録中の種目の、今日のセットを表示する"
        setShowBadge(false)
        // 重要度を下げると、ロック画面とステータスバーに出ない設定の端末がある
        setSound(null, null)
      },
    )
  }

  override val allowed: Boolean
    get() = manager.areNotificationsEnabled() &&
      manager.getNotificationChannel(CHANNEL_ID).importance != NotificationManager.IMPORTANCE_NONE

  override val shownTitle: String?
    get() = manager.activeNotifications.find { it.id == NOTIFICATION_ID }
      ?.notification?.extras?.getString(Notification.EXTRA_TITLE)

  override fun show(content: RecordingContent, untilNextDay: Duration) {
    val id = content.exerciseId
    val nextDayAt = SystemClock.elapsedRealtime() + untilNextDay.inWholeMilliseconds
    val builder = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_stat_recording)
      .setContentTitle(content.exerciseName)
      .setContentText(content.text)
      .setStyle(NotificationCompat.BigTextStyle().bigText(content.expandedText))
      .setShortCriticalText(content.statusText)
      .setRequestPromotedOngoing(true)
      // 13 までは、付けると横に払えなくなる
      .setOngoing(Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
      .setOnlyAlertOnce(true)
      .setShowWhen(false)
      .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
      .setCategory(NotificationCompat.CATEGORY_WORKOUT)
      .setContentIntent(openExercise(id))
      .setDeleteIntent(broadcast(id, LiveRecordingReceiver.removed(context, id, nextDayAt)))
      // 消えたときに確実に翌日になっているよう、少し遅らせる
      .setTimeoutAfter((untilNextDay + 1.seconds).inWholeMilliseconds)
    if (content.canRepeat) builder.addAction(0, "同じ内容で記録", broadcast(id, LiveRecordingReceiver.repeat(context, id)))
    manager.notify(NOTIFICATION_ID, builder.build())
  }

  override fun cancel() = manager.cancel(NOTIFICATION_ID)

  private fun openExercise(id: ExerciseId): PendingIntent {
    val intent = Intent()
      .setComponent(ComponentName(context, RECORDING_ACTIVITY))
      .putExtra(EXTRA_EXERCISE_ID, id.value)
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    return PendingIntent.getActivity(context, 0, intent, UPDATE)
  }

  /** 種目ごとに分ける。同じものを使うと、別の種目を出したときに、前の通知のボタンの中身まで変わる */
  private fun broadcast(id: ExerciseId, intent: Intent) =
    PendingIntent.getBroadcast(context, id.value.toInt(), intent, UPDATE)

  private companion object {
    const val CHANNEL_ID = "live_recording"
    const val NOTIFICATION_ID = 1
    const val UPDATE = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
  }
}

internal const val EXTRA_EXERCISE_ID = "exercise_id"
