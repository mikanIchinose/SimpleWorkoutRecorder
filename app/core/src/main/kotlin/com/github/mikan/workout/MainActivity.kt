package com.github.mikan.workout

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.github.mikan.workout.recorder.WorkoutRecorder
import com.github.mikan.workout.theme.WorkoutTheme
import com.github.mikan.workout.widget.updateWorkoutWidgets
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val recorder = WorkoutRecorder.get(this)
    recorder.requestSync()
    lifecycleScope.launch { recorder.setCalendar().collectLatest { updateWorkoutWidgets(applicationContext) } }

    enableEdgeToEdge()
    setContent {
      WorkoutTheme { Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { MainNavigation() } }
    }
  }
}
