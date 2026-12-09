package com.podbattery.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.podbattery.ble.AirPodsScanner
import com.podbattery.ble.ProximityParser
import com.podbattery.ble.RawPacket
import com.podbattery.ble.toHex
import com.podbattery.model.AirPodsStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UiState(
    val scanning: Boolean = false,
    val error: String? = null,
    /** Parsed status of the nearest (strongest signal) AirPods. */
    val status: AirPodsStatus? = null,
    /** Latest raw packet per device address, strongest first: debug view. */
    val packets: List<RawPacket> = emptyList(),
)

class BatteryViewModel(app: Application) : AndroidViewModel(app) {
    private val scanner = AirPodsScanner(app)
    private val latestByAddress = LinkedHashMap<String, RawPacket>()
    private var scanJob: Job? = null

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    fun start() {
        if (scanJob?.isActive == true) return
        _state.update { it.copy(scanning = true, error = null) }
        scanJob = viewModelScope.launch {
            scanner.scan()
                .catch { e -> _state.update { it.copy(error = e.message) } }
                .collect(::onPacket)
            _state.update { it.copy(scanning = false) }
        }
    }

    fun stop() {
        scanJob?.cancel()
        scanJob = null
        _state.update { it.copy(scanning = false) }
    }

    private fun onPacket(packet: RawPacket) {
        Log.d(TAG, "${packet.address} rssi=${packet.rssi} ${packet.bytes.toHex()}")

        // Apple devices rotate their MAC address, so drop entries we haven't heard from recently.
        latestByAddress[packet.address] = packet
        val cutoff = System.currentTimeMillis() - STALE_AFTER_MS
        latestByAddress.values.removeAll { it.timestamp < cutoff }

        // The broadcast has no per-device ID, so "mine" = the right model, close to the phone.
        val sorted = latestByAddress.values.sortedByDescending { it.rssi }
        val nearest = sorted
            .filter { it.rssi >= MIN_RSSI }
            .firstNotNullOfOrNull { p ->
                ProximityParser.parse(p.bytes, p.rssi)?.takeIf { it.modelId == MY_MODEL_ID }
            }
        _state.update { it.copy(packets = sorted, status = nearest) }
    }

    private companion object {
        const val TAG = "PodsRaw"
        const val STALE_AFTER_MS = 10_000L
        const val MY_MODEL_ID = AirPodsStatus.AIRPODS_PRO_3

        /** About a metre from the phone; your AirPods measured -25 to -40 dBm next to it. */
        const val MIN_RSSI = -60
    }
}
