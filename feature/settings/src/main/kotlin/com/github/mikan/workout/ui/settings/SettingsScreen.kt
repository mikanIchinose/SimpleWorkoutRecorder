package com.github.mikan.workout.ui.settings

import android.content.IntentSender
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.mikan.workout.recorder.LoginState
import com.github.mikan.workout.theme.NumberFont
import com.github.mikan.workout.theme.workoutColors
import com.github.mikan.workout.ui.CloseButton

@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onOpenLicenses: () -> Unit, onClose: () -> Unit) {
  val login by viewModel.login.collectAsStateWithLifecycle()
  val loggingOut by viewModel.loggingOut.collectAsStateWithLifecycle()
  val logoutFailed by viewModel.logoutFailed.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val consent = rememberLauncherForActivityResult(StartIntentSenderForResult()) { viewModel.onConsentFinished() }

  LaunchedEffect(viewModel) { viewModel.refresh() }

  SettingsContent(
    login = login,
    loggingOut = loggingOut,
    logoutFailed = logoutFailed,
    version = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty(),
    onLogin = { consent.launch(IntentSenderRequest.Builder(it).build()) },
    onLogout = viewModel::logout,
    onOpenLicenses = onOpenLicenses,
    onClose = onClose,
  )
}

@Composable
internal fun SettingsContent(
  login: LoginState,
  loggingOut: Boolean,
  logoutFailed: Boolean,
  version: String,
  onLogin: (IntentSender) -> Unit,
  onLogout: () -> Unit,
  onOpenLicenses: () -> Unit,
  onClose: () -> Unit,
) {
  SubScreen("設定", onClose, isModal = true) {
    LoginCard(login, loggingOut, logoutFailed, onLogin, onLogout)
    Surface(onOpenLicenses, shape = CardShape, color = MaterialTheme.colorScheme.surface) {
      Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("ライセンス", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Icon(
          Icons.AutoMirrored.Outlined.KeyboardArrowRight,
          null,
          Modifier.size(22.dp),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    Surface(shape = CardShape, color = MaterialTheme.colorScheme.surface) {
      Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("アプリバージョン", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(
          version,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontFamily = NumberFont,
          style = MaterialTheme.typography.bodyLarge,
        )
      }
    }
  }
}

@Composable
private fun LoginCard(
  login: LoginState,
  loggingOut: Boolean,
  logoutFailed: Boolean,
  onLogin: (IntentSender) -> Unit,
  onLogout: () -> Unit,
) {
  val colors = MaterialTheme.workoutColors
  val buttonShape = RoundedCornerShape(14.dp)
  Surface(shape = CardShape, color = MaterialTheme.colorScheme.surface) {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      when (login) {
        LoginState.LoggedIn -> {
          LoginStatus(Icons.Outlined.CloudDone, colors.ok, "ログイン済み", "セットはスプレッドシートへ反映される")
          OutlinedButton(
            onClick = onLogout,
            enabled = !loggingOut,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = buttonShape,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          ) {
            Text("ログアウト", color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleSmall)
          }
        }
        is LoginState.NeedsLogin -> {
          LoginStatus(Icons.Outlined.CloudOff, colors.warn, "未ログイン", "セットは端末に溜まり、ログインするとシートへ反映される")
          Button(
            onClick = { onLogin(login.consent) },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = buttonShape,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
          ) {
            Text("Google でログイン", style = MaterialTheme.typography.titleMedium)
          }
        }
        LoginState.Unknown -> LoginStatus(
          Icons.Outlined.CloudQueue,
          MaterialTheme.colorScheme.onSurfaceVariant,
          "ログイン状態は不明",
          "確認できないあいだも、セットは端末に残る",
        )
      }
      if (logoutFailed) {
        Text("ログアウトできませんでした", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
      }
    }
  }
}

@Composable
private fun LoginStatus(icon: ImageVector, tint: Color, title: String, description: String) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Icon(icon, null, Modifier.size(24.dp), tint = tint)
    Text(title, style = MaterialTheme.typography.titleMedium)
  }
  Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

internal val CardShape = RoundedCornerShape(16.dp)

/** 設定とライセンスで共通の、見出しのある画面。Modal で開く画面は右端に閉じるボタン、Push で開く画面は左端に戻る矢印を置く */
@Composable
internal fun SubScreen(title: String, onClose: () -> Unit, isModal: Boolean, content: @Composable ColumnScope.() -> Unit) {
  Column(
    Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .safeDrawingPadding()
      .padding(horizontal = 20.dp, vertical = 8.dp),
  ) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      if (!isModal) IconButton(onClose) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "戻る") }
      Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
      if (isModal) CloseButton(onClose)
    }
    Column(
      Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      content = content,
    )
  }
}
