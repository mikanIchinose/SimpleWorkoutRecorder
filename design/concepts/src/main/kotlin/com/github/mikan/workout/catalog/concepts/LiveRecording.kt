package com.github.mikan.workout.catalog.concepts

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.github.mikan.workout.catalog.Concept
import com.github.mikan.workout.recorder.EntryDraft
import com.github.mikan.workout.recorder.LoadType
import com.github.mikan.workout.theme.DisplayFont
import com.github.mikan.workout.theme.NumberFont
import com.github.mikan.workout.ui.CloseButton
import com.github.mikan.workout.ui.NumberStepper
import com.github.mikan.workout.ui.PendingBadge
import com.github.mikan.workout.ui.label
import kotlinx.coroutines.delay

/**
 * 通知と Live Updates から記録する試作。
 * 記録画面は feature/record の RecordScreen.kt（main 04a4c9b）を写し、仮データだけを使う。
 */
internal object LiveRecording : Concept {
  override val title = "通知から記録"
  override val fullscreen = true

  @Composable
  override fun Content() {
    val context = LocalContext.current
    var inputOpen by remember { mutableStateOf(LiveRecordingStore.inputOpen(context)) }
    var timing by remember { mutableStateOf(LiveRecordingStore.timing(context)) }
    var explainDismiss by remember { mutableStateOf(LiveRecordingStore.explainDismiss(context)) }
    var tick by remember { mutableIntStateOf(0) }

    if (!inputOpen) {
      SetupScreen(
        timing = timing,
        explainDismiss = explainDismiss,
        onTiming = {
          timing = it
          LiveRecordingStore.setTiming(context, it)
        },
        onExplainDismiss = {
          explainDismiss = it
          LiveRecordingStore.setExplainDismiss(context, it)
        },
        onReset = {
          LiveRecordingStore.resetSession(context)
          LiveRecordingNotifier.cancel(context)
          tick++
        },
        onOpen = {
          LiveRecordingStore.setInputOpen(context, true)
          inputOpen = true
          LiveRecordingNotifier.sync(context)
        },
        tick = tick,
      )
    } else {
      RecordCopy(
        timing = timing,
        explainDismiss = explainDismiss,
        onClose = {
          LiveRecordingStore.setInputOpen(context, false)
          inputOpen = false
          LiveRecordingNotifier.cancel(context)
        },
      )
    }
  }
}

