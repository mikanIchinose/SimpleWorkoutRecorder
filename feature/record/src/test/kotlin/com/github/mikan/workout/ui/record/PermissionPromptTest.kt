package com.github.mikan.workout.ui.record

import kotlin.test.Test
import kotlin.test.assertEquals

class PermissionPromptTest {
  private fun prompt(sdk: Int = 33, allowed: Boolean = false, asked: Boolean = false, saved: Boolean = false, later: Boolean = false) =
    permissionPrompt(sdk, allowed, asked, saved, later)

  @Test
  fun `セットを保存するまで、許可の説明を出さない`() {
    assertEquals(PermissionPrompt.None, prompt(saved = false))
    assertEquals(PermissionPrompt.Explain, prompt(saved = true))
  }

  @Test
  fun `「あとで」を押したら、次に保存しても説明を出さない`() = assertEquals(PermissionPrompt.None, prompt(saved = true, later = true))

  @Test
  fun `許可されていれば何も出さない`() {
    assertEquals(PermissionPrompt.None, prompt(allowed = true, saved = true))
    assertEquals(PermissionPrompt.None, prompt(allowed = true, asked = true, saved = true))
  }

  @Test
  fun `確認を出した後に通知を使えなければ、保存する前から設定へ案内する`() {
    assertEquals(PermissionPrompt.OpenSettings, prompt(asked = true))
    assertEquals(PermissionPrompt.OpenSettings, prompt(asked = true, saved = true, later = true))
  }

  @Test
  fun `許可の確認がない Android 12 以前では何も出さない`() = assertEquals(PermissionPrompt.None, prompt(sdk = 32, saved = true))
}
