package com.github.mikan.workout

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import com.github.mikan.workout.home.presentation.HomeScreen
import com.github.mikan.workout.record.presentation.RecordScreen
import com.github.mikan.workout.ui.theme.SimpleWorkoutRecorderTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SimpleWorkoutRecorderTheme {
                HorizontalPager(
                    state = rememberPagerState { 2 }
                ) { page ->
                    if (page == 0) {
                        HomeScreen()
                    } else if (page == 1) {
                        RecordScreen()
                    }
                }
            }
        }
    }
}
