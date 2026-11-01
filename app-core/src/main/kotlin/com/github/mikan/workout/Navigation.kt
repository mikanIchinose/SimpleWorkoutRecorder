package com.github.mikan.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay

@Composable
fun MainNavigation() {
  val backStack = rememberNavBackStack(Home)
  val open: (NavKey) -> Unit = { backStack.add(it) }

  NavDisplay(
    backStack = backStack,
    onBack = { backStack.removeLastOrNull() },
    entryProvider =
      entryProvider {
        entry<Home> { Placeholder("Home", Record(1), TodaySets, ExerciseEdit(), Settings, open = open) }
        entry<Record> { Placeholder("Record ${it.exerciseId}", open = open) }
        entry<TodaySets> { Placeholder("TodaySets", open = open) }
        entry<ExerciseEdit> { Placeholder("ExerciseEdit", open = open) }
        entry<Settings> { Placeholder("Settings", Licenses, open = open) }
        entry<Licenses> { Placeholder("Licenses", open = open) }
      },
  )
}

/** 各画面ができるまでの空の画面。ボタンは行き来を確かめるためだけのもの */
@Composable
private fun Placeholder(name: String, vararg links: NavKey, open: (NavKey) -> Unit) {
  Column(Modifier.fillMaxSize().safeDrawingPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(name)
    links.forEach { key -> Button(onClick = { open(key) }) { Text(key.toString()) } }
  }
}
