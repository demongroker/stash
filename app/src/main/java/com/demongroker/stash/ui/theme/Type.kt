package com.demongroker.stash.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** System font; all numbers carry the tabular-figures feature ("tnum"). */
val StashTypography = Typography(
  displaySmall = TextStyle(
    fontSize = 28.sp,
    lineHeight = 34.sp,
    fontWeight = FontWeight.Bold,
    fontFeatureSettings = "tnum",
  ),
  titleLarge = TextStyle(
    fontSize = 20.sp,
    lineHeight = 26.sp,
    fontWeight = FontWeight.SemiBold,
    fontFeatureSettings = "tnum",
  ),
  bodyLarge = TextStyle(
    fontSize = 15.sp,
    lineHeight = 22.sp,
    fontWeight = FontWeight.Normal,
    fontFeatureSettings = "tnum",
  ),
  labelMedium = TextStyle(
    fontSize = 12.sp,
    lineHeight = 16.sp,
    fontWeight = FontWeight.Medium,
    letterSpacing = 0.6.sp,
    fontFeatureSettings = "tnum",
  ),
  // M3 defaults for any style not listed above (Snackbar uses bodyMedium) are
  // Roboto-based. Declaring them here with null fontFamily keeps every text in
  // the app on the same system font and keeps numbers tabular.
  bodyMedium = TextStyle(
    fontSize = 14.sp,
    lineHeight = 20.sp,
    fontWeight = FontWeight.Normal,
    fontFeatureSettings = "tnum",
  ),
  bodySmall = TextStyle(
    fontSize = 12.sp,
    lineHeight = 16.sp,
    fontWeight = FontWeight.Normal,
    fontFeatureSettings = "tnum",
  ),
  labelLarge = TextStyle(
    fontSize = 14.sp,
    lineHeight = 20.sp,
    fontWeight = FontWeight.Medium,
    fontFeatureSettings = "tnum",
  ),
  titleMedium = TextStyle(
    fontSize = 16.sp,
    lineHeight = 24.sp,
    fontWeight = FontWeight.SemiBold,
    fontFeatureSettings = "tnum",
  ),
)
