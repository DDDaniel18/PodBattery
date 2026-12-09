package com.podbattery.service

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.podbattery.data.StatusStore
import com.podbattery.popup.BackgroundScan
import com.podbattery.popup.PopupTrigger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Android announces every Bluetooth connect/disconnect, even to closed apps. When the device is
 * AirPods (by name), start or stop [BatteryService].
 */
class AirPodsConnectionReceiver : BroadcastReceiver() {

    @SuppressLint("MissingPermission") // checked below
    override fun onReceive(context: Context, intent: Intent) {
        val canConnect = ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED
        if (!canConnect) return

        val device = IntentCompat.getParcelableExtra(
            intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java
        ) ?: return
        val name = device.name ?: return
        if (!name.contains("AirPods", ignoreCase = true)) return

        val service = Intent(context, BatteryService::class.java)
        when (intent.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> {
                Log.d(TAG, "$name connected")
                BackgroundScan.arm(context)
                // AirPods connect right after the lid opens: the most reliable popup trigger.
                PopupTrigger.onConnected(context)
                try {
                    ContextCompat.startForegroundService(context, service)
                } catch (e: Exception) {
                    Log.w(TAG, "Could not start BatteryService", e)
                }
            }
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                Log.d(TAG, "$name disconnected")
                context.stopService(service)
                // Clear "LIVE" here too, in case the service was already gone.
                val pending = goAsync()
                CoroutineScope(Dispatchers.Default).launch {
                    try {
                        StatusStore.setLive(context, false)
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    private companion object {
        const val TAG = "AirPodsReceiver"
    }
}
