package com.spense.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Paper = Color(0xFFF7F6F0)
val Forest = Color(0xFF244E46)
val Ink = Color(0xFF24342D)
val Muted = Color(0xFF6E776E)
val Lime = Color(0xFFD8E4BC)
val Peach = Color(0xFFF3E0D5)
val Rust = Color(0xFFA3513C)
val Line = Color(0xFFE1E4D9)

@Composable
fun SpenseTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Forest,
            onPrimary = Color.White,
            primaryContainer = Lime,
            onPrimaryContainer = Forest,
            secondary = Rust,
            secondaryContainer = Peach,
            onSecondaryContainer = Rust,
            background = Paper,
            onBackground = Ink,
            surface = Paper,
            onSurface = Ink,
            surfaceVariant = Color(0xFFEEEEE6),
            onSurfaceVariant = Muted,
            outline = Color(0xFFB1BBAA),
            outlineVariant = Line,
            error = Color(0xFFAB382E),
        ),
        typography = Typography(),
        content = content,
    )
}
