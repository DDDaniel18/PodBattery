package com.podbattery.popup

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.podbattery.ble.ExactBattery
import com.podbattery.data.StatusStore
import com.podbattery.model.AirPodsStatus
import com.podbattery.service.BatteryNotification

/**
 * Decides when to show the case-open popup, like an iPhone. Triggers, fastest first:
 * 1. [onConnected]: the AirPods connect to the phone right after the lid opens (reliable, fast).
 * 2. [onPacket] from the connection service: lid reopened while still connected.
 * 3. [onPacket] from the background scan: fallback when nothing else is running.
 * A short cooldown keeps two triggers for the same opening from showing it twice.
 * Call from the main thread.
 */
object PopupTrigger {
    private const val TAG = "PopupTrigger"
    private const val PREFS = "popup"
    private const val KEY_LAST_SEEN = "lastSeen"
    private const val KEY_LID_COUNT = "lidCount"
    private const val NEW_OPENING_GAP_MS = 20_000L
    private const val COOLDOWN_MS = 10_000L
    private var lastShownAt = 0L

    /** The AirPods just connected: show the popup right away with the last known values. */
    fun onConnected(context: Context) {
        val status = StatusStore.read(context)?.status ?: return
        Log.d(TAG, "New opening via connection")
        show(context, status)
    }

    private fun show(context: Context, status: AirPodsStatus) {
        val now = System.currentTimeMillis()
        if (now - lastShownAt < COOLDOWN_MS) {
            PopupOverlay.update(status)
            return
        }
        lastShownAt = now
        if (PopupOverlay.canShow(context)) {
            PopupOverlay.show(context, status)
        } else if (canNotify(context)) {
            BatteryNotification.ensureChannels(context)
            context.getSystemService(NotificationManager::class.java)
                .notify(BatteryNotification.POPUP_ID, BatteryNotification.buildPopup(context, status))
        }
    }

    /** Same reach as the main screen (~1-2 m). */
    const val MIN_RSSI = -70

    /** Raw packet says: both buds in the case and the lid is open (see ProximityParser). */
    fun isCaseOpen(data: ByteArray): Boolean =
        data.size > 8 && (data[5].toInt() and 0x04) != 0 && (data[8].toInt() and 0x08) == 0

    fun onPacket(context: Context, data: ByteArray, status: AirPodsStatus, source: String) {
        ExactBattery.init(context)
        if (status.modelId != AirPodsStatus.AIRPODS_PRO_3 || status.rssi < MIN_RSSI) return
        // Fresh numbers for a popup that is already up (e.g. opened by the connect trigger).
        val merged = ExactBattery.merge(status) ?: status
        PopupOverlay.update(merged)
        if (!isCaseOpen(data)) return

        // Like an iPhone: popup on every lid opening. Byte 8's low 3 bits count lid openings
        // (both buds report the same count), so a changed count = the lid was opened again.
        // The time gap is a fallback in case the count wraps around to the same value.
        val lidCount = data[8].toInt() and 0x07
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val newOpening = lidCount != prefs.getInt(KEY_LID_COUNT, -1) ||
            now - prefs.getLong(KEY_LAST_SEEN, 0) > NEW_OPENING_GAP_MS
        prefs.edit().putLong(KEY_LAST_SEEN, now).putInt(KEY_LID_COUNT, lidCount).apply()
        if (newOpening) Log.d(TAG, "New opening via $source: lidCount=$lidCount rssi=${status.rssi}")

        if (newOpening) show(context, merged)
    }

    private fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
}
