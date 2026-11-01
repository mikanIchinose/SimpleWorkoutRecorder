package com.github.mikan.workout

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.github.mikan.workout.recorder.ExerciseId
import com.github.mikan.workout.recorder.WorkoutRecorder
import com.github.mikan.workout.ui.exercise.ExerciseFormScreen
import com.github.mikan.workout.ui.exercise.ExerciseFormViewModel
import com.github.mikan.workout.ui.home.HomeScreen
import com.github.mikan.workout.ui.home.HomeViewModel
import com.github.mikan.workout.ui.record.RecordScreen
import com.github.mikan.workout.ui.record.RecordViewModel
import com.github.mikan.workout.ui.settings.LicensesScreen
import com.github.mikan.workout.ui.settings.SettingsScreen
import com.github.mikan.workout.ui.settings.SettingsViewModel
import com.github.mikan.workout.ui.today.TodaySetsScreen
import com.github.mikan.workout.ui.today.TodaySetsViewModel

@Composable
fun MainNavigation() {
  val backStack = rememberNavBackStack(Home)
  val open: (NavKey) -> Unit = { backStack.add(it) }

  NavDisplay(
    backStack = backStack,
    onBack = { backStack.removeLastOrNull() },
    entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
    entryProvider =
      entryProvider {
        entry<Home> {
          val context = LocalContext.current
          HomeScreen(
            viewModel = viewModel { HomeViewModel(WorkoutRecorder.get(context)) },
            isTop = backStack.lastOrNull() == Home,
            onOpenRecord = { open(Record(it.value)) },
            onOpenToday = { open(TodaySets) },
            onOpenSettings = { open(Settings) },
            onAddExercise = { open(ExerciseEdit(muscle = it)) },
            onEditExercise = { open(ExerciseEdit(exerciseId = it.value)) },
          )
        }
        entry<Record> { key ->
          val context = LocalContext.current
          RecordScreen(
            viewModel = viewModel { RecordViewModel(WorkoutRecorder.get(context), ExerciseId(key.exerciseId)) },
            onClose = { backStack.removeLastOrNull() },
          )
        }
        entry<TodaySets> {
          val context = LocalContext.current
          TodaySetsScreen(
            viewModel = viewModel { TodaySetsViewModel(WorkoutRecorder.get(context)) },
            onClose = { backStack.removeLastOrNull() },
          )
        }
        entry<ExerciseEdit> { key ->
          val context = LocalContext.current
          ExerciseFormScreen(
            viewModel = viewModel {
              ExerciseFormViewModel(WorkoutRecorder.get(context), key.exerciseId?.let(::ExerciseId), key.muscle)
            },
            isNew = key.exerciseId == null,
            onClose = { backStack.removeLastOrNull() },
          )
        }
        entry<Settings> {
          val context = LocalContext.current
          SettingsScreen(
            viewModel = viewModel { SettingsViewModel(WorkoutRecorder.get(context)) },
            onOpenLicenses = { open(Licenses) },
            onClose = { backStack.removeLastOrNull() },
          )
        }
        entry<Licenses> { LicensesScreen(onClose = { backStack.removeLastOrNull() }) }
      },
  )
}
