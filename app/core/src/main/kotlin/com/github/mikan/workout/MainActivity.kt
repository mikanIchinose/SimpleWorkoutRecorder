package com.github.mikan.workout

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.github.mikan.workout.recorder.ExerciseId
import com.github.mikan.workout.recorder.WorkoutRecorder
import com.github.mikan.workout.theme.WorkoutTheme
import com.github.mikan.workout.ui.record.recordingExerciseId
import com.github.mikan.workout.widget.updateWorkoutWidgets
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  /** 通知の本文から開いた種目。入力画面を開いたら null に戻す */
  private var requested by mutableStateOf<ExerciseId?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val recorder = WorkoutRecorder.get(this)
    recorder.requestSync()
    lifecycleScope.launch { recorder.setCalendar().collectLatest { updateWorkoutWidgets(applicationContext) } }

    // 作り直しと「最近のアプリ」からの起動では、前に処理した Intent がまた届く
    val fromHistory = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
    if (savedInstanceState == null && !fromHistory) requested = intent.recordingExerciseId

    enableEdgeToEdge()
    setContent {
      WorkoutTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
          MainNavigation(requested, onRequestHandled = { requested = null })
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    requested = intent.recordingExerciseId
  }
}