@Composable
private fun SetupScreen(
  timing: PermissionTiming,
  explainDismiss: ExplainDismiss,
  onTiming: (PermissionTiming) -> Unit,
  onExplainDismiss: (ExplainDismiss) -> Unit,
  onReset: () -> Unit,
  onOpen: () -> Unit,
  tick: Int,
) {
  val context = LocalContext.current
  val sets = remember(tick) { LiveRecordingStore.sets(context) }
  Column(
    Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text("通知から記録", style = MaterialTheme.typography.titleLarge)
    Text(
      "仮のベンチプレス。入力画面を開いているあいだだけ Live Updates を出す。権限のタイミングを選んでから入力画面を開く。",
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text("権限を聞くタイミング", style = MaterialTheme.typography.titleMedium)
    PermissionTiming.entries.forEach { option ->
      val selected = option == timing
      Button(
        onClick = { onTiming(option) },
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(
          containerColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
          contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        ),
      ) { Text(option.label) }
    }
    Text("許可前の説明", style = MaterialTheme.typography.titleMedium)
    Text(
      "入力画面の下から出る。消える版は ${LiveRecordingStore.EXPLAIN_AUTO_DISMISS_MS / 1000} 秒、出る動きは ${LiveRecordingStore.EXPLAIN_SLIDE_MS}ms。",
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    ExplainDismiss.entries.forEach { option ->
      val selected = option == explainDismiss
      Button(
        onClick = { onExplainDismiss(option) },
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(
          containerColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
          contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        ),
      ) { Text(option.label) }
    }
    Text("仮の今日のセット: ${sets.size}件", style = MaterialTheme.typography.bodyMedium)
    sets.forEachIndexed { index, set -> Text("${index + 1} ${set.label()}") }
    Button(onClick = onReset, modifier = Modifier.fillMaxWidth()) { Text("仮データを最初に戻す") }
    Button(onClick = onOpen, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("入力画面を開く") }
  }
}

@Composable
private fun RecordCopy(timing: PermissionTiming, explainDismiss: ExplainDismiss, onClose: () -> Unit) {
  val context = LocalContext.current
  val activity = context as ComponentActivity
  var draft by remember { mutableStateOf(LiveRecordingStore.draft(context)) }
  var sets by remember { mutableStateOf(LiveRecordingStore.sets(context)) }
  var explain by remember { mutableStateOf(false) }
  var denied by remember { mutableStateOf(LiveRecordingStore.denied(context)) }
  var revision by remember { mutableIntStateOf(0) }

  fun reload() {
    draft = LiveRecordingStore.draft(context)
    sets = LiveRecordingStore.sets(context)
    denied = LiveRecordingStore.denied(context)
    revision++
  }

  fun notificationsGranted(): Boolean {
    if (Build.VERSION.SDK_INT < 33) return true
    return context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
  }

  val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
    LiveRecordingStore.markAsked(context, denied = !granted)
    denied = !granted
    explain = false
    LiveRecordingNotifier.sync(context)
    reload()
  }

  fun maybeAsk(reason: PermissionTiming) {
    if (timing != reason) return
    if (notificationsGranted()) {
      LiveRecordingNotifier.sync(context)
      return
    }
    if (LiveRecordingStore.asked(context)) return
    explain = true
  }

  LaunchedEffect(Unit) {
    LiveRecordingNotifier.ensureChannel(context)
    if (notificationsGranted()) LiveRecordingNotifier.sync(context)
    maybeAsk(PermissionTiming.OpenInput)
  }

  DisposableEffect(activity) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        reload()
        if (notificationsGranted()) LiveRecordingNotifier.sync(context)
      }
      if (event == Lifecycle.Event.ON_STOP) {
        maybeAsk(PermissionTiming.FirstLeave)
      }
    }
    activity.lifecycle.addObserver(observer)
    onDispose { activity.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(revision) {
    // 通知からの保存を画面の数字に合わせる
    draft = LiveRecordingStore.draft(context)
    sets = LiveRecordingStore.sets(context)
  }

  LaunchedEffect(explain, explainDismiss) {
    if (!explain || explainDismiss != ExplainDismiss.Auto) return@LaunchedEffect
    delay(LiveRecordingStore.EXPLAIN_AUTO_DISMISS_MS)
    if (explain) explain = false
  }

  val animationsOn = remember {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
  }
  val slideMs = if (animationsOn) LiveRecordingStore.EXPLAIN_SLIDE_MS else 0
  val density = LocalDensity.current
  val scroll = rememberScrollState()
  var explainHeight by remember { mutableStateOf(0.dp) }

  LaunchedEffect(explain, explainHeight) {
    if (explain && explainHeight > 0.dp) scroll.animateScrollTo(scroll.maxValue)
  }

  Box(
    Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .safeDrawingPadding(),
  ) {
  Column(
    Modifier
      .fillMaxSize()
      .verticalScroll(scroll)
      .padding(horizontal = 20.dp, vertical = 8.dp)
      .padding(bottom = if (explain) explainHeight else 0.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(LiveRecordingStore.EXERCISE, style = TextStyle(fontFamily = DisplayFont, fontSize = 24.sp))
        Text("前回 10/28", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
      }
      CloseButton(onClose)
    }
    PreviousSets()
    EntryForm(draft) {
      draft = it
      LiveRecordingStore.setDraft(context, it)
      if (notificationsGranted()) LiveRecordingNotifier.sync(context)
    }
    Button(
      onClick = {
        LiveRecordingStore.saveFromDraft(context, "screen")
        reload()
        if (notificationsGranted()) LiveRecordingNotifier.sync(context)
        maybeAsk(PermissionTiming.AfterFirstSave)
      },
      enabled = draft.toEntry() != null,
      modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
      shape = RoundedCornerShape(14.dp),
      colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
    ) {
      Text("${sets.size + 1}セット目を保存", style = MaterialTheme.typography.titleMedium)
    }
    if (denied) {
      Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text("通知が許可されていないので、記録中の表示と通知からの保存は使えません。")
        TextButton(onClick = {
          context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
              .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
              .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
          )
        }) { Text("設定を開く") }
      }
    }
    if (sets.isNotEmpty()) {
      Text("今日のセット", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
      sets.forEachIndexed { index, set -> TodaySetRow(index + 1, set) }
    }
    Text(
      "試作: 通知=${if (notificationsGranted()) "許可" else "未許可"} 昇格=${LiveRecordingNotifier.promoted(context)} 最終保存=${LiveRecordingStore.lastSaveSource(context)} 説明=${explainDismiss.label}",
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      style = MaterialTheme.typography.bodySmall,
    )
  }

    AnimatedVisibility(
      visible = explain,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .onSizeChanged { explainHeight = with(density) { it.height.toDp() } },
      enter = slideInVertically(
        animationSpec = tween(slideMs, easing = FastOutSlowInEasing),
        initialOffsetY = { it },
      ) + fadeIn(tween(slideMs)),
      exit = slideOutVertically(
        animationSpec = tween(slideMs, easing = FastOutSlowInEasing),
        targetOffsetY = { it },
      ) + fadeOut(tween(slideMs)),
    ) {
      PermissionExplainBar(
        onAllow = {
          explain = false
          if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
          else {
            LiveRecordingStore.markAsked(context, denied = false)
            LiveRecordingNotifier.sync(context)
          }
        },
        onLater = { explain = false },
      )
    }
  }
}

