package com.ryangustafson.kotmol.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Slate950 = Color(0xFF0B0F19)
val Slate900 = Color(0xFF0F172A)
val Slate800 = Color(0xFF1E293B)
val Slate700 = Color(0xFF334155)
val Slate600 = Color(0xFF475569)
val Slate500 = Color(0xFF64748B)
val Slate400 = Color(0xFF94A3B8)
val Slate300 = Color(0xFFCBD5E1)
val Slate100 = Color(0xFFF1F5F9)

val Cyan500 = Color(0xFF06B6D4)
val Cyan400 = Color(0xFF22D3EE)
val Violet500 = Color(0xFF8B5CF6)
val Violet400 = Color(0xFFC084FC)
val Amber500 = Color(0xFFF59E0B)
val Emerald500 = Color(0xFF10B981)
val Rose500 = Color(0xFFF43F5E)
val Rose400 = Color(0xFFFB7185)

private val DarkColorScheme = darkColorScheme(
    primary = Cyan400,
    onPrimary = Slate950,
    primaryContainer = Slate800,
    onPrimaryContainer = Cyan400,
    secondary = Violet500,
    background = Slate950,
    surface = Slate900,
    surfaceVariant = Slate800,
    onSurface = Slate100,
    onSurfaceVariant = Slate400,
    outline = Slate700
)

@Composable
fun KotMolTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        content = content
    )
}
