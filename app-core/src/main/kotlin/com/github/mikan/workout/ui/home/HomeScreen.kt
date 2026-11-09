package com.github.mikan.workout.ui.home

import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import com.github.mikan.workout.recorder.ExerciseId
import com.github.mikan.workout.recorder.ExerciseSummary
import com.github.mikan.workout.recorder.Muscle
import com.github.mikan.workout.recorder.SyncStatus
import com.github.mikan.workout.theme.DisplayFont
import com.github.mikan.workout.theme.NumberFont
import com.github.mikan.workout.theme.workoutColors
import kotlinx.datetime.number

@Composable
fun HomeScreen(
  viewModel: HomeViewModel,
  onOpenRecord: (ExerciseId) -> Unit,
  onOpenToday: () -> Unit,
  onOpenSettings: () -> Unit,
  onAddExercise: (Muscle) -> Unit,
  onEditExercise: (ExerciseId) -> Unit,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  var side by rememberSaveable { mutableStateOf(BodySide.Front) }
  val muscle = state.muscle

  Column(Modifier.fillMaxSize().safeDrawingPadding()) {
    Row(
      Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      state.sync?.let { SyncChip(it, onOpenSettings, Modifier.weight(1f, fill = false)) }
      Spacer(Modifier.width(8.dp))
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TodayButton(state.todaySetCount, onOpenToday)
        IconButton(onClick = onOpenSettings, Modifier.size(48.dp)) {
          Icon(Icons.Outlined.Settings, "設定", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    }
    Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
      BodyMap(side, setOfNotNull(muscle), viewModel::select, Modifier.heightIn(max = 556.dp))
    }
    Column(
      Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text("鍛えたい筋肉をタップ", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
      FlipSideButton(side) { side = if (side == BodySide.Front) BodySide.Back else BodySide.Front }
    }
  }

  // シートは別のウィンドウに描かれ、遷移中の画面より常に手前に出る。戻るジェスチャーの間に開くとジェスチャーも取り消される
  val transition = LocalNavAnimatedContentScope.current.transition
  val settled = transition.currentState == EnterExitState.Visible && transition.targetState == EnterExitState.Visible

  if (muscle != null && settled) {
    ExerciseSheet(
      muscle = muscle,
      exercises = state.exercises,
      onDismiss = { viewModel.select(null) },
      onOpen = onOpenRecord,
      onAdd = { onAddExercise(muscle) },
      onEdit = onEditExercise,
      onDelete = viewModel::delete,
    )
  }
}

@Composable
private fun SyncChip(status: SyncStatus, onClick: () -> Unit, modifier: Modifier = Modifier) {
  val colors = MaterialTheme.workoutColors
  val icon: ImageVector = when {
    status.needsLogin -> Icons.Outlined.CloudOff
    status.failed -> Icons.Outlined.ErrorOutline
    status.pendingCount > 0 -> Icons.Outlined.CloudUpload
    else -> Icons.Outlined.CloudDone
  }
  val settled = !status.needsLogin && !status.failed && status.pendingCount == 0
  Surface(onClick, modifier, shape = CircleShape, color = if (settled) colors.okBackground else colors.warnBackground) {
    val content = if (settled) colors.ok else colors.warn
    Row(
      Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(icon, null, Modifier.size(16.dp), tint = content)
      Text(status.chipLabel(), color = content, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
  }
}

@Composable
private fun FlipSideButton(side: BodySide, onClick: () -> Unit) {
  // 今どちらの面かは人体図で分かるので、ボタンには押した先の面を読み上げだけで伝える
  val label = if (side == BodySide.Front) "背面を表示" else "正面を表示"
  Surface(onClick, Modifier.size(64.dp), shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainer) {
    Box(contentAlignment = Alignment.Center) {
      Icon(Icons.Outlined.Sync, label, Modifier.size(32.dp))
    }
  }
}

@Composable
private fun TodayButton(count: Int, onClick: () -> Unit) {
  Surface(onClick, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainer) {
    Row(
      Modifier.padding(start = 14.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text("今日", style = MaterialTheme.typography.labelMedium)
      Text("$count", color = MaterialTheme.colorScheme.error, style = TextStyle(fontFamily = NumberFont, fontSize = 18.sp))
      Text("セット", style = MaterialTheme.typography.labelMedium)
      Icon(
        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
        null,
        Modifier.size(18.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExerciseSheet(
  muscle: Muscle,
  exercises: List<ExerciseSummary>,
  onDismiss: () -> Unit,
  onOpen: (ExerciseId) -> Unit,
  onAdd: () -> Unit,
  onEdit: (ExerciseId) -> Unit,
  onDelete: (ExerciseId) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var deleting by rememberSaveable { mutableStateOf<Long?>(null) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    containerColor = MaterialTheme.colorScheme.surface,
    dragHandle = null,
  ) {
    Column(
      Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp).navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(muscle.label, style = TextStyle(fontFamily = DisplayFont, fontSize = 24.sp))
      LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(exercises, key = { it.exercise.id.value }) { summary ->
          ExerciseRow(
            summary,
            onOpen = { onOpen(summary.exercise.id) },
            onEdit = { onEdit(summary.exercise.id) },
            onDelete = { deleting = summary.exercise.id.value },
          )
        }
      }
      Text(
        if (exercises.isEmpty()) "この筋肉の種目はまだありません" else "長押しで編集、削除",
        Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = null),
        textAlign = TextAlign.Center,
      )
      Row(
        Modifier
          .fillMaxWidth()
          .height(56.dp)
          .clip(RoundedCornerShape(14.dp))
          .border(BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline), RoundedCornerShape(14.dp))
          .clickable(onClick = onAdd),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(Icons.Outlined.Add, null, Modifier.size(22.dp))
        Text("種目を追加", style = MaterialTheme.typography.titleSmall)
      }
    }
  }

  val target = exercises.find { it.exercise.id.value == deleting }
  if (target != null) {
    AlertDialog(
      onDismissRequest = { deleting = null },
      title = { Text("「${target.exercise.name}」を削除しますか?") },
      text = { Text("一覧から消えます。記録済みのセットとシートの行は残ります。") },
      confirmButton = {
        TextButton(onClick = { onDelete(target.exercise.id); deleting = null }) {
          Text("削除", color = MaterialTheme.workoutColors.warn)
        }
      },
      dismissButton = { TextButton(onClick = { deleting = null }) { Text("キャンセル") } },
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExerciseRow(summary: ExerciseSummary, onOpen: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
  var menuOpen by rememberSaveable { mutableStateOf(false) }
  val shape = RoundedCornerShape(14.dp)
  val colors = MaterialTheme.workoutColors
  Box {
    Row(
      Modifier
        .fillMaxWidth()
        .clip(shape)
        .background(MaterialTheme.colorScheme.surfaceContainer)
        .then(if (menuOpen) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
        .combinedClickable(onLongClickLabel = "編集、削除のメニュー", onLongClick = { menuOpen = true }, onClick = onOpen)
        .padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(summary.exercise.name, style = MaterialTheme.typography.titleSmall)
        Text(
          summary.previousLabel(),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = null),
        )
      }
      Icon(
        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
        null,
        Modifier.size(20.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Box(Modifier.align(Alignment.BottomEnd)) {
      DropdownMenu(
        expanded = menuOpen,
        onDismissRequest = { menuOpen = false },
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
      ) {
        DropdownMenuItem(
          text = { Text("編集", style = MaterialTheme.typography.labelLarge) },
          leadingIcon = { Icon(Icons.Outlined.Edit, null) },
          onClick = { menuOpen = false; onEdit() },
        )
        DropdownMenuItem(
          text = { Text("削除", style = MaterialTheme.typography.labelLarge) },
          leadingIcon = { Icon(Icons.Outlined.Delete, null) },
          colors = MenuDefaults.itemColors(textColor = colors.warn, leadingIconColor = colors.warn),
          onClick = { menuOpen = false; onDelete() },
        )
      }
    }
  }
}

internal fun ExerciseSummary.previousLabel(): String {
  val day = previousDay ?: return "前回の記録なし"
  return "前回 ${day.month.number}/${day.day} ${previousSetCount}セット"
}
