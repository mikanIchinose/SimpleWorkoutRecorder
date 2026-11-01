package com.github.mikan.workout.widget

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.background
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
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
import com.github.mikan.workout.MainActivity
import com.github.mikan.workout.recorder.WorkoutRecorder
import com.github.mikan.workout.theme.DarkColorScheme
import com.github.mikan.workout.theme.DarkWorkoutColors
import com.github.mikan.workout.theme.LightColorScheme
import com.github.mikan.workout.theme.LightWorkoutColors
import kotlinx.coroutines.flow.first

class WorkoutWidgetReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget = WorkoutWidget()
}

class WorkoutWidget : GlanceAppWidget() {
  override suspend fun provideGlance(context: Context, id: GlanceId) {
    val calendars = WorkoutRecorder.get(context).setCalendar()
    val initial = calendars.first()
    provideContent {
      // セッションの間は updateAll で provideGlance が走らないので、ここで流れを受ける
      val calendar by calendars.collectAsState(initial)
      val bitmap = remember(calendar) { drawCalendar(context, calendar) }
      val header = calendar.header()
      Column(
        GlanceModifier.fillMaxSize()
          .appWidgetBackground()
          .background(LightColorScheme.surface, DarkColorScheme.surface)
          .cornerRadius(20.dp)
          .padding(14.dp)
          .clickable(actionStartActivity<MainActivity>()),
      ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          header.label?.let {
            Text(it, style = TextStyle(color = Muted, fontSize = 13.sp))
            Spacer(GlanceModifier.width(6.dp))
          }
          Text(header.title, GlanceModifier.defaultWeight(), style = TextStyle(color = Foreground, fontSize = 21.sp, fontWeight = FontWeight.Bold))
          header.pill?.let { Pill(it, header.done) }
        }
        Spacer(GlanceModifier.height(10.dp))
        Image(
          ImageProvider(bitmap),
          contentDescription = "今月までの3か月のカレンダー",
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
