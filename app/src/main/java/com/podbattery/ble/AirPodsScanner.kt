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

    // Caller must hold BLUETOOTH_SCAN (requested in MainActivity before scanning starts).
    @SuppressLint("MissingPermission")
    fun scan(): Flow<RawPacket> = callbackFlow {
        val scanner = adapter?.bluetoothLeScanner
        if (scanner == null) {
            close(IllegalStateException("Bluetooth is off or unavailable"))
            return@callbackFlow
        }

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val data = result.scanRecord
                    ?.getManufacturerSpecificData(ProximityParser.APPLE_COMPANY_ID) ?: return
                trySend(RawPacket(result.device.address, result.rssi, data, System.currentTimeMillis()))
            }

            override fun onScanFailed(errorCode: Int) {
                close(IllegalStateException("BLE scan failed (error $errorCode)"))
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
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        scanner.startScan(listOf(filter), settings, callback)
        awaitClose { runCatching { scanner.stopScan(callback) } }
    }
}
