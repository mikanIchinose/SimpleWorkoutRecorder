package com.github.mikan.workout.catalog.concepts

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.github.mikan.workout.catalog.CatalogActivity
import com.github.mikan.workout.catalog.R

internal object LiveRecordingNotifier {
  const val CHANNEL_ID = "live_recording"
  const val NOTIFICATION_ID = 17
  const val ACTION_SAVE_SAME = "com.github.mikan.workout.catalog.SAVE_SAME"
  const val EXTRA_SAVE_TOKEN = "save_token"

  /** 開いた通知に出すセットの数。Live Updates は4行までで下が切れるので、新しい方を残す */
  private const val MAX_SET_LINES = 4

  fun ensureChannel(context: Context) {
    val manager = context.getSystemService(NotificationManager::class.java)
    val channel = NotificationChannel(CHANNEL_ID, "記録中", NotificationManager.IMPORTANCE_DEFAULT).apply {
      description = "入力画面を開いているあいだ、記録したセットを表示する"
      setShowBadge(false)
      lockscreenVisibility = Notification.VISIBILITY_PUBLIC
    }
    manager.createNotificationChannel(channel)
  }

  fun sync(context: Context) {
    ensureChannel(context)
    val manager = context.getSystemService(NotificationManager::class.java)
    if (!LiveRecordingStore.inputOpen(context) || !manager.areNotificationsEnabled()) {
      manager.cancel(NOTIFICATION_ID)
      return
    }
    manager.notify(NOTIFICATION_ID, build(context))
  }

  fun cancel(context: Context) {
    context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
  }

  private fun build(context: Context): Notification {
    val lines = LiveRecordingStore.sets(context)
      .mapIndexed { index, set -> "${index + 1}セット: ${set.label()}" }
      .ifEmpty { listOf("まだ記録がありません") }
    val title = LiveRecordingStore.EXERCISE
    val open = PendingIntent.getActivity(
      context,
      0,
      Intent(context, CatalogActivity::class.java)
        .putExtra(CatalogActivity.EXTRA_OPEN_LIVE_RECORDING, true)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val save = PendingIntent.getBroadcast(
      context,
      1,
      Intent(context, LiveRecordingReceiver::class.java)
        .setAction(ACTION_SAVE_SAME)
        .putExtra(EXTRA_SAVE_TOKEN, LiveRecordingStore.saveToken(context)),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val builder = Notification.Builder(context, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_stat_recording)
      .setContentTitle(title)
      // 閉じた通知は1行しか出ないので、最後に記録したセットを出す
      .setContentText(lines.last())
      .setStyle(Notification.BigTextStyle().bigText(lines.takeLast(MAX_SET_LINES).joinToString("\n")))
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setVisibility(Notification.VISIBILITY_PUBLIC)
      .setCategory(Notification.CATEGORY_PROGRESS)
      .setContentIntent(open)
      .setShowWhen(false)
      .addAction(Notification.Action.Builder(null, "同じ内容で記録", save).build())
    if (Build.VERSION.SDK_INT >= 36) {
      builder.setRequestPromotedOngoing(true)
      builder.setShortCriticalText(chipText(context))
    }
    return builder.build()
  }

  /** チップは短い文字だけ出る。好みの文言は未決なので、重量と回数だけ出す */
  private fun chipText(context: Context): String {
    val draft = LiveRecordingStore.draft(context)
    return if (draft.loadType == com.github.mikan.workout.recorder.LoadType.Bodyweight) {
      "${draft.repsText}回"
    } else {
      "${draft.kgText}×${draft.repsText}"
    }
  }
}
