package com.podbattery.data

import android.content.Context
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import com.podbattery.model.AirPodsStatus
import com.podbattery.model.LidState
import com.podbattery.service.BatteryNotification
import com.podbattery.widget.BatteryWidget

/**
 * Last known battery, saved on the phone so the widget can show it while the app is closed.
 *
 * Widgets only redraw when their own state changes, so every save bumps [WIDGET_VERSION] in each
 * widget's state; the widget then re-reads the values from here.
 */
object StatusStore {
    data class Snapshot(val status: AirPodsStatus, val at: Long, val live: Boolean)

    /** Changes whenever the widget must re-read the values. */
    val WIDGET_VERSION = longPreferencesKey("version")

    private const val PREFS = "last_status"

    /** Save [status] and refresh the widget when something visible changed. */
    suspend fun publish(context: Context, status: AirPodsStatus) {
        if (save(context, status)) refreshWidgets(context)
    }

    /** Live = the connection service is reading your AirPods right now. */
    suspend fun setLive(context: Context, live: Boolean) {
        val prefs = prefs(context)
        if (prefs.getBoolean("live", false) == live) return
        prefs.edit().putBoolean("live", live).putLong("at", System.currentTimeMillis()).commit()
        refreshWidgets(context)
    }

    private fun save(context: Context, status: AirPodsStatus): Boolean {
        val prefs = prefs(context)
        val text = BatteryNotification.summary(status)
        if (prefs.getString("text", null) == text) return false
        prefs.edit()
            .putString("text", text)
            .putLong("at", System.currentTimeMillis())
            .putInt("model", status.modelId)
            .putInt("left", status.left ?: -1)
            .putInt("right", status.right ?: -1)
            .putInt("case", status.case ?: -1)
            .putBoolean("leftCharging", status.leftCharging)
            .putBoolean("rightCharging", status.rightCharging)
            .putBoolean("caseCharging", status.caseCharging)
            .commit()
        return true
    }

    /** Redraw all widgets (new data or new appearance). */
    suspend fun refreshWidgets(context: Context) {
        val ids = GlanceAppWidgetManager(context).getGlanceIds(BatteryWidget::class.java)
        val version = System.nanoTime()
        ids.forEach { id ->
            updateAppWidgetState(context, id) { it[WIDGET_VERSION] = version }
            BatteryWidget().update(context, id)
        }
    }

    fun read(context: Context): Snapshot? {
        val prefs = prefs(context)
        if (!prefs.contains("model")) return null
        fun percent(key: String) = prefs.getInt(key, -1).takeIf { it >= 0 }
        val status = AirPodsStatus(
            modelId = prefs.getInt("model", 0),
            left = percent("left"),
            right = percent("right"),
            case = percent("case"),
            leftCharging = prefs.getBoolean("leftCharging", false),
            rightCharging = prefs.getBoolean("rightCharging", false),
            caseCharging = prefs.getBoolean("caseCharging", false),
            leftInEar = false,
            rightInEar = false,
            lid = LidState.UNKNOWN,
            rssi = 0,
        )
        return Snapshot(status, prefs.getLong("at", 0), prefs.getBoolean("live", false))
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
