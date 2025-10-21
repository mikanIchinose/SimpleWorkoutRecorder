package com.github.mikan.workout.home.presentation.component

import androidx.compose.material3.ElevatedCard
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview

@Composable
fun WorkoutCard(
    name: String,
    sets: Int,
    reps: Int,
    weight: Int?,
    onSuccess: () -> Unit,
    onFailure: () -> Unit,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard {
    }
}

@Preview
@Composable
fun WorkoutCardPreview() {
    WorkoutCard(
        name = "Bench Press",
        sets = 3,
        reps = 10,
        weight = 60,
        onSuccess = {},
        onFailure = {},
        onComplete = {})
}