package com.podbattery.popup

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.podbattery.ble.ProximityParser
import com.podbattery.model.AirPodsStatus

/**
 * A scan that Android keeps running on the Bluetooth chip even when the app is closed, and that
 * wakes [CaseOpenReceiver] only for: a supported AirPods model, both buds in the case, lid open.
 * Everyone else's AirPods never wake the app.
 *
 * Android drops it on reboot, app update or force stop, so it is re-armed from the app,
 * [StartupReceiver] and the AirPods connection receiver. Re-arming is harmless.
 */
object BackgroundScan {
    private const val TAG = "BackgroundScan"

    @SuppressLint("MissingPermission") // checked below
    fun arm(context: Context) {
        val canScan = ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
            PackageManager.PERMISSION_GRANTED
        if (!canScan) return
        val scanner = context.getSystemService(BluetoothManager::class.java)
            ?.adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner ?: return

        val filters = AirPodsStatus.KNOWN_MODELS.keys.map(::caseOpenFilter)
        val settings = ScanSettings.Builder()
            // Ask for the fastest mode: short lid openings were missed in LOW_POWER. Android
            // throttles it by itself while the screen is off or the app is in the background.
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        val pending = pendingIntent(context)
        try {
            scanner.stopScan(pending)
            val result = scanner.startScan(filters, settings, pending)
            Log.d(TAG, "Armed for ${filters.size} models (result $result)")
        } catch (e: Exception) {
            Log.w(TAG, "Could not arm background scan", e)
        }
    }

    private fun caseOpenFilter(model: Int): ScanFilter {
        // Byte layout: see ProximityParser. Mask bits that must match; 0 = don't care.
        val data = byteArrayOf(
            0x07, 0x19, 0x01, (model shr 8).toByte(), model.toByte(),
            0x04, // [5] bit 2: both buds in the case
            0, 0,
            0x00, // [8] bit 3 clear: lid open
        )
        val mask = byteArrayOf(
            0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(),
            0x04,
            0, 0,
            0x08,
        )
        return ScanFilter.Builder()
            .setManufacturerData(ProximityParser.APPLE_COMPANY_ID, data, mask)
            .build()
    }

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, CaseOpenReceiver::class.java),
        // Mutable: Android adds the scan results to the intent.
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
    )
}
