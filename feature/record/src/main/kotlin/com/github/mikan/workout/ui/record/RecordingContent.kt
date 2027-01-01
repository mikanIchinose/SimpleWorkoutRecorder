package com.github.mikan.workout.ui.record

import com.github.mikan.workout.recorder.ExerciseId
import com.github.mikan.workout.recorder.ExerciseToday
import com.github.mikan.workout.recorder.SetEntry
import com.github.mikan.workout.recorder.SetLoad
import com.github.mikan.workout.ui.label
import kotlinx.datetime.LocalDate

/** 入力画面を開いてから閉じるまで。アプリを閉じても通知は残るので、プロセスの外に保存する */
internal data class Recording(
  val exerciseId: ExerciseId,
  /** 通知を最後に出した日。まだ出していなければ null */
  val shownOn: LocalDate? = null,
  val swipedAway: Boolean = false,
)

internal data class RecordingContent(
  val exerciseId: ExerciseId,
  val exerciseName: String,
  /** 保存順。古いセットは省く */
  val sets: List<String>,
  val statusText: String?,
  val canRepeat: Boolean,
  val saveFailed: Boolean,
) {
  private val lines = (if (saveFailed) sets + "保存できませんでした" else sets).ifEmpty { listOf("まだ記録がありません") }
  val text: String get() = lines.last()
  val expandedText: String get() = lines.takeLast(MAX_LINES).joinToString("\n")
}

/** 通知を出さないなら null */
internal fun Recording.content(record: ExerciseToday, saveFailed: Boolean): RecordingContent? {
  val removedByDate = shownOn != null && shownOn != record.today && record.sets.isEmpty()
  if (swipedAway || removedByDate) return null
  return RecordingContent(
    exerciseId = exerciseId,
    exerciseName = record.exercise.name,
    sets = record.sets.mapIndexed { index, set -> "${index + 1}セット: ${set.label()}" }.takeLast(MAX_LINES),
    statusText = record.sets.lastOrNull()?.statusText(),
    canRepeat = record.repeatable != null,
    saveFailed = saveFailed,
  )
}

/** 「同じ内容で記録」で保存する内容 */
internal val ExerciseToday.repeatable: SetEntry?
  get() = sets.lastOrNull()?.takeIf { it.load.type in exercise.loadTypes }

private fun SetEntry.statusText() = when (val load = load) {
  is SetLoad.Load -> "${load.kg.text}×${reps.value}"
  is SetLoad.Assist -> "${load.kg.text}×${reps.value}"
  SetLoad.Bodyweight -> "${reps.value}回"
}

/** Live Updates は本文が4行を超えると下が切れる */
private const val MAX_LINES = 4
