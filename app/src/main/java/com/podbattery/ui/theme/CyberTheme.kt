package com.podbattery.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

/** Neon-on-black palette. Always dark: the look depends on it. */
object Cyber {
    val Background = Color(0xFF05070D)
    val Panel = Color(0xFF0A1022)
    val GridLine = Color(0x1000F0FF)
    val Cyan = Color(0xFF00F0FF)
    val Magenta = Color(0xFFFF2BD6)
    val Yellow = Color(0xFFFFE600)
    val Red = Color(0xFFFF2E63)
    val Terminal = Color(0xFF39FF14)
    val Text = Color(0xFFD7E3FF)
    val Dim = Color(0xFF5B6B8C)
    val Mono = FontFamily.Monospace

    /** Healthy = cyan, getting low = yellow, low = red, unknown = dim. */
    fun levelColor(percent: Int?): Color = when {
        percent == null -> Dim
        percent <= 20 -> Red
        percent <= 50 -> Yellow
        else -> Cyan
    }
}

@Composable
fun CyberTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Cyber.Cyan,
            onPrimary = Cyber.Background,
            secondary = Cyber.Magenta,
            background = Cyber.Background,
            onBackground = Cyber.Text,
            surface = Cyber.Background,
            onSurface = Cyber.Text,
            error = Cyber.Red,
        ),
        content = content,
    )
}
