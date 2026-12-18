package com.linguahook.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
  primary = DarkIndigoPrimary,
  onPrimary = DarkIndigoOnPrimary,
  primaryContainer = DarkIndigoPrimaryContainer,
  onPrimaryContainer = DarkIndigoOnPrimaryContainer,
  secondary = DarkEmeraldSecondary,
  onSecondary = DarkEmeraldOnSecondary,
  secondaryContainer = DarkEmeraldSecondaryContainer,
  onSecondaryContainer = DarkEmeraldOnSecondaryContainer,
  tertiary = DarkAmberTertiary,
  onTertiary = DarkAmberOnTertiary,
  tertiaryContainer = DarkAmberTertiaryContainer,
  onTertiaryContainer = DarkAmberOnTertiaryContainer,
  background = DarkBackground,
  onBackground = DarkOnBackground,
  surface = DarkSurface,
  onSurface = DarkOnSurface,
  surfaceVariant = DarkSurfaceVariant,
  onSurfaceVariant = DarkOnSurfaceVariant,
  outline = DarkOutline,
  error = DarkErrorRed
)

private val LightColorScheme = lightColorScheme(
  primary = IndigoPrimary,
  onPrimary = IndigoOnPrimary,
  primaryContainer = IndigoPrimaryContainer,
  onPrimaryContainer = IndigoOnPrimaryContainer,
  secondary = EmeraldSecondary,
  onSecondary = EmeraldOnSecondary,
  secondaryContainer = EmeraldSecondaryContainer,
  onSecondaryContainer = EmeraldOnSecondaryContainer,
  tertiary = AmberTertiary,
  onTertiary = AmberOnTertiary,
  tertiaryContainer = AmberTertiaryContainer,
  onTertiaryContainer = AmberOnTertiaryContainer,
  background = LightBackground,
  onBackground = LightOnBackground,
  surface = LightSurface,
  onSurface = LightOnSurface,
  surfaceVariant = LightSurfaceVariant,
  onSurfaceVariant = LightOnSurfaceVariant,
  outline = LightOutline,
  error = ErrorRed
)

val LinguaShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(22.dp)
)

@Composable
fun LinguaHookTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
  MaterialTheme(
    colorScheme = colorScheme,
    typography = LinguaTypography,
    shapes = LinguaShapes,
    content = content
  )
}
