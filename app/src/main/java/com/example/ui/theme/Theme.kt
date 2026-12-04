package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val CinemaDarkColorScheme =
  darkColorScheme(
    primary = CinemaAccent,
    onPrimary = CinemaTextPrimary,
    primaryContainer = CinemaAccentContainer,
    onPrimaryContainer = CinemaAccentBright,
    secondary = CinemaBgSecondary,
    onSecondary = CinemaTextPrimary,
    secondaryContainer = CinemaCard,
    onSecondaryContainer = CinemaTextPrimary,
    tertiary = CinemaSuccess,
    onTertiary = CinemaBgPrimary,
    background = CinemaBgPrimary,
    onBackground = CinemaTextPrimary,
    surface = CinemaBgSecondary,
    onSurface = CinemaTextPrimary,
    surfaceVariant = CinemaCard,
    onSurfaceVariant = CinemaTextSecondary,
    outline = CinemaBorder,
    error = CinemaError,
    onError = CinemaTextPrimary,
    errorContainer = CinemaErrorContainer,
    onErrorContainer = CinemaError,
  )

private val CinemaShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

@Composable
fun SmartXCinemaTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = CinemaDarkColorScheme,
    typography = CinemaTypography,
    shapes = CinemaShapes,
    content = content,
  )
}
