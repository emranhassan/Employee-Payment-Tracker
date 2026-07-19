package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

@Composable
fun TaskPaymentTheme(
    themeMode: String = "System",
    accentColor: String = "Natural",
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        "Light" -> false
        "Dark" -> true
        else -> isSystemInDarkTheme()
    }

    val colorScheme = when (accentColor) {
        "Natural" -> {
            if (darkTheme) {
                darkColorScheme(
                    primary = NaturalPrimaryDark,
                    onPrimary = NaturalOnPrimaryDark,
                    primaryContainer = NaturalPrimaryContainerDark,
                    onPrimaryContainer = NaturalOnPrimaryContainerDark,
                    background = NeutralBackgroundDark,
                    surface = NeutralSurfaceDark,
                    onSurface = NeutralBackgroundLight,
                    error = ErrorRed
                )
            } else {
                lightColorScheme(
                    primary = NaturalPrimaryLight,
                    onPrimary = NaturalOnPrimaryLight,
                    primaryContainer = NaturalPrimaryContainerLight,
                    onPrimaryContainer = NaturalOnPrimaryContainerLight,
                    background = NeutralBackgroundLight,
                    surface = NeutralSurfaceLight,
                    onSurface = NeutralBackgroundDark,
                    error = ErrorRed
                )
            }
        }
        "Blue" -> {
            if (darkTheme) {
                darkColorScheme(
                    primary = BluePrimaryDark,
                    onPrimary = BlueOnPrimaryDark,
                    primaryContainer = BluePrimaryContainerDark,
                    onPrimaryContainer = BlueOnPrimaryContainerDark,
                    background = NeutralBackgroundDark,
                    surface = NeutralSurfaceDark,
                    onSurface = NeutralBackgroundLight,
                    error = ErrorRed
                )
            } else {
                lightColorScheme(
                    primary = BluePrimaryLight,
                    onPrimary = BlueOnPrimaryLight,
                    primaryContainer = BluePrimaryContainerLight,
                    onPrimaryContainer = BlueOnPrimaryContainerLight,
                    background = NeutralBackgroundLight,
                    surface = NeutralSurfaceLight,
                    onSurface = NeutralBackgroundDark,
                    error = ErrorRed
                )
            }
        }
        "Green" -> {
            if (darkTheme) {
                darkColorScheme(
                    primary = GreenPrimaryDark,
                    onPrimary = GreenOnPrimaryDark,
                    primaryContainer = GreenPrimaryContainerDark,
                    onPrimaryContainer = GreenOnPrimaryContainerDark,
                    background = NeutralBackgroundDark,
                    surface = NeutralSurfaceDark,
                    onSurface = NeutralBackgroundLight,
                    error = ErrorRed
                )
            } else {
                lightColorScheme(
                    primary = GreenPrimaryLight,
                    onPrimary = GreenOnPrimaryLight,
                    primaryContainer = GreenPrimaryContainerLight,
                    onPrimaryContainer = GreenOnPrimaryContainerLight,
                    background = NeutralBackgroundLight,
                    surface = NeutralSurfaceLight,
                    onSurface = NeutralBackgroundDark,
                    error = ErrorRed
                )
            }
        }
        "Orange" -> {
            if (darkTheme) {
                darkColorScheme(
                    primary = OrangePrimaryDark,
                    onPrimary = OrangeOnPrimaryDark,
                    primaryContainer = OrangePrimaryContainerDark,
                    onPrimaryContainer = OrangeOnPrimaryContainerDark,
                    background = NeutralBackgroundDark,
                    surface = NeutralSurfaceDark,
                    onSurface = NeutralBackgroundLight,
                    error = ErrorRed
                )
            } else {
                lightColorScheme(
                    primary = OrangePrimaryLight,
                    onPrimary = OrangeOnPrimaryLight,
                    primaryContainer = OrangePrimaryContainerLight,
                    onPrimaryContainer = OrangeOnPrimaryContainerLight,
                    background = NeutralBackgroundLight,
                    surface = NeutralSurfaceLight,
                    onSurface = NeutralBackgroundDark,
                    error = ErrorRed
                )
            }
        }
        "Slate" -> {
            if (darkTheme) {
                darkColorScheme(
                    primary = SlatePrimaryDark,
                    onPrimary = SlateOnPrimaryDark,
                    primaryContainer = SlatePrimaryContainerDark,
                    onPrimaryContainer = SlateOnPrimaryContainerDark,
                    background = NeutralBackgroundDark,
                    surface = NeutralSurfaceDark,
                    onSurface = NeutralBackgroundLight,
                    error = ErrorRed
                )
            } else {
                lightColorScheme(
                    primary = SlatePrimaryLight,
                    onPrimary = SlateOnPrimaryLight,
                    primaryContainer = SlatePrimaryContainerLight,
                    onPrimaryContainer = SlateOnPrimaryContainerLight,
                    background = NeutralBackgroundLight,
                    surface = NeutralSurfaceLight,
                    onSurface = NeutralBackgroundDark,
                    error = ErrorRed
                )
            }
        }
        else -> { // "Natural" fallback
            if (darkTheme) {
                darkColorScheme(
                    primary = NaturalPrimaryDark,
                    onPrimary = NaturalOnPrimaryDark,
                    primaryContainer = NaturalPrimaryContainerDark,
                    onPrimaryContainer = NaturalOnPrimaryContainerDark,
                    background = NeutralBackgroundDark,
                    surface = NeutralSurfaceDark,
                    onSurface = NeutralBackgroundLight,
                    error = ErrorRed
                )
            } else {
                lightColorScheme(
                    primary = NaturalPrimaryLight,
                    onPrimary = NaturalOnPrimaryLight,
                    primaryContainer = NaturalPrimaryContainerLight,
                    onPrimaryContainer = NaturalOnPrimaryContainerLight,
                    background = NeutralBackgroundLight,
                    surface = NeutralSurfaceLight,
                    onSurface = NeutralBackgroundDark,
                    error = ErrorRed
                )
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
