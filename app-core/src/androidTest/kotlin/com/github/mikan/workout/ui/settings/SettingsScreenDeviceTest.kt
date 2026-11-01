package com.github.mikan.workout.ui.settings

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.mikan.workout.recorder.LoginState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsScreenDeviceTest {
  @get:Rule val compose = createComposeRule()

  private val intentSender: IntentSender = run {
    val context = ApplicationProvider.getApplicationContext<Context>()
    PendingIntent.getActivity(context, 0, Intent(), PendingIntent.FLAG_IMMUTABLE).intentSender
  }

  private var consent: IntentSender? = null
  private var loggedOut = 0
  private var licensesOpened = false

  private fun show(login: LoginState, loggingOut: Boolean = false, logoutFailed: Boolean = false) {
    compose.setContent {
      SettingsContent(
        login = login,
        loggingOut = loggingOut,
        logoutFailed = logoutFailed,
        version = "1.0",
        onLogin = { consent = it },
        onLogout = { loggedOut++ },
        onOpenLicenses = { licensesOpened = true },
        onClose = {},
      )
    }
  }

  private fun click(text: String) = compose.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)

  private fun absent(text: String) = assertTrue(compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isEmpty())

  @Test
  fun ログイン済みならログアウトだけを出す() {
    show(LoginState.LoggedIn)
    compose.onNodeWithText("ログイン済み").assertExists()
    absent("Google でログイン")
    absent("ログアウトできませんでした")
    click("ログアウト")
    assertEquals(1, loggedOut)
  }

  @Test
  fun ログアウト中はもう一度押せない() {
    show(LoginState.LoggedIn, loggingOut = true)
    compose.onNodeWithText("ログアウト").assertIsNotEnabled()
  }

  @Test
  fun ログアウトに失敗したら文言を出す() {
    show(LoginState.LoggedIn, logoutFailed = true)
    compose.onNodeWithText("ログアウトできませんでした").assertExists()
  }

  @Test
  fun 未ログインならログインから同意画面へ進む() {
    show(LoginState.NeedsLogin(intentSender))
    compose.onNodeWithText("未ログイン").assertExists()
    absent("ログアウト")
    click("Google でログイン")
    assertEquals(intentSender, consent)
  }

  @Test
  fun 確認できないときはボタンを出さない() {
    show(LoginState.Unknown)
    compose.onNodeWithText("ログイン状態は不明").assertExists()
    absent("ログアウト")
    absent("Google でログイン")
  }

  @Test
  fun ライセンスとバージョンを出す() {
    show(LoginState.LoggedIn)
    compose.onNodeWithText("1.0").assertExists()
    click("ライセンス")
    assertTrue(licensesOpened)
  }
}
