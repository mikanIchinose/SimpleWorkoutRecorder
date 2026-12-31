package com.github.mikan.workout.catalog.concepts

import android.content.Context
import android.content.SharedPreferences
import com.github.mikan.workout.recorder.EntryDraft
import com.github.mikan.workout.recorder.LoadType
import com.github.mikan.workout.recorder.SetEntry
import com.github.mikan.workout.recorder.SetLoad
import com.github.mikan.workout.ui.label

internal enum class PermissionTiming(val id: String, val label: String) {
  AfterFirstSave("after_first_save", "最初のセットの保存直後"),
  FirstLeave("first_leave", "記録中に初めてアプリを離れたとき"),
  OpenInput("open_input", "入力画面を開いたとき"),
  ;

  companion object {
    fun from(id: String?) = entries.find { it.id == id } ?: AfterFirstSave
  }
}

/** 許可前の説明。数秒で消える版と、操作するまで残る版を比べる */
internal enum class ExplainDismiss(val id: String, val label: String) {
  Stay("stay", "説明は消えない"),
  Auto("auto", "説明は4秒で消える"),
  ;

  companion object {
    fun from(id: String?) = entries.find { it.id == id } ?: Stay
  }
}

internal data class SavedSet(val loadType: LoadType, val kgText: String?, val reps: Int) {
  fun label(): String = when (loadType) {
    LoadType.Bodyweight -> "自重 ${reps}回"
    LoadType.Load -> "負荷 ${kgText}kg × ${reps}回"
    LoadType.Assist -> "アシスト ${kgText}kg × ${reps}回"
  }
}

/** カタログ試作の仮データ。本体の DB には触れない */
internal object LiveRecordingStore {
  const val PREFS = "live_recording_concept"
  const val EXERCISE = "ベンチプレス"
  val USABLE = listOf(LoadType.Load)

  private const val KEY_OPEN = "input_open"
  private const val KEY_TIMING = "timing"
  private const val KEY_EXPLAIN_DISMISS = "explain_dismiss"
  private const val KEY_LOAD = "load"
  private const val KEY_KG = "kg"
  private const val KEY_REPS = "reps"
  private const val KEY_SETS = "sets"
  private const val KEY_ASKED = "asked"
  private const val KEY_DENIED = "denied"
  private const val KEY_SAVE_TOKEN = "save_token"
  private const val KEY_LAST_SAVE_AT = "last_save_at"
  private const val KEY_LAST_SAVE_SOURCE = "last_save_source"
  private const val KEY_LAST_NOTIFY_SAVE_AT = "last_notify_save_at"

  /** 「同じ内容で記録」の短い間の2回目を無視する時間。試作の初期値 */
  const val NOTIFY_SAVE_IGNORE_MS = 800L
  const val EXPLAIN_AUTO_DISMISS_MS = 4_000L
  const val EXPLAIN_SLIDE_MS = 280

  fun prefs(context: Context): SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  fun timing(context: Context) = PermissionTiming.from(prefs(context).getString(KEY_TIMING, null))

  fun setTiming(context: Context, timing: PermissionTiming) {
    prefs(context).edit().putString(KEY_TIMING, timing.id).apply()
  }

  fun explainDismiss(context: Context) = ExplainDismiss.from(prefs(context).getString(KEY_EXPLAIN_DISMISS, null))

  fun setExplainDismiss(context: Context, dismiss: ExplainDismiss) {
    prefs(context).edit().putString(KEY_EXPLAIN_DISMISS, dismiss.id).apply()
  }

  fun inputOpen(context: Context) = prefs(context).getBoolean(KEY_OPEN, false)

  fun setInputOpen(context: Context, open: Boolean) {
    prefs(context).edit().putBoolean(KEY_OPEN, open).apply()
  }

  fun asked(context: Context) = prefs(context).getBoolean(KEY_ASKED, false)

  fun denied(context: Context) = prefs(context).getBoolean(KEY_DENIED, false)

  fun markAsked(context: Context, denied: Boolean) {
    prefs(context).edit().putBoolean(KEY_ASKED, true).putBoolean(KEY_DENIED, denied).apply()
  }

  fun draft(context: Context): EntryDraft {
    val p = prefs(context)
    return EntryDraft(
      usable = USABLE,
      loadType = LoadType.valueOf(p.getString(KEY_LOAD, LoadType.Load.name)!!),
      kgText = p.getString(KEY_KG, "40")!!,
      repsText = p.getString(KEY_REPS, "10")!!,
    )
  }

