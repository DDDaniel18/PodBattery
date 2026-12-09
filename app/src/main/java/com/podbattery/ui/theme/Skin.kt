package com.podbattery.ui.theme

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppStyle { CYBER, APPLE }

/** The user's chosen look, saved on the phone and shared by app, popup and widget. */
object StylePrefs {
    private const val PREFS = "appearance"
    private const val KEY = "style"
    private val _style = MutableStateFlow<AppStyle?>(null)

    fun get(context: Context): AppStyle = _style.value ?: run {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        (AppStyle.entries.firstOrNull { it.name == saved } ?: AppStyle.CYBER).also { _style.value = it }
    }

    fun flow(context: Context): StateFlow<AppStyle?> {
        get(context)
        return _style.asStateFlow()
    }

    fun set(context: Context, style: AppStyle) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, style.name).apply()
        _style.value = style
    }
}

/** Colors and character of one look. Components read it from [LocalSkin]. */
data class Skin(
    val style: AppStyle,
    val dark: Boolean,
    val background: Color,
    val panel: Color,
    val text: Color,
    val dim: Color,
    val accent: Color,
    val accent2: Color,
    val good: Color,
    val mid: Color,
    val low: Color,
    val charging: Color,
    val inEar: Color,
    val terminal: Color,
    val font: FontFamily,
) {
    val isCyber: Boolean get() = style == AppStyle.CYBER

    fun levelColor(percent: Int?): Color = when {
        percent == null -> dim
        percent <= 20 -> low
        percent <= 50 -> mid
        else -> good
    }
}

val CyberSkin = Skin(
    style = AppStyle.CYBER,
    dark = true,
    background = Cyber.Background,
    panel = Cyber.Panel,
    text = Cyber.Text,
    dim = Cyber.Dim,
    accent = Cyber.Cyan,
    accent2 = Cyber.Magenta,
    good = Cyber.Cyan,
    mid = Cyber.Yellow,
    low = Cyber.Red,
    charging = Cyber.Yellow,
    inEar = Cyber.Magenta,
    terminal = Cyber.Terminal,
    font = Cyber.Mono,
)

/** iOS system colors; follows the phone's light/dark mode. */
fun appleSkin(dark: Boolean): Skin {
    val green = if (dark) Color(0xFF30D158) else Color(0xFF34C759)
    val blue = if (dark) Color(0xFF0A84FF) else Color(0xFF007AFF)
    return Skin(
        style = AppStyle.APPLE,
        dark = dark,
        background = if (dark) Color.Black else Color(0xFFF2F2F7),
        panel = if (dark) Color(0xFF1C1C1E) else Color.White,
        text = if (dark) Color.White else Color.Black,
        dim = Color(0xFF8E8E93),
        accent = blue,
        accent2 = blue,
        good = green,
        mid = if (dark) Color(0xFFFFD60A) else Color(0xFFFFCC00), // iOS system yellow
        low = if (dark) Color(0xFFFF453A) else Color(0xFFFF3B30),
        charging = green,
        inEar = blue,
        terminal = Color(0xFF8E8E93),
        font = FontFamily.Default,
    )
}

val LocalSkin = staticCompositionLocalOf { CyberSkin }

@Composable
fun skinFor(style: AppStyle): Skin = when (style) {
    AppStyle.CYBER -> CyberSkin
    AppStyle.APPLE -> appleSkin(isSystemInDarkTheme())
}

@Composable
fun AppTheme(style: AppStyle, content: @Composable () -> Unit) {
    val skin = skinFor(style)
    val colors = if (skin.dark) {
        darkColorScheme(primary = skin.accent, background = skin.background, surface = skin.background,
            onBackground = skin.text, onSurface = skin.text, error = skin.low)
    } else {
        lightColorScheme(primary = skin.accent, background = skin.background, surface = skin.background,
            onBackground = skin.text, onSurface = skin.text, error = skin.low)
    }
    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(LocalSkin provides skin, content = content)
    }
}
