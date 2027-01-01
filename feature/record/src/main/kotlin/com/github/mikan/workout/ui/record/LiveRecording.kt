package com.github.mikan.workout.ui.record

import android.content.Context
import android.database.SQLException
import android.os.SystemClock
import android.util.Log
import androidx.core.content.edit
import com.github.mikan.workout.recorder.ExerciseId
import com.github.mikan.workout.recorder.ExerciseToday
import com.github.mikan.workout.recorder.WorkoutRecorder
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/**
 * 記録中の通知。入力画面を開くと出て、閉じると消える。アプリを閉じても残る。
 * 全部を main スレッドで動かすので、閉じた後に古い内容が出直さない
 */
class LiveRecording internal constructor(
  private val recorder: WorkoutRecorder,
  private val store: RecordingStore,
  private val notification: RecordingNotification,
) {
  internal val scope = MainScope()
  private var updates: Job? = null
  private var repeating = false
  private var repeatedAt = -REPEAT_INTERVAL_MILLIS

  /** 保存に失敗したときの内容。今日のセットが変わるまで失敗を出し続ける */
  private var failedOn: ExerciseToday? = null

  /** 通知から保存した後に呼ぶ。画面がないと、ほかに保存を知る相手がいない */
  var onRepeated: suspend () -> Unit = {}

  internal val allowed: Boolean get() = notification.allowed

  /** 許可の確認を出したことがあるか。一度断られると、次からは確認が出ないことがある */
  internal var askedPermission: Boolean by store::askedPermission

  fun open(id: ExerciseId) {
    failedOn = null
    store.recording = Recording(id)
    refresh()
  }

  fun close() {
    updates?.cancel()
    store.recording = null
    notification.cancel()
  }

  /** プロセスの起動時に、残っている通知の更新を再開する */
  fun resume() {
    if (notification.shownTitle != null) refresh()
  }

  /** 購読し直して今の日付と許可に合わせる */
  fun refresh() {
    updates?.cancel()
    val recording = store.recording ?: return
    updates = scope.launch {
      try {
        recorder.exerciseToday(recording.exerciseId).collect(::show)
      } catch (e: SQLException) {
        Log.w("LiveRecording", e)
      }
    }
  }

  /** 日付が変わる前に消え、設定で通知を切られたのでもなければ、横に払われた */
  internal fun removed(beforeNextDay: Boolean) {
    val recording = store.recording ?: return
    if (beforeNextDay && notification.allowed) store.recording = recording.copy(swipedAway = true)
    refresh()
  }

  internal suspend fun repeatLastSet() {
    val id = store.recording?.exerciseId ?: return
    if (repeating || SystemClock.elapsedRealtime() - repeatedAt < REPEAT_INTERVAL_MILLIS) return
    repeating = true
    var record: ExerciseToday? = null
    try {
      record = recorder.exerciseToday(id).first()
      val entry = record?.repeatable
      if (entry != null) {
        recorder.saveSet(id, entry)
        repeatedAt = SystemClock.elapsedRealtime()
        scope.launch { onRepeated() }
        record = recorder.exerciseToday(id).first()
      }
      show(record)
    } catch (e: SQLException) {
      Log.w("LiveRecording", e)
      failedOn = record
      record?.let(::show) ?: showUnreadable(id)
    } finally {
      repeating = false
    }
  }

  private fun show(record: ExerciseToday?) {
    val recording = store.recording ?: return
    if (record == null) return close()
    val content = recording.content(record, saveFailed = record == failedOn)
    if (content == null) return notification.cancel()
    notification.show(content, recorder.untilNextDay())
    store.recording = recording.copy(shownOn = record.today)
  }

  private fun showUnreadable(id: ExerciseId) {
    val title = notification.shownTitle ?: return
    val content = RecordingContent(id, title, sets = emptyList(), statusText = null, canRepeat = true, saveFailed = true)
    notification.show(content, recorder.untilNextDay())
  }

  companion object {
    private const val REPEAT_INTERVAL_MILLIS = 800L
    private var instance: LiveRecording? = null

    /** プロセスで1個 */
    @Synchronized
    fun get(context: Context): LiveRecording =
      instance ?: context.applicationContext.let {
        LiveRecording(WorkoutRecorder.get(it), RecordingStore(it), AndroidRecordingNotification(it))
      }.also { instance = it }
  }
}

internal class RecordingStore(context: Context) {
  private val prefs = context.getSharedPreferences("live_recording", Context.MODE_PRIVATE)

  var recording: Recording?
    get() {
      if (!prefs.contains(EXERCISE_ID)) return null
      return Recording(
        exerciseId = ExerciseId(prefs.getLong(EXERCISE_ID, 0)),
        shownOn = prefs.getString(SHOWN_ON, null)?.let(LocalDate::parse),
        swipedAway = prefs.getBoolean(SWIPED_AWAY, false),
      )
    }
    set(value) = prefs.edit {
      if (value == null) {
        remove(EXERCISE_ID)
      } else {
        putLong(EXERCISE_ID, value.exerciseId.value)
        putString(SHOWN_ON, value.shownOn?.toString())
        putBoolean(SWIPED_AWAY, value.swipedAway)
      }
    }

  var askedPermission: Boolean
    get() = prefs.getBoolean(ASKED_PERMISSION, false)
    set(value) = prefs.edit { putBoolean(ASKED_PERMISSION, value) }

  private companion object {
    const val ASKED_PERMISSION = "asked_permission"
    const val EXERCISE_ID = "exercise_id"
    const val SHOWN_ON = "shown_on"
    const val SWIPED_AWAY = "swiped_away"
  }
}
