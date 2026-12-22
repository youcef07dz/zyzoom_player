package com.f2w.subframe.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SubFrameColorScheme = darkColorScheme(
  primary = ElectricCyan,
  onPrimary = OnElectricCyan,
  primaryContainer = CyanMuted,
  onPrimaryContainer = ElectricCyan,
  secondary = SkyAccent,
  onSecondary = OnElectricCyan,
  secondaryContainer = SlateElevated,
  onSecondaryContainer = TextPrimary,
  background = OledBlack,
  onBackground = TextPrimary,
  surface = ObsidianSurface,
  onSurface = TextPrimary,
  surfaceVariant = SlateSurface,
  onSurfaceVariant = TextSecondary,
  surfaceContainerLowest = OledBlack,
  surfaceContainerLow = ObsidianSurface,
  surfaceContainer = SlateSurface,
  surfaceContainerHigh = SlateElevated,
  surfaceContainerHighest = SlateHighest,
  outline = HairlineBorder,
  outlineVariant = HairlineBorder.copy(alpha = 0.6f),
  error = CinemaError,
  onError = OledBlack
)

private val SubFrameShapes = Shapes(
  small = RoundedCornerShape(8.dp),
  medium = RoundedCornerShape(14.dp),
  large = RoundedCornerShape(20.dp),
  extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SubFrameTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = SubFrameColorScheme,
    typography = SubFrameTypography,
    shapes = SubFrameShapes,
    content = content
  )
}
