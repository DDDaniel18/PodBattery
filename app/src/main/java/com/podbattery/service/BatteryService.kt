package com.podbattery.service

import android.Manifest
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.podbattery.ble.AirPodsScanner
import com.podbattery.ble.AirPodsTracker
import com.podbattery.ble.ProximityParser
import com.podbattery.popup.PopupTrigger
import com.podbattery.data.StatusStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Runs while your AirPods are connected: scans their broadcast and keeps a silent notification
 * with the battery levels up to date. Started and stopped by [AirPodsConnectionReceiver].
 */
class BatteryService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val tracker = AirPodsTracker()
    private var scanJob: Job? = null
    private var shownText: String? = null
    private var startedAt = 0L
    private var bluetoothWatcherRegistered = false

    // Bluetooth off doesn't always produce an "AirPods disconnected" event, so watch it directly.
    private val bluetoothWatcher = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> stopSelf()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val canScan = ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) ==
            PackageManager.PERMISSION_GRANTED
        if (!canScan) {
            stopSelf()
            return START_NOT_STICKY
        }

        BatteryNotification.ensureChannels(this)
        try {
            ServiceCompat.startForeground(
                this,
                BatteryNotification.ID,
                BatteryNotification.build(this, tracker.latest),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
            )
        } catch (e: Exception) {
            // The system can refuse a foreground service from the background.
            Log.w(TAG, "Could not start foreground service", e)
            stopSelf()
            return START_NOT_STICKY
        }

        if (!bluetoothWatcherRegistered) {
            ContextCompat.registerReceiver(
                this, bluetoothWatcher,
                IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            bluetoothWatcherRegistered = true
        }

        if (scanJob == null) {
            startedAt = System.currentTimeMillis()
            scanJob = scope.launch {
                launch {
                    while (isActive) {
                        delay(10_000)
                        val now = System.currentTimeMillis()
                        // Give up if the AirPods never show up (e.g. too far from the phone).
                        if (tracker.latest == null && now - startedAt > GIVE_UP_MS) stopSelf()
                        // Not "live" if we haven't heard them for a while.
                        if (tracker.latest != null && now - tracker.latestAt > SILENT_MS) {
                            StatusStore.setLive(this@BatteryService, false)
                        }
                    }
                }
                AirPodsScanner(this@BatteryService).scan(lowLatency = false)
                    .catch { e -> Log.w(TAG, "Scan stopped", e); stopSelf() }
                    .collect { packet ->
                        // Opening the lid connects the AirPods, so this faster scan often sees the
                        // opening before the background scan does.
                        ProximityParser.parse(packet.bytes, packet.rssi)?.let {
                            PopupTrigger.onPacket(this@BatteryService, packet.bytes, it, "connection service")
                        }
                        if (tracker.onPacket(packet)) {
                            updateNotification()
                            tracker.latest?.let { StatusStore.publish(this@BatteryService, it) }
                            StatusStore.setLive(this@BatteryService, true)
                        }
                    }
            }
        }
        return START_NOT_STICKY
    }

    private fun updateNotification() {
        // Show the last known values even if they are a bit old: better than "Reading…" again.
        val status = tracker.latest ?: return
        val text = BatteryNotification.summary(status)
        if (text == shownText) return
        shownText = text
        getSystemService(NotificationManager::class.java)
            .notify(BatteryNotification.ID, BatteryNotification.build(this, status))
    }

    override fun onDestroy() {
        scope.cancel()
        if (bluetoothWatcherRegistered) unregisterReceiver(bluetoothWatcher)
        // The widget switches from "LIVE" to "UPDATED <time>".
        val app = applicationContext
        CoroutineScope(Dispatchers.Default).launch { StatusStore.setLive(app, false) }
        super.onDestroy()
    }

    private companion object {
        const val TAG = "BatteryService"
        const val GIVE_UP_MS = 2 * 60_000L
        const val SILENT_MS = 60_000L
    }
}
