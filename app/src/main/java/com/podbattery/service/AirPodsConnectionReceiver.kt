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
                try {
                    ContextCompat.startForegroundService(context, service)
                } catch (e: Exception) {
                    Log.w(TAG, "Could not start BatteryService", e)
                }
            }
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                Log.d(TAG, "$name disconnected")
                context.stopService(service)
            }
        }
    }

    private companion object {
        const val TAG = "AirPodsReceiver"
    }
}