  fun setDraft(context: Context, draft: EntryDraft) {
    prefs(context).edit()
      .putString(KEY_LOAD, draft.loadType.name)
      .putString(KEY_KG, draft.kgText)
      .putString(KEY_REPS, draft.repsText)
      .apply()
  }

  fun sets(context: Context): List<SavedSet> {
    val raw = prefs(context).getString(KEY_SETS, "") ?: ""
    if (raw.isBlank()) return emptyList()
    return raw.split('\n').mapNotNull { line ->
      val parts = line.split('|')
      if (parts.size != 3) return@mapNotNull null
      SavedSet(LoadType.valueOf(parts[0]), parts[1].ifBlank { null }, parts[2].toInt())
    }
  }

  fun nextSetNumber(context: Context) = sets(context).size + 1

  fun nextLabel(context: Context): String {
    val entry = draft(context).toEntry() ?: return "入力が不正"
    return entry.label()
  }

  fun saveFromDraft(context: Context, source: String): SavedSet? {
    val entry = draft(context).toEntry() ?: return null
    return append(context, entry, source)
  }

  /**
   * 通知の「同じ内容で記録」。同じ通知の連打は、保存トークンが同じなら 1 回だけ通す。
   * 戻り値: 保存したセット。二重なら null で、呼び出し側は件数を増やさない。
   */
  @Synchronized
  fun saveSameFromNotification(context: Context, token: Int): SavedSet? {
    val p = prefs(context)
    if (!p.getBoolean(KEY_OPEN, false)) return null
    val now = System.currentTimeMillis()
    val lastNotify = p.getLong(KEY_LAST_NOTIFY_SAVE_AT, 0L)
    if (lastNotify > 0L && now - lastNotify < NOTIFY_SAVE_IGNORE_MS) return null
    if (token != saveToken(context)) return null
    val saved = saveFromDraft(context, "notification") ?: return null
    p.edit()
      .putInt(KEY_SAVE_TOKEN, token + 1)
      .putLong(KEY_LAST_NOTIFY_SAVE_AT, now)
      .apply()
    return saved
  }

  fun saveToken(context: Context) = prefs(context).getInt(KEY_SAVE_TOKEN, 1).let { if (it == 0) 1 else it }

  fun lastSaveAt(context: Context) = prefs(context).getLong(KEY_LAST_SAVE_AT, 0L)

  fun lastSaveSource(context: Context) = prefs(context).getString(KEY_LAST_SAVE_SOURCE, "") ?: ""

  fun resetSession(context: Context) {
    prefs(context).edit()
      .putBoolean(KEY_OPEN, false)
      .putString(KEY_LOAD, LoadType.Load.name)
      .putString(KEY_KG, "40")
      .putString(KEY_REPS, "10")
      .putString(KEY_SETS, "Load|40|10")
      .putBoolean(KEY_ASKED, false)
      .putBoolean(KEY_DENIED, false)
      .putInt(KEY_SAVE_TOKEN, 1)
      .putLong(KEY_LAST_SAVE_AT, 0L)
      .putString(KEY_LAST_SAVE_SOURCE, "")
      .putLong(KEY_LAST_NOTIFY_SAVE_AT, 0L)
      .apply()
  }

  private fun append(context: Context, entry: SetEntry, source: String): SavedSet {
    val loadType = when (entry.load) {
      is SetLoad.Load -> LoadType.Load
      is SetLoad.Assist -> LoadType.Assist
      SetLoad.Bodyweight -> LoadType.Bodyweight
    }
    val kg = when (val load = entry.load) {
      is SetLoad.Load -> load.kg.text
      is SetLoad.Assist -> load.kg.text
      SetLoad.Bodyweight -> ""
    }
    val saved = SavedSet(loadType, kg.ifBlank { null }, entry.reps.value)
    val next = sets(context) + saved
    prefs(context).edit()
      .putString(KEY_SETS, next.joinToString("\n") { "${it.loadType.name}|${it.kgText.orEmpty()}|${it.reps}" })
      .putLong(KEY_LAST_SAVE_AT, System.currentTimeMillis())
      .putString(KEY_LAST_SAVE_SOURCE, source)
      .apply()
    return saved
  }
}
