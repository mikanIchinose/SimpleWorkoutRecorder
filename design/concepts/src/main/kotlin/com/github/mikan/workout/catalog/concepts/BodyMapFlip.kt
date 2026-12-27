package com.github.mikan.workout.catalog.concepts

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.github.mikan.workout.catalog.Concept
import com.github.mikan.workout.recorder.Muscle
import com.github.mikan.workout.ui.home.BodyMap
import com.github.mikan.workout.ui.home.BodySide
import kotlin.math.roundToInt

// core/components の BodyMap.kt（4017ae7）の FLIP_MILLIS と FLIP_CAMERA_DISTANCE を写した値
private const val CURRENT_MILLIS = 400f
private const val CURRENT_CAMERA_DISTANCE = 24f

private val SELECTED = setOf(Muscle.Chest, Muscle.Back)

/** 本体の回転（左）と、時間と奥行きを変えた回転（右）を同時に動かして比べる */
object BodyMapFlip : Concept {
  override val title = "人体図の回転"

  @Composable
  override fun Content() {
    var side by rememberSaveable { mutableStateOf(BodySide.Front) }
    var millis by rememberSaveable { mutableFloatStateOf(CURRENT_MILLIS) }
    var cameraDistance by rememberSaveable { mutableFloatStateOf(CURRENT_CAMERA_DISTANCE) }

    Column(
      Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Sample("現行", Modifier.weight(1f)) { BodyMap(side, SELECTED, onTap = {}) }
        Sample("調整版", Modifier.weight(1f)) { TunedFlip(side, millis.roundToInt(), cameraDistance) }
      }
      Button({ side = if (side == BodySide.Front) BodySide.Back else BodySide.Front }) { Text("両方を回す") }
      Setting("時間", "${millis.roundToInt()} ms", millis, 100f..1500f, step = 50f) { millis = it }
      Setting("奥行き（小さいほど強い）", "${cameraDistance.roundToInt()}", cameraDistance, 4f..48f, step = 1f) { cameraDistance = it }
      TextButton({ millis = CURRENT_MILLIS; cameraDistance = CURRENT_CAMERA_DISTANCE }) { Text("現行の値に戻す") }
    }
  }
}

@Composable
private fun Sample(label: String, modifier: Modifier, figure: @Composable () -> Unit) {
  Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall)
    Box(Modifier.weight(1f).padding(vertical = 8.dp), contentAlignment = Alignment.Center) { figure() }
  }
}

@Composable
private fun Setting(
  label: String,
  valueText: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  step: Float,
  onChange: (Float) -> Unit,
) {
  Column(Modifier.fillMaxWidth()) {
    Row {
      Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
      Text(valueText, style = MaterialTheme.typography.titleSmall)
    }
    Slider(
      value,
      onValueChange = { onChange((it / step).roundToInt() * step) },
      Modifier.semantics { contentDescription = label },
      colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.outline),
      valueRange = range,
    )
  }
}

/** 時間と奥行きは BodyMap の外から変えられないので、面ごとに BodyMap を作り直して中の回転を止め、外側を回す */
@Composable
private fun TunedFlip(side: BodySide, millis: Int, cameraDistance: Float) {
  val angle = animateFloatAsState(side.restAngle, tween(millis))
  val shown by remember { derivedStateOf { if (angle.value < 90f) BodySide.Front else BodySide.Back } }
  Box(
    Modifier.graphicsLayer {
      rotationY = angle.value - shown.restAngle
      this.cameraDistance = cameraDistance * density
    },
  ) {
    key(shown) { BodyMap(shown, SELECTED, onTap = {}) }
  }
}

private val BodySide.restAngle: Float get() = if (this == BodySide.Front) 0f else 180f
