package com.podbattery.service

import com.podbattery.ui.i18n.English
import com.podbattery.ui.i18n.Strings
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.podbattery.MainActivity
import com.podbattery.R
import com.podbattery.model.AirPodsStatus

object BatteryNotification {
    const val ID = 1
    const val POPUP_ID = 2
    private const val CHANNEL_ID = "airpods_battery"
    private const val POPUP_CHANNEL_ID = "case_opened"
    private const val POPUP_TIMEOUT_MS = 15_000L

    fun ensureChannels(context: Context) {
        val t = Strings.of(context)
        val connected = NotificationChannel(CHANNEL_ID, t.batteryChannel, NotificationManager.IMPORTANCE_LOW)
            .apply { description = t.batteryChannelInfo }
        // High importance = drops down as a popup; no sound or vibration.
        val popup = NotificationChannel(POPUP_CHANNEL_ID, t.caseOpenedChannel, NotificationManager.IMPORTANCE_HIGH)
            .apply {
                description = t.caseOpenedChannelInfo
                setSound(null, null)
                enableVibration(false)
            }
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannels(listOf(connected, popup))
    }

    /** Popup shown when the case opens; disappears by itself. */
    fun buildPopup(context: Context, status: AirPodsStatus): Notification =
        NotificationCompat.Builder(context, POPUP_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_pods)
            .setContentTitle(status.modelName)
            .setContentText(summary(status, Strings.of(context)))
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .setTimeoutAfter(POPUP_TIMEOUT_MS)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE,
    )

    fun build(context: Context, status: AirPodsStatus?): Notification {
        val t = Strings.of(context)
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_pods)
            .setContentTitle(status?.modelName ?: t.airPodsConnected)
            .setContentText(status?.let { summary(it, t) } ?: t.readingBattery)
            .setContentIntent(openApp(context))
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    /** "Left 100% · Case 10% ⚡ · Right 90%". */
    fun summary(s: AirPodsStatus, t: Strings = English): String = listOf(
        Triple(t.left, s.left, s.leftCharging),
        Triple(t.case, s.case, s.caseCharging),
        Triple(t.right, s.right, s.rightCharging),
    ).joinToString("  ·  ") { (label, percent, charging) ->
        "$label ${percent?.let { "$it%" } ?: "–"}" + if (charging) " ⚡" else ""
    }
}
