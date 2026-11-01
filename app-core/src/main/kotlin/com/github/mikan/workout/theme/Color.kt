package com.github.mikan.workout.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

internal val DarkColorScheme =
  darkColorScheme(
    background = Color(0xFF141A19),
    onBackground = Color(0xFFEAF0EE),
    surface = Color(0xFF1C2422),
    onSurface = Color(0xFFEAF0EE),
    surfaceContainer = Color(0xFF26302D),
    onSurfaceVariant = Color(0xFF9FAFAA),
    outline = Color(0xFF36423F),
    primary = Color(0xFF7FB0F5),
    onPrimary = Color(0xFF0B1B33),
    error = Color(0xFFF0584A),
    onError = Color(0xFF1B0806),
  )

internal val LightColorScheme =
  lightColorScheme(
    background = Color(0xFFE9EDEB),
    onBackground = Color(0xFF18211F),
    surface = Color(0xFFF8FAF9),
    onSurface = Color(0xFF18211F),
    surfaceContainer = Color(0xFFFFFFFF),
    onSurfaceVariant = Color(0xFF5A6A66),
    outline = Color(0xFFCCD5D2),
    primary = Color(0xFF1D5CB4),
    onPrimary = Color(0xFFFFFFFF),
    error = Color(0xFFD3382B),
    onError = Color(0xFFFFFFFF),
  )

/** Material の枠にない色 */
@Immutable
data class WorkoutColors(
  val ok: Color,
  val okBackground: Color,
  val warn: Color,
  val warnBackground: Color,
  val body: Color,
  val muscle: Color,
)

internal val DarkWorkoutColors =
  WorkoutColors(
    ok = Color(0xFF7FD6A8),
    okBackground = Color(0xFF143026),
    warn = Color(0xFFF3C56E),
    warnBackground = Color(0xFF3B2D10),
    body = Color(0xFF2C3734),
    muscle = Color(0xFF4D5C58),
  )

internal val LightWorkoutColors =
  WorkoutColors(
    ok = Color(0xFF1D6F49),
    okBackground = Color(0xFFD8EFE2),
    warn = Color(0xFF8F5A00),
    warnBackground = Color(0xFFFBECCB),
    body = Color(0xFFD3DBD8),
    muscle = Color(0xFFAEBBB7),
  )

internal val LocalWorkoutColors = staticCompositionLocalOf { DarkWorkoutColors }

val MaterialTheme.workoutColors: WorkoutColors
  @Composable @ReadOnlyComposable get() = LocalWorkoutColors.current
