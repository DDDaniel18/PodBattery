package com.podbattery.popup

import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanResult
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.IntentCompat
import com.podbattery.ble.ProximityParser
import com.podbattery.data.StatusStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Woken by [BackgroundScan] when a supported AirPods case is open nearby (app may be closed). */
class CaseOpenReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        com.podbattery.ble.ExactBattery.init(context)
        val results = IntentCompat.getParcelableArrayListExtra(
            intent, BluetoothLeScanner.EXTRA_LIST_SCAN_RESULT, ScanResult::class.java
        ) ?: return

        val parsed = results.mapNotNull { r ->
            val data = r.scanRecord?.getManufacturerSpecificData(ProximityParser.APPLE_COMPANY_ID)
                ?: return@mapNotNull null
            ProximityParser.parse(data, r.rssi)?.let { data to it }
        }
        parsed.forEach { (data, status) -> PopupTrigger.onPacket(context, data, status, "background scan") }

        val newest = parsed.lastOrNull { (_, s) -> s.rssi >= PopupTrigger.MIN_RSSI }?.second ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                StatusStore.publish(context, com.podbattery.ble.ExactBattery.merge(newest) ?: newest)
            } finally {
                pending.finish()
            }
        }
    }
}
