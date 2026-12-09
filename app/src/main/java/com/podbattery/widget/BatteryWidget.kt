package com.podbattery.widget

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
import com.podbattery.ui.theme.Cyber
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
            WidgetContent(snapshot, time, rtl)
        }
    }
}

class BatteryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BatteryWidget()
}

@Composable
private fun WidgetContent(snapshot: StatusStore.Snapshot?, time: String?, rtl: Boolean) {
    val secondary = TextStyle(color = ColorProvider(Cyber.Dim), fontSize = 11.sp, fontFamily = GlanceFontFamily.Monospace)
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(Cyber.Background)
            .cornerRadius(16.dp)
            .padding(12.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (snapshot == null) {
            Text("> OPEN PODBATTERY NEAR YOUR AIRPODS", style = secondary)
        } else {
            val s = snapshot.status
            val cells = listOf(
                Triple("Left", s.left, s.leftCharging),
                Triple("Case", s.case, s.caseCharging),
                Triple("Right", s.right, s.rightCharging),
            )
            // Widgets follow the phone's language direction; keep Left physically on the left.
            Row(GlanceModifier.fillMaxWidth()) {
                (if (rtl) cells.reversed() else cells).forEach { (label, percent, charging) ->
                    Column(
                        modifier = GlanceModifier.defaultWeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(label.uppercase(), style = secondary)
                        Text(
                            (percent?.let { "$it%" } ?: "--") + if (charging) "⚡" else "",
                            style = TextStyle(
                                color = ColorProvider(Cyber.levelColor(percent)),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = GlanceFontFamily.Monospace,
                            ),
                        )
                    }
                }
            }
            Spacer(GlanceModifier.height(4.dp))
            val freshness = if (snapshot.live) "● LIVE" else "UPDATED $time"
            Text(
                "// ${s.modelName.uppercase()} · $freshness",
                style = secondary.copy(
                    fontSize = 10.sp,
                    color = ColorProvider(if (snapshot.live) Cyber.Terminal else Cyber.Dim),
                ),
            )
        }
    }
}
