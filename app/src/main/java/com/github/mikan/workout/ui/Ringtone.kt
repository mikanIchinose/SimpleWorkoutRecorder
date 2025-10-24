package com.github.mikan.workout.ui

import android.media.Ringtone
import android.media.RingtoneManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

@Composable
fun rememberRingtoneState(
    type: Int = RingtoneManager.TYPE_RINGTONE
): RingtoneState {
    val context = LocalContext.current
    val ringtone = remember(type) {
        val alarmUri = RingtoneManager.getDefaultUri(type)
        RingtoneManager.getRingtone(context, alarmUri)
    }
    val state = remember {
        RingtoneState(ringtone)
    }

    DisposableEffect(state) {
        onDispose {
            state.stop()
        }
    }

    return state
}

data class RingtoneState(
    private val ringtone: Ringtone,
) {
    private var _isPlaying by mutableStateOf(ringtone.isPlaying)
    val isPlaying: Boolean
        get() = _isPlaying

    fun play() {
        if (!ringtone.isPlaying) {
            ringtone.play()
            _isPlaying = true
        }
    }

    fun stop() {
        if (ringtone.isPlaying) {
            ringtone.stop()
            _isPlaying = false
        }
    }
}