package com.podbattery.widget

import com.podbattery.ui.i18n.Strings
import android.content.Context
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.currentState
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontFamily as GlanceFontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.podbattery.MainActivity
import com.podbattery.data.StatusStore
import com.podbattery.ui.theme.AppStyle
import com.podbattery.ui.theme.StylePrefs
import com.podbattery.ui.theme.appleSkin
import androidx.glance.unit.ColorProvider
import java.text.DateFormat
import java.util.Date

/** Home-screen widget: last known Left · Case · Right battery. Tap to open the app. */
class BatteryWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val rtl = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        provideContent {
            // Re-read the saved values every time StatusStore bumps the version.
            val version = currentState(StatusStore.WIDGET_VERSION)
            val snapshot = remember(version) { StatusStore.read(context) }
            val time = snapshot?.let { DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it.at)) }
            val look = if (StylePrefs.get(context) == AppStyle.APPLE) WidgetLook.Apple else WidgetLook.Cyber
            WidgetContent(snapshot, time, rtl, look, Strings.of(context))
        }
    }
}

class BatteryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BatteryWidget()
}

/** Widget colors per appearance. Apple colors follow the phone's light/dark mode. */
private class WidgetLook(
    val background: ColorProvider,
    val text: ColorProvider,
    val dim: ColorProvider,
    val live: ColorProvider,
    val mono: Boolean,
    val level: (Int?) -> ColorProvider,
) {
    companion object {
        val Cyber = WidgetLook(
            background = FixedColor(com.podbattery.ui.theme.Cyber.Background),
            text = FixedColor(com.podbattery.ui.theme.Cyber.Text),
            dim = FixedColor(com.podbattery.ui.theme.Cyber.Dim),
            live = FixedColor(com.podbattery.ui.theme.Cyber.Terminal),
            mono = true,
            level = { FixedColor(com.podbattery.ui.theme.Cyber.levelColor(it)) },
        )

        private val light = appleSkin(dark = false)
        private val dark = appleSkin(dark = true)
        val Apple = WidgetLook(
            background = DayNight(light.panel, dark.panel),
            text = DayNight(light.text, dark.text),
            dim = DayNight(light.dim, dark.dim),
            live = DayNight(light.good, dark.good),
            mono = false,
            level = { p -> if (p == null) DayNight(light.dim, dark.dim) else DayNight(light.levelColor(p), dark.levelColor(p)) },
        )
    }
}

@Composable
private fun WidgetContent(snapshot: StatusStore.Snapshot?, time: String?, rtl: Boolean, look: WidgetLook, t: Strings) {
    val font = if (look.mono) GlanceFontFamily.Monospace else null
    val secondary = TextStyle(color = look.dim, fontSize = 11.sp, fontFamily = font)
    fun label(text: String) = if (look.mono) text.uppercase() else text
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(look.background)
            .cornerRadius(if (look.mono) 16.dp else 22.dp)
            .padding(12.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (snapshot == null) {
            Text(label(t.openNearAirPods), style = secondary)
        } else {
            val s = snapshot.status
            val cells = listOf(
                Triple(t.left, s.left, s.leftCharging),
                Triple(t.case, s.case, s.caseCharging),
                Triple(t.right, s.right, s.rightCharging),
            )
            // Widgets follow the phone's language direction; keep Left physically on the left.
            Row(GlanceModifier.fillMaxWidth()) {
                (if (rtl) cells.reversed() else cells).forEach { (name, percent, charging) ->
                    Column(
                        modifier = GlanceModifier.defaultWeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(label(name), style = secondary)
                        Text(
                            (percent?.let { "$it%" } ?: "--") + if (charging) "⚡" else "",
                            style = TextStyle(
                                color = look.level(percent),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = font,
                            ),
                        )
                    }
                }
            }
            Spacer(GlanceModifier.height(4.dp))
            val freshness = label(if (snapshot.live) t.live else t.updatedAt(time.orEmpty()))
            Text(
                if (look.mono) "// ${s.modelName.uppercase()} · $freshness" else "${s.modelName} · $freshness",
                style = secondary.copy(fontSize = 10.sp, color = if (snapshot.live) look.live else look.dim),
            )
        }
    }
}

@Suppress("FunctionName")
private fun FixedColor(color: androidx.compose.ui.graphics.Color): ColorProvider = ColorProvider(color)

@Suppress("FunctionName")
private fun DayNight(day: androidx.compose.ui.graphics.Color, night: androidx.compose.ui.graphics.Color): ColorProvider =
    androidx.glance.color.ColorProvider(day = day, night = night)
