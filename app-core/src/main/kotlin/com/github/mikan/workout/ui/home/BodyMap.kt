package com.github.mikan.workout.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import com.github.mikan.workout.recorder.Muscle
import com.github.mikan.workout.theme.workoutColors

enum class BodySide { Front, Back }

private const val FIGURE_WIDTH = 216f
private const val FIGURE_HEIGHT = 556.2f
private const val FLIP_MILLIS = 400
private const val FLIP_CAMERA_DISTANCE = 24f // density を掛けて使う

private val BOTH = setOf(BodySide.Front, BodySide.Back)

private const val TORSO =
  "M108 81l-16.2 5.4q-35.1 5.4-48.6 24.3-10.8 16.2-13.5 62.1l-10.8 81q-5.4 29.7-5.4 43.2l13.5 2.7 10.8-37.8 13.5-75.6 8.1-27 2.7 67.5q-8.1 47.25-5.4 94.5l5.4 108 2.7 94.5q-5.4 18.9-8.1 24.3l40.5 0-2.7-24.3 5.4-94.5 5.4-94.5 2.7-13.5z m0 0l16.2 5.4q35.1 5.4 48.6 24.3 10.8 16.2 13.5 62.1l10.8 81q5.4 29.7 5.4 43.2l-13.5 2.7-10.8-37.8-13.5-75.6-8.1-27-2.7 67.5q8.1 47.25 5.4 94.5l-5.4 108-2.7 94.5q5.4 18.9 8.1 24.3l-40.5 0 2.7-24.3-5.4-94.5-5.4-94.5-2.7-13.5z"
private const val UPPER_ARM =
  "M37.8 151.2q13.5-2.7 16.2 5.4l-8.1 54q-10.8 2.7-16.2-2.7 1.35-32.4 8.1-56.7z m140.4 0q-13.5-2.7-16.2 5.4l8.1 54q10.8 2.7 16.2-2.7-1.35-32.4-8.1-56.7z"
private const val CHEST_FIBERS =
  "M73.8 115.2l28.8 9m-34.2 1.8l34.2 7.2m-34.2 3.6l34.2 5.4m39.6-27l-28.8 9m34.2 1.8l-34.2 7.2m34.2 3.6l-34.2 5.4"
private const val BACK_FIBERS =
  "M73.8 126l23.4 25.2m-23.4-7.2l25.2 28.8m-21.6-7.2l21.6 28.8m43.2-68.4l-23.4 25.2m23.4-7.2l-25.2 28.8m21.6-7.2l-21.6 28.8"

/** 中心は左右の両方を持つ。座標は人体の絵の座標系 */
private class MuscleShape(val sides: Set<BodySide>, val path: String, val centers: List<Offset>)

private fun mirrored(x: Float, y: Float) = listOf(Offset(x, y), Offset(FIGURE_WIDTH - x, y))

