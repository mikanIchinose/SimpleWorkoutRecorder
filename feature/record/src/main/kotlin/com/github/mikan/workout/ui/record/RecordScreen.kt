package com.github.mikan.workout.ui.record

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.mikan.workout.recorder.EntryDraft
import com.github.mikan.workout.recorder.LoadType
import com.github.mikan.workout.recorder.Previous
import com.github.mikan.workout.recorder.WorkoutSet
import com.github.mikan.workout.theme.DisplayFont
import com.github.mikan.workout.theme.NumberFont
import com.github.mikan.workout.ui.CloseButton
import com.github.mikan.workout.ui.NumberStepper
import com.github.mikan.workout.ui.PendingBadge
import com.github.mikan.workout.ui.SegmentedSwitch
import com.github.mikan.workout.ui.label
import kotlinx.datetime.number

private const val EXPLANATION_MILLIS = 280

@Composable
fun RecordScreen(
  viewModel: RecordViewModel,
  onClose: () -> Unit,
  live: LiveRecording = LiveRecording.get(LocalContext.current),
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val draft = state.draft
  val permission = rememberNotificationPermission(live, state.saved)

  Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
    Column(
      Modifier
        .weight(1f)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(state.exerciseName, style = TextStyle(fontFamily = DisplayFont, fontSize = 24.sp))
          Text(
            state.previous?.dayLabel() ?: "前回の記録なし",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
          )
        }
        CloseButton(onClose)
      }
      state.previous?.let { PreviousSets(it) }
      if (draft != null) {
        EntryForm(draft, viewModel::edit)
        Button(
          onClick = viewModel::save,
          enabled = state.canSave,
          modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
        ) {
          Text("${state.nextSetNumber}セット目を保存", style = MaterialTheme.typography.titleMedium)
        }
      }
      if (state.saveFailed) {
        Text("保存できませんでした", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
      }
      if (permission.prompt == PermissionPrompt.OpenSettings) PermissionGuide()
      if (state.sets.isNotEmpty()) {
        Text("今日のセット", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        state.sets.forEachIndexed { index, set -> TodaySetRow(index + 1, set) }
      }
    }
    AnimatedVisibility(
      visible = permission.prompt == PermissionPrompt.Explain,
      enter = slideInVertically(tween(EXPLANATION_MILLIS)) { it } + fadeIn(tween(EXPLANATION_MILLIS)),
      exit = slideOutVertically(tween(EXPLANATION_MILLIS)) { it } + fadeOut(tween(EXPLANATION_MILLIS)),
    ) {
      PermissionExplanation(onAllow = permission.request, onLater = permission.later)
    }
  }
}

@Composable
private fun PreviousSets(previous: Previous) {
  Column(
    Modifier
      .fillMaxWidth()
      .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
      .padding(horizontal = 14.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    previous.sets.forEachIndexed { index, entry ->
      Text(
        "${index + 1}. ${entry.label()}",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
      )
    }
  }
}

@Composable
private fun EntryForm(draft: EntryDraft, onChange: (EntryDraft) -> Unit) {
  if (draft.usable.size > 1) {
    SegmentedSwitch(draft.usable, draft.loadType, LoadType::label, { onChange(draft.copy(loadType = it)) })
  }
  if (draft.loadType != LoadType.Bodyweight) {
    NumberStepper(
      title = "重量 (kg)",
      value = draft.kgText,
      keyboardType = KeyboardType.Decimal,
      decrementLabel = "−2.5",
      incrementLabel = "+2.5",
      onValueChange = { onChange(draft.copy(kgText = it)) },
      onStep = { onChange(draft.stepKg(it)) },
      height = 64.dp,
      sideWidth = 84.dp,
      valueSize = 38.sp,
      sideSize = 20.sp,
    )
  }
  NumberStepper(
    title = "回数",
    value = draft.repsText,
    keyboardType = KeyboardType.Number,
    decrementLabel = "−1",
    incrementLabel = "+1",
    onValueChange = { onChange(draft.copy(repsText = it)) },
    onStep = { onChange(draft.stepReps(it)) },
    height = 64.dp,
    sideWidth = 84.dp,
    valueSize = 38.sp,
    sideSize = 20.sp,
  )
}

@Composable
private fun TodaySetRow(number: Int, set: WorkoutSet) {
  Row(
    Modifier
      .fillMaxWidth()
      .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
      .padding(horizontal = 14.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text("$number", color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = NumberFont, fontSize = 18.sp))
    Text(set.entry.label(), Modifier.weight(1f))
    if (set.pending) PendingBadge()
  }
}

internal fun Previous.dayLabel(): String = "前回 ${day.month.number}/${day.day}"
