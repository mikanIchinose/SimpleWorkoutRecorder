package com.github.mikan.workout

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.metadata
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.github.mikan.workout.recorder.ExerciseId
import com.github.mikan.workout.recorder.WorkoutRecorder
import com.github.mikan.workout.ui.exercise.ExerciseFormScreen
import com.github.mikan.workout.ui.exercise.ExerciseFormViewModel
import com.github.mikan.workout.ui.home.HomeScreen
import com.github.mikan.workout.ui.home.HomeViewModel
import com.github.mikan.workout.ui.record.LiveRecording
import com.github.mikan.workout.ui.record.RecordScreen
import com.github.mikan.workout.ui.record.RecordViewModel
import com.github.mikan.workout.ui.settings.LicensesScreen
import com.github.mikan.workout.ui.settings.SettingsScreen
import com.github.mikan.workout.ui.settings.SettingsViewModel
import com.github.mikan.workout.ui.today.TodaySetsScreen
import com.github.mikan.workout.ui.today.TodaySetsViewModel
import kotlinx.coroutines.flow.first

private const val TransitionMillis = 300
private const val ClosingScale = 0.9f

private fun shrink() = scaleOut(tween(TransitionMillis), targetScale = ClosingScale)

private fun transition(open: () -> ContentTransform, close: () -> ContentTransform) = metadata {
  put(NavDisplay.TransitionKey) { open() }
  put(NavDisplay.PopTransitionKey) { close() }
  put(NavDisplay.PredictivePopTransitionKey) { close() }
}

private val Modal = transition(
  // 下の画面を動かさず、遷移が終わるまで残す。ExitTransition.None だと遷移の始めに消える
  open = { slideInVertically(tween(TransitionMillis)) { it } togetherWith fadeOut(tween(TransitionMillis), targetAlpha = 1f) },
  close = { EnterTransition.None togetherWith (slideOutVertically(tween(TransitionMillis)) { it } + shrink()) },
)

private val Push = transition(
  open = { slideInHorizontally(tween(TransitionMillis)) { it } togetherWith slideOutHorizontally(tween(TransitionMillis)) { -it / 4 } },
  close = { slideInHorizontally(tween(TransitionMillis)) { -it / 4 } togetherWith (slideOutHorizontally(tween(TransitionMillis)) { it } + shrink()) },
)

internal fun MutableList<NavKey>.openRecord(id: ExerciseId): Boolean {
  val record = Record(id.value)
  if (record in this) return false
  removeAll { it is Record }
  return add(record)
}

@Composable
fun MainNavigation(requested: ExerciseId?, onRequestHandled: () -> Unit) {
  val backStack = rememberNavBackStack(Home)
  val context = LocalContext.current
  val live = LiveRecording.get(context)
  val open: (NavKey) -> Unit = { backStack.add(it) }
  val openRecord: (ExerciseId) -> Unit = { if (backStack.openRecord(it)) live.open(it) }
  val close: () -> Unit = { if (backStack.removeLastOrNull() is Record) live.close() }

  LaunchedEffect(requested) {
    if (requested != null) {
      val exists = WorkoutRecorder.get(context).exerciseToday(requested).first() != null
      if (exists) openRecord(requested)
      onRequestHandled()
    }
  }

  NavDisplay(
    backStack = backStack,
    onBack = close,
    entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
    entryProvider =
      entryProvider {
        entry<Home> {
          val context = LocalContext.current
          HomeScreen(
            viewModel = viewModel { HomeViewModel(WorkoutRecorder.get(context)) },
            onOpenRecord = openRecord,
            onOpenToday = { open(TodaySets) },
            onOpenSettings = { open(Settings) },
            onAddExercise = { open(ExerciseEdit(muscle = it)) },
            onEditExercise = { open(ExerciseEdit(exerciseId = it.value)) },
          )
        }
        entry<Record>(metadata = Modal) { key ->
          val context = LocalContext.current
          RecordScreen(
            viewModel = viewModel { RecordViewModel(WorkoutRecorder.get(context), ExerciseId(key.exerciseId)) },
            onClose = close,
          )
        }
        entry<TodaySets>(metadata = Modal) {
          val context = LocalContext.current
          TodaySetsScreen(
            viewModel = viewModel { TodaySetsViewModel(WorkoutRecorder.get(context)) },
            onClose = close,
          )
        }
        entry<ExerciseEdit>(metadata = Modal) { key ->
          val context = LocalContext.current
          ExerciseFormScreen(
            viewModel = viewModel {
              ExerciseFormViewModel(WorkoutRecorder.get(context), key.exerciseId?.let(::ExerciseId), key.muscle)
            },
            isNew = key.exerciseId == null,
            onClose = close,
          )
        }
        entry<Settings>(metadata = Modal) {
          val context = LocalContext.current
          SettingsScreen(
            viewModel = viewModel { SettingsViewModel(WorkoutRecorder.get(context)) },
            onOpenLicenses = { open(Licenses) },
            onClose = close,
          )
        }
        entry<Licenses>(metadata = Push) { LicensesScreen(onClose = close) }
      },
  )
}
