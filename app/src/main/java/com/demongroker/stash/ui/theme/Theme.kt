package com.demongroker.stash.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Stash design tokens — dark first. Every colour here comes from the v1 spec. */
object Palette {
  val Ink = Color(0xFF0B0E13)
  val Surface = Color(0xFF141A22)
  val Elevated = Color(0xFF1C232E)
  val Hairline = Color(0xFF242C38)
  val Mint = Color(0xFF3DDC97)
  val OnMint = Color(0xFF06231A)
  val Violet = Color(0xFF7C5CFF)
  val Warn = Color(0xFFFFB020)
  val ErrorRed = Color(0xFFFF5A5A)
  val TextPrimary = Color(0xFFF2F5F8)
  val TextSecondary = Color(0xFF9AA6B2)
  val TextTertiary = Color(0xFF66717E)

  // Light theme: paper + accents darkened 8%.
  val Paper = Color(0xFFFBFAF8)
  val LightSurface = Color(0xFFFFFFFF)
  val LightElevated = Color(0xFFF2F0EC)
  val LightHairline = Color(0xFFDCD9D3)
  val MintLight = Color(0xFF38CA8B)
  val VioletLight = Color(0xFF7255EB)
  val WarnLight = Color(0xFFEBA21D)
  val ErrorLight = Color(0xFFEB5353)
  val InkOnLight = Color(0xFF12161C)
  val InkSecondary = Color(0xFF5A6572)
}

private val DarkColors = darkColorScheme(
  primary = Palette.Mint,
  onPrimary = Palette.OnMint,
  primaryContainer = Palette.Elevated,
  onPrimaryContainer = Palette.Mint,
  secondary = Palette.Violet,
  onSecondary = Color.White,
  tertiary = Palette.Warn,
  error = Palette.ErrorRed,
  onError = Color.Black,
  background = Palette.Ink,
  onBackground = Palette.TextPrimary,
  surface = Palette.Surface,
  onSurface = Palette.TextPrimary,
  surfaceVariant = Palette.Elevated,
  onSurfaceVariant = Palette.TextSecondary,
  surfaceContainer = Palette.Elevated,
  surfaceContainerHigh = Palette.Elevated,
  outline = Palette.Hairline,
  outlineVariant = Palette.Hairline,
)

private val LightColors = lightColorScheme(
  primary = Palette.MintLight,
  onPrimary = Color.White,
  primaryContainer = Palette.LightElevated,
  onPrimaryContainer = Palette.InkOnLight,
  secondary = Palette.VioletLight,
  onSecondary = Color.White,
  tertiary = Palette.WarnLight,
  error = Palette.ErrorLight,
  onError = Color.White,
  background = Palette.Paper,
  onBackground = Palette.InkOnLight,
  surface = Palette.LightSurface,
  onSurface = Palette.InkOnLight,
  surfaceVariant = Palette.LightElevated,
  onSurfaceVariant = Palette.InkSecondary,
  surfaceContainer = Palette.LightElevated,
  surfaceContainerHigh = Palette.LightElevated,
  outline = Palette.LightHairline,
  outlineVariant = Palette.LightHairline,
)

@Composable
fun StashTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  MaterialTheme(
    colorScheme = if (darkTheme) DarkColors else LightColors,
    typography = StashTypography,
    content = content,
  )
}
