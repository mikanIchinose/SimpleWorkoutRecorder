package com.github.mikan.workout.ui.exercise

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.mikan.workout.recorder.ExerciseDraft
import com.github.mikan.workout.recorder.LoadType
import com.github.mikan.workout.recorder.Muscle
import com.github.mikan.workout.theme.DisplayFont
import com.github.mikan.workout.ui.CloseButton
import com.github.mikan.workout.ui.home.BodyMap
import com.github.mikan.workout.ui.home.BodySide
import com.github.mikan.workout.ui.label

@Composable
fun ExerciseFormScreen(viewModel: ExerciseFormViewModel, isNew: Boolean, onClose: () -> Unit) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val draft = state.draft

  LaunchedEffect(state.status) {
    if (state.status == SubmitStatus.Done) onClose()
  }

  Column(
    Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .safeDrawingPadding()
      .padding(horizontal = 20.dp, vertical = 8.dp),
  ) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      Text(
        if (isNew) "種目を追加" else "種目を編集",
        Modifier.weight(1f),
        style = TextStyle(fontFamily = DisplayFont, fontSize = 24.sp),
      )
      CloseButton(onClose)
    }
    if (draft != null) {
      Fields(
        draft,
        state.status,
        viewModel::changeName,
        viewModel::toggleMuscle,
        viewModel::toggleLoadType,
        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
      )
      if (state.status == SubmitStatus.Failed) {
        Text(
          "保存できませんでした",
          Modifier.padding(bottom = 8.dp),
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.bodyMedium,
        )
      }
      Button(
        onClick = viewModel::submit,
        enabled = state.canSubmit,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
      ) {
        Text(if (isNew) "追加" else "更新", style = MaterialTheme.typography.titleMedium)
      }
    }
  }
}

@Composable
private fun Fields(
  draft: ExerciseDraft,
  status: SubmitStatus,
  onChangeName: (String) -> Unit,
  onToggleMuscle: (Muscle) -> Unit,
  onToggleLoadType: (LoadType) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val shape = RoundedCornerShape(14.dp)
  Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
    FieldLabel("種目名")
    BasicTextField(
      value = draft.name,
      onValueChange = onChangeName,
      modifier = Modifier
        .fillMaxWidth()
        .background(colors.surfaceContainer, shape)
        .border(1.dp, if (status == SubmitStatus.NameInUse) colors.error else colors.outline, shape)
        .padding(16.dp)
        .semantics { contentDescription = "種目名" },
      textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onBackground),
      singleLine = true,
      cursorBrush = SolidColor(colors.onBackground),
    )
    if (status == SubmitStatus.NameInUse) {
      Text("この種目名は使えません", color = colors.error, style = MaterialTheme.typography.bodyMedium)
    }

    FieldLabel("筋肉（タップで選択、1つ以上）")
    Row(Modifier.fillMaxWidth().background(colors.surface, RoundedCornerShape(16.dp)).padding(vertical = 12.dp)) {
      BodySide.entries.forEach { side ->
        Column(
          Modifier.weight(1f),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          BodyMap(side, draft.muscles, onToggleMuscle, Modifier.height(300.dp))
          Text(
            if (side == BodySide.Front) "正面" else "背面",
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
          )
        }
      }
    }
    Text(
      Muscle.entries.filter { it in draft.muscles }.joinToString("、") { it.label },
      color = colors.error,
      style = MaterialTheme.typography.titleSmall,
    )

    FieldLabel("使える負荷種別（1つ以上）")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      LoadType.entries.forEach { loadType ->
        LoadTypeToggle(loadType, loadType in draft.loadTypes, { onToggleLoadType(loadType) }, Modifier.weight(1f))
      }
    }
  }
}

@Composable
private fun FieldLabel(text: String) {
  Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
}

@Composable
private fun LoadTypeToggle(loadType: LoadType, checked: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
  val colors = MaterialTheme.colorScheme
  val shape = RoundedCornerShape(12.dp)
  val content = if (checked) colors.background else colors.onSurfaceVariant
  Box(
    modifier
      .height(44.dp)
      .clip(shape)
      .then(if (checked) Modifier.background(colors.onBackground) else Modifier.border(1.dp, colors.outline, shape))
      .toggleable(checked) { onToggle() },
    contentAlignment = Alignment.Center,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      if (checked) Icon(Icons.Outlined.Check, null, Modifier.size(16.dp), tint = content)
      Text(loadType.label(), color = content, style = MaterialTheme.typography.labelLarge)
    }
  }
}
