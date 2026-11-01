package com.github.mikan.workout.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.github.mikan.workout.recorder.LoadType
import com.github.mikan.workout.recorder.SetEntry
import com.github.mikan.workout.recorder.SetLoad
import com.github.mikan.workout.theme.NumberFont
import com.github.mikan.workout.theme.workoutColors

internal fun LoadType.label(): String = when (this) {
  LoadType.Load -> "負荷"
  LoadType.Assist -> "アシスト"
  LoadType.Bodyweight -> "自重"
}

internal fun SetEntry.label(): String = when (val load = load) {
  is SetLoad.Load -> "負荷 ${load.kg.text}kg × ${reps.value}回"
  is SetLoad.Assist -> "アシスト ${load.kg.text}kg × ${reps.value}回"
  SetLoad.Bodyweight -> "自重 ${reps.value}回"
}

@Composable
internal fun CloseButton(onClick: () -> Unit) {
  Surface(onClick, Modifier.size(44.dp), shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainer) {
    Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Close, "閉じる", Modifier.size(22.dp)) }
  }
}

@Composable
internal fun <T> SegmentedSwitch(
  options: List<T>,
  selected: T,
  label: (T) -> String,
  onChange: (T) -> Unit,
  modifier: Modifier = Modifier,
  background: Color = MaterialTheme.colorScheme.surfaceContainer,
) {
  Row(
    modifier.fillMaxWidth().background(background, RoundedCornerShape(14.dp)).padding(4.dp),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    options.forEach { option ->
      val isSelected = option == selected
      Surface(
        selected = isSelected,
        onClick = { onChange(option) },
        modifier = Modifier.weight(1f).height(44.dp),
        shape = RoundedCornerShape(10.dp),
        color = if (isSelected) MaterialTheme.colorScheme.onBackground else Color.Transparent,
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text(
            label(option),
            color = if (isSelected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }
    }
  }
}

/** 中央は直接入力できる。増減は下書きの規則に任せる */
@Composable
internal fun NumberStepper(
  title: String,
  value: String,
  keyboardType: KeyboardType,
  decrementLabel: String,
  incrementLabel: String,
  onValueChange: (String) -> Unit,
  onStep: (Int) -> Unit,
  modifier: Modifier = Modifier,
  height: Dp,
  sideWidth: Dp,
  valueSize: TextUnit,
  sideSize: TextUnit,
) {
  val colors = MaterialTheme.colorScheme
  Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(title, color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
    Row(
      Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(14.dp)).background(colors.surfaceContainer),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      StepButton(decrementLabel, sideWidth, sideSize) { onStep(-1) }
      BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.weight(1f).semantics { contentDescription = title },
        textStyle = TextStyle(fontFamily = NumberFont, fontSize = valueSize, color = colors.onBackground, textAlign = TextAlign.Center),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        singleLine = true,
        cursorBrush = SolidColor(colors.onBackground),
      )
      StepButton(incrementLabel, sideWidth, sideSize) { onStep(1) }
    }
  }
}

@Composable
private fun StepButton(label: String, width: Dp, size: TextUnit, onClick: () -> Unit) {
  Surface(onClick, Modifier.width(width).fillMaxHeight(), color = MaterialTheme.colorScheme.outline) {
    Box(contentAlignment = Alignment.Center) { Text(label, style = TextStyle(fontFamily = NumberFont, fontSize = size)) }
  }
}

@Composable
internal fun PendingBadge() {
  Text("未反映", color = MaterialTheme.workoutColors.warn, style = MaterialTheme.typography.labelMedium)
}
