package com.github.mikan.workout.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.mikan.workout.recorder.LoginState
import com.github.mikan.workout.recorder.WorkoutRecorder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class SettingsViewModel(private val recorder: WorkoutRecorder) : ViewModel() {
  val login = MutableStateFlow<LoginState>(LoginState.Unknown)
  val loggingOut = MutableStateFlow(false)
  val logoutFailed = MutableStateFlow(false)

  fun refresh() {
    viewModelScope.launch { login.value = recorder.loginState() }
  }

  /** 同意画面の結果は解釈せず、確認し直す */
  fun onConsentFinished() {
    logoutFailed.value = false
    recorder.requestSync()
    refresh()
  }

  fun logout() {
    if (loggingOut.value) return
    loggingOut.value = true
    viewModelScope.launch {
      logoutFailed.value = !recorder.logout()
      login.value = recorder.loginState()
      loggingOut.value = false
    }
  }
}
