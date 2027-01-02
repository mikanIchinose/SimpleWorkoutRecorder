package com.github.mikan.workout.ui.record

import android.content.Context
import android.database.SQLException
import android.os.SystemClock
import android.util.Log
import androidx.core.content.edit
import com.github.mikan.workout.recorder.ExerciseId
import com.github.mikan.workout.recorder.ExerciseToday
import com.github.mikan.workout.recorder.SetEntry
import com.github.mikan.workout.recorder.WorkoutRecorder
import kotlin.time.Duration
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** 全部を main スレッドで動かすので、閉じた後に古い内容が出直さない */
class LiveRecording internal constructor(
  private val exerciseToday: (ExerciseId) -> Flow<ExerciseToday?>,
  private val saveSet: suspend (ExerciseId, SetEntry) -> Unit,
  private val untilNextDay: () -> Duration,
  private val store: RecordingStore,
  private val notification: RecordingNotification,
) {
  internal val scope = MainScope()
  private var updates: Job? = null
  private var repeating = false
  private var repeatedAt = -REPEAT_INTERVAL_MILLIS

  private var failedOn: ExerciseToday? = null

  /** 通知から保存した後に呼ぶ。画面がないと、ほかに保存を知る相手がいない */
  var onRepeated: suspend () -> Unit = {}

  internal val allowed: Boolean get() = notification.allowed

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

  fun resume() {
    if (notification.shownTitle != null) refresh()
  }

  /** 購読し直して今の日付と許可に合わせる */
  fun refresh() {
    updates?.cancel()
    val recording = store.recording ?: return
    updates = scope.launch {
      try {
        exerciseToday(recording.exerciseId).collect { show(recording.exerciseId, it) }
      } catch (e: SQLException) {
        Log.w("LiveRecording", e)
      }
    }
  }

  internal fun removed(id: ExerciseId, beforeNextDay: Boolean) {
    val recording = store.recording?.takeIf { it.exerciseId == id } ?: return
    if (beforeNextDay && notification.allowed) store.recording = recording.copy(swipedAway = true)
    refresh()
  }

  internal suspend fun repeatLastSet(id: ExerciseId) {
    if (store.recording?.exerciseId != id) return
    if (repeating || SystemClock.elapsedRealtime() - repeatedAt < REPEAT_INTERVAL_MILLIS) return
    repeating = true
    var saved = false
    var record: ExerciseToday? = null
    try {
      record = exerciseToday(id).first()
      val entry = record?.repeatable
      if (entry != null) {
        saveSet(id, entry)
        saved = true
        repeatedAt = SystemClock.elapsedRealtime()
        val expected = record.copy(sets = record.sets + entry)
        record = exerciseToday(id).catch { e ->
          if (e !is SQLException) throw e
          Log.w("LiveRecording", e)
          emit(expected)
        }.first()
      }
      show(id, record)
    } catch (e: SQLException) {
      Log.w("LiveRecording", e)
      failedOn = record
      if (record != null) show(id, record) else showUnreadable(id)
    } finally {
      repeating = false
    }
    if (saved) onRepeated()
  }

  /** 読み書きを待つ間に別の種目が開かれていたら、何もしない */
  private fun show(id: ExerciseId, record: ExerciseToday?) {
    val recording = store.recording?.takeIf { it.exerciseId == id } ?: return
    if (record == null) return close()
    if (record != failedOn) failedOn = null
    val content = recording.content(record, saveFailed = failedOn != null)
    if (content == null) return notification.cancel()
    notification.show(content, untilNextDay())
    store.recording = recording.copy(shownOn = record.today)
  }

  private fun showUnreadable(id: ExerciseId) {
    if (store.recording?.exerciseId != id) return
    val title = notification.shownTitle ?: return
    val content = RecordingContent(id, title, sets = emptyList(), statusText = null, canRepeat = true, saveFailed = true)
    notification.show(content, untilNextDay())
  }

  companion object {
    private const val REPEAT_INTERVAL_MILLIS = 800L
    private var instance: LiveRecording? = null

    @Synchronized
    fun get(context: Context): LiveRecording =
      instance ?: context.applicationContext.let {
        val recorder = WorkoutRecorder.get(it)
        LiveRecording(
          exerciseToday = recorder::exerciseToday,
          saveSet = recorder::saveSet,
          untilNextDay = recorder::untilNextDay,
          store = RecordingStore(it),
          notification = AndroidRecordingNotification(it),
        )
      }.also { instance = it }
  }
}

internal class RecordingStore(context: Context) {
  private val prefs = context.getSharedPreferences("live_recording", Context.MODE_PRIVATE)
  private val installedAt = context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime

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

  /** 入れ直すと許可は外れるのに、自動バックアップは前の値を戻す。見分けるため、インストールした時刻で覚える */
  var askedPermission: Boolean
    get() = prefs.getLong(ASKED_IN_INSTALL, 0) == installedAt
    set(value) = prefs.edit { if (value) putLong(ASKED_IN_INSTALL, installedAt) else remove(ASKED_IN_INSTALL) }

  private companion object {
    const val ASKED_IN_INSTALL = "asked_in_install"
    const val EXERCISE_ID = "exercise_id"
    const val SHOWN_ON = "shown_on"
    const val SWIPED_AWAY = "swiped_away"
  }
}
