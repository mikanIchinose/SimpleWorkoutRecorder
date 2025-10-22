package com.github.mikan.workout.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.mikan.workout.ui.theme.SimpleWorkoutRecorderTheme
import kotlinx.coroutines.delay
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@Composable
fun Timer(
    duration: Duration,
    modifier: Modifier = Modifier,
    onFinish: () -> Unit = {},
) {
    var remainingTime by remember { mutableStateOf(duration) }

    LaunchedEffect(duration) {
        remainingTime = duration
        while (remainingTime > Duration.ZERO) {
            delay(1.seconds)
            remainingTime -= 1.seconds
        }
        onFinish()
    }

    Card(
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.9f)
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier.padding(16.dp),
        ) {
            Text(
                text = formatTime(remainingTime),
                fontSize = 48.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.displayLarge,
            )
        }
    }
}

private fun formatTime(duration: Duration): String {
    val totalSeconds = duration.inWholeSeconds
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%02d:%02d".format(minutes, seconds)
}

@Preview
@Composable
private fun TimerPreview() {
    SimpleWorkoutRecorderTheme {
        Surface {
            Timer(90.seconds)
        }
    }
}

@Preview
@Composable
private fun TimerPreview_LongDuration() {
    SimpleWorkoutRecorderTheme {
        Surface {
            Timer(5.minutes + 30.seconds)
        }
    }
}

@Preview
@Composable
private fun TimerPreview_ShortDuration() {
    SimpleWorkoutRecorderTheme {
        Surface {
            Timer(10.seconds)
        }
    }
}