package com.github.mikan.workout.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.github.mikan.workout.recorder.SetCalendar
import com.github.mikan.workout.theme.DarkColorScheme
import com.github.mikan.workout.theme.LightColorScheme
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

private const val CELL = 12f
private const val GAP = 1.5f
private const val MONTH_GAP = 10f
private const val LABEL = 11f
private const val LABEL_GAP = 3f
private const val RADIUS = 2f
private const val OUTLINE = 1.5f

/** 6週の月でも高さが変わらないよう、常に6段を確保する */
private const val WEEKS = 6
private const val COLUMNS = 7
private val MONTH_WIDTH = COLUMNS * CELL + (COLUMNS - 1) * GAP
private val GRID_HEIGHT = WEEKS * CELL + (WEEKS - 1) * GAP

private data class GridColors(val label: Color, val future: Color, val empty: Color, val few: Color, val some: Color, val many: Color, val today: Color)

private val DarkGrid = GridColors(
  label = DarkColorScheme.onSurfaceVariant,
  future = Color(0xFF212A28),
  empty = Color(0xFF26302D),
  few = Color(0xFF2F6B52),
  some = Color(0xFF55A17D),
  many = Color(0xFF7FD6A8),
  today = Color(0xFFFFFFFF),
)

private val LightGrid = GridColors(
  label = LightColorScheme.onSurfaceVariant,
  future = Color(0xFFF0F3F2),
  empty = Color(0xFFE4E9E7),
  few = Color(0xFFA5D4BC),
  some = Color(0xFF5BA283),
  many = Color(0xFF1D6F49),
  today = LightColorScheme.onSurface,
)

/**
 * 色を焼き込むので、昼夜の切り替えは次の更新まで反映されない。
 * ponytail: 周期更新の 30 分が上限。すぐ追従させたくなったら昼夜2枚を持つ
 *
 * 1か月だけのときは今月と分かるので月の見出しを省き、そのぶんマスを大きく見せる
 */
internal fun drawCalendar(context: Context, calendar: SetCalendar, months: List<LocalDate>): Bitmap {
  val labeled = months.size > 1
  val gridTop = if (labeled) LABEL + LABEL_GAP else 0f
  val width = months.size * MONTH_WIDTH + (months.size - 1) * MONTH_GAP
  val height = gridTop + GRID_HEIGHT
  val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
  val colors = if (night) DarkGrid else LightGrid
  val density = context.resources.displayMetrics.density
  val bitmap = Bitmap.createBitmap((width * density).toInt(), (height * density).toInt(), Bitmap.Config.ARGB_8888)
  val canvas = Canvas(bitmap).apply { scale(density, density) }
  val fill = Paint(Paint.ANTI_ALIAS_FLAG)
  val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = colors.label.toArgb()
    textSize = LABEL
  }
  val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeWidth = OUTLINE
    color = colors.today.toArgb()
  }

  months.forEachIndexed { index, first ->
    val left = index * (MONTH_WIDTH + MONTH_GAP)
    if (labeled) canvas.drawText("${first.month.ordinal + 1}月", left, LABEL - text.descent() / 2, text)
    val offset = sundayColumn(first)
    repeat(daysIn(first)) { i ->
      val slot = offset + i
      val x = left + slot % COLUMNS * (CELL + GAP)
      val y = gridTop + slot / COLUMNS * (CELL + GAP)
      val cell = calendar.cell(first.plus(i, DateTimeUnit.DAY))
      fill.color = when (cell) {
        Cell.Future -> colors.future
        Cell.Empty, Cell.Today -> colors.empty
        Cell.Few -> colors.few
        Cell.Some -> colors.some
        Cell.Many -> colors.many
      }.toArgb()
      val rect = RectF(x, y, x + CELL, y + CELL)
      canvas.drawRoundRect(rect, RADIUS, RADIUS, fill)
      if (cell == Cell.Today) {
        rect.inset(OUTLINE / 2, OUTLINE / 2)
        canvas.drawRoundRect(rect, RADIUS, RADIUS, outline)
      }
    }
  }
  return bitmap
}
