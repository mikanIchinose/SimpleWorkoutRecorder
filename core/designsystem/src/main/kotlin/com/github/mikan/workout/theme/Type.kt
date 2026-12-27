package com.github.mikan.workout.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.unit.sp
import com.github.mikan.workout.designsystem.R

private val provider =
  GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs,
  )

private fun google(name: String, vararg weights: FontWeight) =
  weights.map { Font(GoogleFont(name), provider, it) }

// ponytail: 書体は Play Services から取る。初回の起動で取れるまでと、取れない端末では端末の書体で表示する。常に同じ見た目が要るなら res/font に同梱する
val BodyFont = FontFamily(google("Zen Kaku Gothic New", FontWeight.Medium, FontWeight.Bold))

val DisplayFont = FontFamily(google("Dela Gothic One", FontWeight.Normal))

/** 数字の太さは 600 だけ */
val NumberFont =
  FontFamily(
    google("Barlow Condensed", FontWeight.SemiBold) +
      Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.SemiBold)
  )

private fun body(size: Int, weight: FontWeight = FontWeight.Medium) =
  TextStyle(fontFamily = BodyFont, fontWeight = weight, fontSize = size.sp)

val Typography =
  Typography(
    titleLarge = body(22, FontWeight.Bold),
    titleMedium = body(18, FontWeight.Bold),
    titleSmall = body(16, FontWeight.Bold),
    bodyLarge = body(16),
    bodyMedium = body(14),
    bodySmall = body(12),
    labelLarge = body(15, FontWeight.Bold),
    labelMedium = body(13, FontWeight.Bold),
    labelSmall = body(11, FontWeight.Bold),
  )
