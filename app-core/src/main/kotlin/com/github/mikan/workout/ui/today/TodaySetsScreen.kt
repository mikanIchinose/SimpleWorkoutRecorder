package com.github.mikan.workout.ui.today

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.mikan.workout.recorder.EntryDraft
import com.github.mikan.workout.recorder.LoadType
import com.github.mikan.workout.recorder.RowEdit
import com.github.mikan.workout.recorder.WorkoutSet
import com.github.mikan.workout.theme.DisplayFont
import com.github.mikan.workout.theme.NumberFont
import com.github.mikan.workout.theme.workoutColors
import com.github.mikan.workout.ui.CloseButton
import com.github.mikan.workout.ui.NumberStepper
import com.github.mikan.workout.ui.PendingBadge
import com.github.mikan.workout.ui.SegmentedSwitch
import com.github.mikan.workout.ui.label

@Composable
fun TodaySetsScreen(viewModel: TodaySetsViewModel, onClose: () -> Unit) {
  val state by viewModel.state.collectAsStateWithLifecycle()

  Column(
    Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .safeDrawingPadding()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 20.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      Text("今日のセット", Modifier.weight(1f), style = TextStyle(fontFamily = DisplayFont, fontSize = 24.sp))
      CloseButton(onClose)
    }
    if (state.sets.isEmpty()) {
      Text("まだセットがありません", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
    state.sets.forEachIndexed { index, set ->
      val edit = state.editing?.takeIf { it.id == set.id }
      SetRow(
        number = index + 1,
        set = set,
        edit = edit,
        canStartEdit = state.editing == null,
        onStartEdit = { viewModel.startEdit(set) },
        onCancel = viewModel::cancel,
        onChangeDraft = viewModel::changeDraft,
        onUpdate = viewModel::update,
        onAskDelete = viewModel::askDelete,
        onKeep = viewModel::keepRow,
        onDelete = viewModel::delete,
      )
    }
    if (state.failed) {
      Text("保存できませんでした", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    }
  }
}

@Composable
private fun SetRow(
  number: Int,
  set: WorkoutSet,
  edit: RowEdit?,
  canStartEdit: Boolean,
  onStartEdit: () -> Unit,
  onCancel: () -> Unit,
  onChangeDraft: (EntryDraft) -> Unit,
  onUpdate: () -> Unit,
  onAskDelete: () -> Unit,
  onKeep: () -> Unit,
  onDelete: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val shape = RoundedCornerShape(16.dp)
  Column(
    Modifier
      .fillMaxWidth()
      .background(colors.surface, shape)
      .then(if (edit != null) Modifier.border(2.dp, colors.primary, shape) else Modifier)
      .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Box(Modifier.size(36.dp).background(colors.outline, CircleShape), contentAlignment = Alignment.Center) {
        Text("$number", style = TextStyle(fontFamily = NumberFont, fontSize = 18.sp))
      }
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(set.exerciseName, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall)
          if (set.pending) PendingBadge()
        }
        Text(set.entry.label(), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
      }
      if (edit != null) {
        RowButton("キャンセル", enabled = true, onCancel)
      } else {
        RowButton("編集", enabled = canStartEdit, onStartEdit)
      }
    }
    if (edit != null) {
      if (edit.confirmingDelete) {
        ActionButtons("本当に削除", onDelete, "やめる", enabled = true, onKeep)
      } else {
        EntryForm(edit.draft, onChangeDraft)
        ActionButtons("削除", onAskDelete, "更新", enabled = edit.draft.toEntry() != null, onUpdate)
      }
    }
  }
}

@Composable
private fun RowButton(text: String, enabled: Boolean, onClick: () -> Unit) {
  OutlinedButton(
    onClick,
    enabled = enabled,
    shape = RoundedCornerShape(12.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
  ) {
    Text(text, style = MaterialTheme.typography.labelLarge)
  }
}

@Composable
private fun EntryForm(draft: EntryDraft, onChange: (EntryDraft) -> Unit) {
  if (draft.usable.size > 1) {
    SegmentedSwitch(
      draft.usable,
      draft.loadType,
      LoadType::label,
      { onChange(draft.copy(loadType = it)) },
      background = MaterialTheme.colorScheme.background,
    )
  }
  Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    if (draft.loadType != LoadType.Bodyweight) {
      NumberStepper(
        title = "重量 (kg)",
        value = draft.kgText,
        keyboardType = KeyboardType.Decimal,
        decrementLabel = "−",
        incrementLabel = "+",
        onValueChange = { onChange(draft.copy(kgText = it)) },
        onStep = { onChange(draft.stepKg(it)) },
        modifier = Modifier.weight(1f),
        height = 52.dp,
        sideWidth = 40.dp,
        valueSize = 26.sp,
        sideSize = 18.sp,
      )
    }
    NumberStepper(
      title = "回数",
      value = draft.repsText,
      keyboardType = KeyboardType.Number,
      decrementLabel = "−",
      incrementLabel = "+",
      onValueChange = { onChange(draft.copy(repsText = it)) },
      onStep = { onChange(draft.stepReps(it)) },
      modifier = Modifier.weight(1f),
      height = 52.dp,
      sideWidth = 40.dp,
      valueSize = 26.sp,
      sideSize = 18.sp,
    )
  }
}

/** 左は警告色の取り消せない操作、右は主な操作 */
@Composable
private fun ActionButtons(
  warnText: String,
  onWarn: () -> Unit,
  mainText: String,
  enabled: Boolean,
  onMain: () -> Unit,
) {
  val workout = MaterialTheme.workoutColors
  Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    OutlinedButton(
      onWarn,
      Modifier.weight(1f).height(48.dp),
      shape = RoundedCornerShape(14.dp),
      border = BorderStroke(1.dp, workout.warn),
      colors = ButtonDefaults.outlinedButtonColors(containerColor = workout.warnBackground, contentColor = workout.warn),
      contentPadding = PaddingValues(horizontal = 8.dp),
    ) {
      Icon(Icons.Outlined.Delete, null, Modifier.size(18.dp))
      Text(warnText, Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelLarge)
    }
    Button(
      onMain,
      Modifier.weight(1.6f).height(48.dp),
      enabled = enabled,
      shape = RoundedCornerShape(14.dp),
    ) {
      Text(mainText, style = MaterialTheme.typography.labelLarge)
    }
  }
}
