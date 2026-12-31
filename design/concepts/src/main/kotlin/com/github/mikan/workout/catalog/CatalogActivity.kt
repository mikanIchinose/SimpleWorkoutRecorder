package com.github.mikan.workout.catalog

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.mikan.workout.theme.WorkoutTheme

class CatalogActivity : ComponentActivity() {
  private var openLiveRecordingTick by mutableIntStateOf(0)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val build = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
    if (intent?.getBooleanExtra(EXTRA_OPEN_LIVE_RECORDING, false) == true) {
      openLiveRecordingTick++
    }

    enableEdgeToEdge()
    setContent {
      WorkoutTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
          Catalog(build, openLiveRecordingTick)
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    if (intent.getBooleanExtra(EXTRA_OPEN_LIVE_RECORDING, false)) {
      openLiveRecordingTick++
    }
  }

  companion object {
    const val EXTRA_OPEN_LIVE_RECORDING = "open_live_recording"
  }
}

@Composable
private fun Catalog(build: String, openLiveRecordingTick: Int) {
  var openTitle by rememberSaveable { mutableStateOf<String?>(null) }
  LaunchedEffect(openLiveRecordingTick) {
    if (openLiveRecordingTick > 0) openTitle = "通知から記録"
  }
  val open = concepts.find { it.title == openTitle }

  if (open?.fullscreen == true) {
    BackHandler { openTitle = null }
    open.Content()
    return
  }

  Box(Modifier.fillMaxSize().safeDrawingPadding()) {
    if (open == null) {
      ConceptList(build, onOpen = { openTitle = it.title })
    } else {
      BackHandler { openTitle = null }
      Column {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
          IconButton({ openTitle = null }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "戻る") }
          Text(open.title, style = MaterialTheme.typography.titleLarge)
        }
        open.Content()
      }
    }
  }
}

@Composable
private fun ConceptList(build: String, onOpen: (Concept) -> Unit) {
  LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    item {
      Text("Workout Catalog", style = MaterialTheme.typography.titleLarge)
      Text("ビルド $build", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
    items(concepts, key = { it.title }) { concept ->
      Surface({ onOpen(concept) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface) {
        Text(concept.title, Modifier.padding(18.dp), style = MaterialTheme.typography.bodyLarge)
      }
    }
  }
}