private fun shapeOf(muscle: Muscle): MuscleShape = when (muscle) {
  Muscle.Shoulder -> MuscleShape(
    BOTH,
    "M62.1 94.5q-21.6 5.4-27 32.4 0 13.5 5.4 18.9 16.2-10.8 24.3-32.4z m91.8 0q21.6 5.4 27 32.4 0 13.5-5.4 18.9-16.2-10.8-24.3-32.4z",
    mirrored(50f, 118f),
  )
  Muscle.Chest -> MuscleShape(
    setOf(BodySide.Front),
    "M105.3 106.2q-22.5-5.4-35.1 3.6-10.8 16.2-5.4 36 18 14.4 40.5 5.4z m5.4 0q22.5-5.4 35.1 3.6 10.8 16.2 5.4 36-18 14.4-40.5 5.4z",
    mirrored(85f, 128f),
  )
  Muscle.Back -> MuscleShape(
    setOf(BodySide.Back),
    "M108 82.8l-18 7.2-18 10.8 21.6 10.8 10.8 32.4 3.6 3.6 3.6-3.6 10.8-32.4 21.6-10.8-18-10.8z m-39.6 28.8l21.6 7.2 12.6 32.4 0 61.2q-19.8-10.8-28.8-36-7.2-32.4-5.4-64.8z m79.2 0l-21.6 7.2-12.6 32.4 0 61.2q19.8-10.8 28.8-36 7.2-32.4 5.4-64.8z",
    listOf(Offset(108f, 105f)) + mirrored(85f, 160f),
  )
  Muscle.Biceps -> MuscleShape(setOf(BodySide.Front), UPPER_ARM, mirrored(41f, 181f))
  Muscle.Triceps -> MuscleShape(setOf(BodySide.Back), UPPER_ARM, mirrored(41f, 181f))
  Muscle.Forearm -> MuscleShape(
    BOTH,
    "M29.7 216q10.8 5.4 16.2 2.7l-10.8 48.6-13.5 13.5q-2.7-18.9 8.1-64.8z m156.6 0q-10.8 5.4-16.2 2.7l10.8 48.6 13.5 13.5q2.7-18.9-8.1-64.8z",
    mirrored(33f, 245f),
  )
  Muscle.Abs -> MuscleShape(
    setOf(BodySide.Front),
    "M79.2 162l25.2 3.6 0 19.8-25.2-1.8z m32.4 3.6l25.2-3.6 0 21.6-25.2 1.8z m-32.4 23.4l25.2 1.8 0 19.8-25.2-1.8z m32.4 1.8l25.2-1.8 0 19.8-25.2 1.8z m-30.6 23.4l23.4 1.8 0 28.8q-14.4-3.6-21.6-14.4z m30.6 1.8l23.4-1.8-1.8 16.2q-7.2 10.8-21.6 14.4z m-37.8-54l1.8 21.6 0 28.8 3.6 18-9-18q-1.8-32.4 3.6-50.4z m68.4 0l-1.8 21.6 0 28.8-3.6 18 9-18q1.8-32.4-3.6-50.4z",
    listOf(Offset(108f, 205f)),
  )
  Muscle.Glutes -> MuscleShape(
    setOf(BodySide.Back),
    "M64.8 237.6q21.6-10.8 40.5 0l0 59.4q-21.6 13.5-40.5 0-5.4-29.7 0-59.4z m86.4 0q-21.6-10.8-40.5 0l0 59.4q21.6 13.5 40.5 0 5.4-29.7 0-59.4z",
    mirrored(84f, 268f),
  )
  Muscle.Quads -> MuscleShape(
    setOf(BodySide.Front),
    "M64.8 270q14.4-7.2 18 3.6l-3.6 86.4q-7.2 10.8-10.8 7.2-9-46.8-3.6-97.2z m19.8 3.6q12.6-3.6 16.2 7.2l-5.4 86.4q-9 7.2-14.4-1.8z m66.6-3.6q-14.4-7.2-18 3.6l3.6 86.4q7.2 10.8 10.8 7.2 9-46.8 3.6-97.2z m-19.8 3.6q-12.6-3.6-16.2 7.2l5.4 86.4q9 7.2 14.4-1.8z",
    mirrored(82f, 320f),
  )
  Muscle.Hamstrings -> MuscleShape(
    setOf(BodySide.Back),
    "M64.8 309.6q10.8 7.2 18 5.4l-1.8 73.8q-5.4 7.2-10.8 1.8-10.8-39.6-5.4-81z m19.8 5.4q10.8 0 18-5.4l-5.4 81q-7.2 5.4-14.4-1.8z m66.6-5.4q-10.8 7.2-18 5.4l1.8 73.8q5.4 7.2 10.8 1.8 10.8-39.6 5.4-81z m-19.8 5.4q-10.8 0-18-5.4l5.4 81q7.2 5.4 14.4-1.8z",
    mirrored(82f, 350f),
  )
  Muscle.Calves -> MuscleShape(
    BOTH,
    "M64.8 402.3q16.2-9.45 29.7 1.35l-5.4 93.15q-10.8 13.5-18.9 0-10.8-48.6-5.4-94.5z m86.4 0q-16.2-9.45-29.7 1.35l5.4 93.15q10.8 13.5 18.9 0 10.8-48.6 5.4-94.5z",
    mirrored(78f, 450f),
  )
}