@Composable
private fun PermissionExplainBar(onAllow: () -> Unit, onLater: () -> Unit) {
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
private fun PreviousSets() {
  Column(
    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    listOf("負荷 40kg × 10回", "負荷 42.5kg × 8回", "負荷 42.5kg × 8回", "負荷 40kg × 10回").forEachIndexed { index, line ->
      Text("${index + 1}. $line", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
  }
}

@Composable
private fun EntryForm(draft: EntryDraft, onChange: (EntryDraft) -> Unit) {
  if (draft.usable.size > 1) {
    // この試作はベンチプレスだけなので切り替えは出ない
  }
  if (draft.loadType != LoadType.Bodyweight) {
    NumberStepper(
      title = "重量 (kg)",
      value = draft.kgText,
      keyboardType = KeyboardType.Decimal,
      decrementLabel = "−2.5",
      incrementLabel = "+2.5",
      onValueChange = { onChange(draft.copy(kgText = it)) },
      onStep = { onChange(draft.stepKg(it)) },
      height = 64.dp,
      sideWidth = 84.dp,
      valueSize = 38.sp,
      sideSize = 20.sp,
    )
  }
  NumberStepper(
    title = "回数",
    value = draft.repsText,
    keyboardType = KeyboardType.Number,
    decrementLabel = "−1",
    incrementLabel = "+1",
    onValueChange = { onChange(draft.copy(repsText = it)) },
    onStep = { onChange(draft.stepReps(it)) },
    height = 64.dp,
    sideWidth = 84.dp,
    valueSize = 38.sp,
    sideSize = 20.sp,
  )
}

@Composable
private fun TodaySetRow(number: Int, set: SavedSet) {
  Row(
    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text("$number", color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = NumberFont, fontSize = 18.sp))
    Text(set.label(), Modifier.weight(1f))
    PendingBadge()
  }
}
