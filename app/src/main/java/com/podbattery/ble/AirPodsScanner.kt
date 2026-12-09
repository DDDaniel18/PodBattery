package com.podbattery.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class RawPacket(
    val address: String,
    val rssi: Int,
    val bytes: ByteArray,
    val timestamp: Long,
)

/** Streams Apple proximity-pairing broadcasts. No connection or pairing involved. */
class AirPodsScanner(context: Context) {
    private val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter

    val isBluetoothOn: Boolean get() = adapter?.isEnabled == true

    /**
     * Caller must hold BLUETOOTH_SCAN.
     * [lowLatency] = fastest updates for the open screen; false = battery-friendly for background.
     */
    @SuppressLint("MissingPermission")
    fun scan(lowLatency: Boolean = true): Flow<RawPacket> = callbackFlow {
        val scanner = adapter?.bluetoothLeScanner
        if (scanner == null) {
            close(IllegalStateException("Bluetooth is off. Turn it on to read your AirPods."))
            return@callbackFlow
        }

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val data = result.scanRecord
                    ?.getManufacturerSpecificData(ProximityParser.APPLE_COMPANY_ID) ?: return
                trySend(RawPacket(result.device.address, result.rssi, data, System.currentTimeMillis()))
            }

            override fun onScanFailed(errorCode: Int) {
                close(IllegalStateException(scanFailedMessage(errorCode)))
            }
        }

        // Only Apple messages whose first byte is 0x07 (proximity pairing).
        val filter = ScanFilter.Builder()
            .setManufacturerData(
                ProximityParser.APPLE_COMPANY_ID,
                byteArrayOf(ProximityParser.TYPE_PROXIMITY_PAIRING),
                byteArrayOf(0xFF.toByte()),
            )
            .build()
        val settings = ScanSettings.Builder()
            .setScanMode(if (lowLatency) ScanSettings.SCAN_MODE_LOW_LATENCY else ScanSettings.SCAN_MODE_BALANCED)
            .build()

        try {
            scanner.startScan(listOf(filter), settings, callback)
        } catch (e: IllegalStateException) {
            // Thrown when Bluetooth turns off between the check above and the call.
            close(IllegalStateException("Bluetooth is off. Turn it on to read your AirPods.", e))
        }
        awaitClose { runCatching { scanner.stopScan(callback) } }
    }

    private fun scanFailedMessage(errorCode: Int): String = when (errorCode) {
        ScanCallback.SCAN_FAILED_SCANNING_TOO_FREQUENTLY ->
            "Android paused scanning because it was restarted too often. Wait 30 seconds, then tap Retry."
        ScanCallback.SCAN_FAILED_FEATURE_UNSUPPORTED ->
            "This phone doesn't support the Bluetooth scan PodBattery needs."
        else ->
            "Bluetooth scan failed (code $errorCode). Turn Bluetooth off and on, then tap Retry."
    }
}