private val BodySide.restAngle: Float get() = if (this == BodySide.Front) 0f else 180f

internal fun musclesOn(side: BodySide): List<Muscle> = Muscle.entries.filter { side in shapeOf(it).sides }

/** 見た目が小さい筋肉でも押せるように、絵の中のどこを押しても最も近い筋肉になる。頭を押しても近い筋肉になる */
internal fun nearestMuscle(side: BodySide, point: Offset): Muscle =
  musclesOn(side).minBy { muscle -> shapeOf(muscle).centers.minOf { (it - point).getDistanceSquared() } }

private fun parse(path: String): Path = PathParser().parsePathString(path).toPath()

/** [selected] の筋肉を塗る。人体の縦横比を保つので、高さか幅のどちらかを親が決める */
@Composable
fun BodyMap(side: BodySide, selected: Set<Muscle>, onTap: (Muscle) -> Unit, modifier: Modifier = Modifier) {
  val colors = MaterialTheme.workoutColors
  val hit = MaterialTheme.colorScheme.error
  val fiber = MaterialTheme.colorScheme.onError
  val angle = animateFloatAsState(side.restAngle, tween(FLIP_MILLIS)) // by で読むと毎フレーム再構成になる
  val shown by remember { derivedStateOf { if (angle.value < 90f) BodySide.Front else BodySide.Back } }
  val muscles = remember(shown) { musclesOn(shown).map { it to parse(shapeOf(it).path) } }
  val torso = remember { parse(TORSO) }
  val fibers = remember(shown) { parse(if (shown == BodySide.Front) CHEST_FIBERS else BACK_FIBERS) }
  val currentOnTap by rememberUpdatedState(onTap)

  BoxWithConstraints(modifier.aspectRatio(FIGURE_WIDTH / FIGURE_HEIGHT, matchHeightConstraintsFirst = true)) {
    val perUnit = maxWidth / FIGURE_WIDTH
    Canvas(
      Modifier
        .fillMaxSize()
        .graphicsLayer {
          rotationY = angle.value - shown.restAngle
          cameraDistance = FLIP_CAMERA_DISTANCE * density
        }
        .pointerInput(side) {
          detectTapGestures { tap ->
            // 当たり判定はカメラの変形を考えないので、回転中の位置は見た目とずれる。回転の始まる前のフレームも含めて無視する
            if (angle.value != side.restAngle) return@detectTapGestures
            val unit = size.width / FIGURE_WIDTH
            currentOnTap(nearestMuscle(side, tap / unit))
          }
        },
    ) {
      scale(size.width / FIGURE_WIDTH, pivot = Offset.Zero) {
        drawOval(colors.body, Offset(81f, 6.75f), Size(54f, 67.5f))
        drawRoundRect(colors.body, Offset(94.5f, 64.8f), Size(27f, 27f), CornerRadius.Zero)
        drawPath(torso, colors.body)
        muscles.forEach { (muscle, path) -> drawPath(path, if (muscle in selected) hit else colors.muscle) }
        drawPath(fibers, fiber, style = Stroke(width = 1f, cap = StrokeCap.Round))
      }
    }
    musclesOn(shown).forEach { muscle ->
      val center = shapeOf(muscle).centers.first()
      val isSelected = muscle in selected
      Box(
        Modifier
          .offset(perUnit * center.x - 24.dp, perUnit * center.y - 24.dp)
          .size(48.dp)
          .clearAndSetSemantics {
            contentDescription = muscle.label
            role = Role.Button
            this.selected = isSelected
            onClick { currentOnTap(muscle); true }
          },
      )
    }
  }
}

