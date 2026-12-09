package com.podbattery.service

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
    private const val CHANNEL_ID = "airpods_battery"

    fun ensureChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, "AirPods battery", NotificationManager.IMPORTANCE_LOW)
            .apply { description = "Battery of your AirPods while they are connected" }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun build(context: Context, status: AirPodsStatus?): Notification {
        val openApp = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_pods)
            .setContentTitle(status?.modelName ?: "AirPods connected")
            .setContentText(status?.let(::summary) ?: "Reading battery…")
            .setContentIntent(openApp)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    /** "Left 100% · Case 10% ⚡ · Right 90%". */
    fun summary(s: AirPodsStatus): String = listOf(
        Triple("Left", s.left, s.leftCharging),
        Triple("Case", s.case, s.caseCharging),
        Triple("Right", s.right, s.rightCharging),
    ).joinToString("  ·  ") { (label, percent, charging) ->
        "$label ${percent?.let { "$it%" } ?: "–"}" + if (charging) " ⚡" else ""
    }
}
