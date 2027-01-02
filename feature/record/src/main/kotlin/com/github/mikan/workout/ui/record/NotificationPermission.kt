package com.github.mikan.workout.ui.record

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect

internal enum class PermissionPrompt { None, Explain, OpenSettings }

internal fun permissionPrompt(sdk: Int, allowed: Boolean, asked: Boolean, saved: Boolean, later: Boolean): PermissionPrompt =
  when {
    allowed -> PermissionPrompt.None
    asked -> PermissionPrompt.OpenSettings
    sdk >= Build.VERSION_CODES.TIRAMISU && saved && !later -> PermissionPrompt.Explain
    else -> PermissionPrompt.None
  }

internal class NotificationPermission(val prompt: PermissionPrompt, val request: () -> Unit, val later: () -> Unit)

@Composable
internal fun rememberNotificationPermission(live: LiveRecording, saved: Boolean): NotificationPermission {
  var allowed by remember { mutableStateOf(live.allowed) }
  var asked by remember { mutableStateOf(live.askedPermission) }
  var later by rememberSaveable { mutableStateOf(false) }
  var hasSaved by rememberSaveable { mutableStateOf(false) }
  LaunchedEffect(saved) { if (saved) hasSaved = true }
  val launcher = rememberLauncherForActivityResult(RequestPermission()) {
    live.askedPermission = true
    asked = true
  }
  // 許可の確認や設定から戻ったときも、ここで読み直す
  LifecycleResumeEffect(live) {
    allowed = live.allowed
    live.refresh()
    onPauseOrDispose {}
  }
  return NotificationPermission(
    prompt = permissionPrompt(Build.VERSION.SDK_INT, allowed, asked, hasSaved, later),
    request = { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) },
    later = { later = true },
  )
}

@Composable
internal fun PermissionExplanation(onAllow: () -> Unit, onLater: () -> Unit) {
  Column(
    Modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp, vertical = 8.dp)
      .shadow(8.dp, RoundedCornerShape(16.dp))
      .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(16.dp))
      .padding(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text("記録中に、入力画面を開かずに次のセットを保存できるように、通知を使います。")
    Row(
      Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TextButton(onClick = onLater, modifier = Modifier.heightIn(min = 48.dp)) { Text("あとで") }
      Button(onClick = onAllow, modifier = Modifier.heightIn(min = 48.dp)) { Text("通知を許可") }
    }
  }
}

@Composable
internal fun PermissionGuide() {
  val context = LocalContext.current
  Column(
    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp)).padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text("通知が許可されていないので、記録中の表示と通知からの保存は使えません。")
    TextButton(
      onClick = {
        context.startActivity(
          Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
        )
      },
    ) { Text("設定を開く") }
  }
}
