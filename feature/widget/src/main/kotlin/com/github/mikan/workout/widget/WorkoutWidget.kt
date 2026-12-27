package com.github.mikan.workout.widget

import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.background
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.github.mikan.workout.recorder.WorkoutRecorder
import com.github.mikan.workout.theme.DarkColorScheme
import com.github.mikan.workout.theme.DarkWorkoutColors
import com.github.mikan.workout.theme.LightColorScheme
import com.github.mikan.workout.theme.LightWorkoutColors
import kotlinx.coroutines.flow.first

/** MainActivity はこのモジュールを参照する側にいるので、名前で指す。app-core のテストで一致を確かめる */
const val MAIN_ACTIVITY = "com.github.mikan.workout.MainActivity"

suspend fun updateWorkoutWidgets(context: Context) = WorkoutWidget().updateAll(context)

class WorkoutWidgetReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget = WorkoutWidget()
}

/** 実機の2、3、4セル幅(約 190、290、395dp)の間で切り替える。高さは変えられないので見ない */
private val OneMonth = DpSize(170.dp, 50.dp)
private val TwoMonths = DpSize(250.dp, 50.dp)
private val ThreeMonths = DpSize(340.dp, 50.dp)

class WorkoutWidget : GlanceAppWidget() {
  override val sizeMode = SizeMode.Responsive(setOf(OneMonth, TwoMonths, ThreeMonths))

  override suspend fun provideGlance(context: Context, id: GlanceId) {
    val calendars = WorkoutRecorder.get(context).setCalendar()
    val initial = calendars.first()
    provideContent {
      // セッションの間は updateAll で provideGlance が走らないので、ここで流れを受ける
      val calendar by calendars.collectAsState(initial)
      val width = LocalSize.current.width
      val count = if (width >= ThreeMonths.width) 3 else if (width >= TwoMonths.width) 2 else 1
      val narrow = count == 1
      val months = calendar.months().takeLast(count)
      val bitmap = remember(calendar, count) { drawCalendar(context, calendar, months) }
      val header = calendar.header()
      Column(
        GlanceModifier.fillMaxSize()
          .appWidgetBackground()
          .background(LightColorScheme.surface, DarkColorScheme.surface)
          .cornerRadius(20.dp)
          .padding(14.dp)
          .clickable(actionStartActivity(ComponentName(context, MAIN_ACTIVITY))),
      ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          // 狭いと1行に収まらないので、ピルと日付で伝わる見出しを省いて文字も小さくする
          header.label?.takeUnless { narrow }?.let {
            Text(it, style = TextStyle(color = Muted, fontSize = 13.sp))
            Spacer(GlanceModifier.width(6.dp))
          }
          Text(header.title, GlanceModifier.defaultWeight(), style = TextStyle(color = Foreground, fontSize = if (narrow) 18.sp else 21.sp, fontWeight = FontWeight.Bold))
          header.pill?.let { Pill(it, header.done) }
        }
        Spacer(GlanceModifier.height(10.dp))
        Image(
          ImageProvider(bitmap),
          contentDescription = if (narrow) "今月のカレンダー" else "今月までの${count}か月のカレンダー",
          GlanceModifier.fillMaxWidth().defaultWeight(),
          contentScale = ContentScale.Fit,
        )
      }
    }
  }
}

@androidx.compose.runtime.Composable
private fun Pill(text: String, done: Boolean) {
  val background = if (done) GlanceModifier.background(LightWorkoutColors.okBackground, DarkWorkoutColors.okBackground) else GlanceModifier.background(Color(0xFFE9EDEB), Color(0xFF26302D))
  Box(background.cornerRadius(999.dp).padding(horizontal = 10.dp, vertical = 4.dp)) {
    Text(text, style = TextStyle(color = if (done) Ok else Foreground, fontSize = 13.sp, fontWeight = FontWeight.Bold))
  }
}

private val Foreground = ColorProvider(LightColorScheme.onSurface, DarkColorScheme.onSurface)
private val Muted = ColorProvider(LightColorScheme.onSurfaceVariant, DarkColorScheme.onSurfaceVariant)
private val Ok = ColorProvider(LightWorkoutColors.ok, DarkWorkoutColors.ok)
