package com.github.mikan.workout.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** 手書きの一覧。lightbuild.yaml の依存を増やしたらここも更新する */
private val licenses = listOf(
  "Jetpack Compose、Navigation 3、Room、WorkManager、Lifecycle、Activity、Core" to "Apache License 2.0",
  "Kotlin、kotlinx.coroutines、kotlinx.datetime、kotlinx.serialization" to "Apache License 2.0",
  "Arrow、Molecule、Guava" to "Apache License 2.0",
  "Google Play services Auth" to "Android SDK License",
  "Zen Kaku Gothic New、Dela Gothic One、Barlow Condensed" to "SIL Open Font License 1.1",
  "Material Icons" to "Apache License 2.0",
)

@Composable
fun LicensesScreen(onClose: () -> Unit) {
  SubScreen("ライセンス", onClose, isModal = false) {
    Text(
      "このアプリが使っているオープンソース",
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      style = MaterialTheme.typography.bodyMedium,
    )
    licenses.forEach { (names, license) ->
      Surface(shape = CardShape, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(names, style = MaterialTheme.typography.bodyLarge)
          Text(license, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
      }
    }
  }
}
