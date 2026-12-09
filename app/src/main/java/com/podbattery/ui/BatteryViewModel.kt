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
import com.podbattery.model.LidState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class UiState(
    val scanning: Boolean = false,
    val error: String? = null,
    /** Status from the most recent broadcast of your AirPods. */
    val status: AirPodsStatus? = null,
    /** Latest raw packet per device address, strongest first: debug view. */
    val packets: List<RawPacket> = emptyList(),
    /** Clock used to show packet ages in the debug view. */
    val now: Long = 0L,
)

class BatteryViewModel(app: Application) : AndroidViewModel(app) {
    private val scanner = AirPodsScanner(app)
    private val latestByAddress = LinkedHashMap<String, RawPacket>()
    private var statusAt = 0L
    private var lastKnownLid = LidState.UNKNOWN
    private var lidAt = 0L
    private var scanJob: Job? = null

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    fun start() {
        if (scanJob?.isActive == true) return
        _state.update { it.copy(scanning = true, error = null) }
        scanJob = viewModelScope.launch {
            // Ticks even when no packets arrive, so stale data disappears on time.
            launch {
                while (isActive) {
                    delay(1_000)
                    refresh()
                }
            }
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
        latestByAddress[packet.address] = packet

        // Each bud broadcasts the state of both, so the newest packet is always the truth.
        // The broadcast has no per-device ID, so "mine" = the right model, near the phone.
        if (packet.rssi >= MIN_RSSI) {
            val parsed = ProximityParser.parse(packet.bytes, packet.rssi)
            if (parsed != null && parsed.modelId == MY_MODEL_ID) {
                statusAt = packet.timestamp
                // Only a bud in the case knows the lid state; the buds take turns broadcasting,
                // so carry the last known lid over the other bud's packets for a few seconds.
                if (parsed.lid != LidState.UNKNOWN) {
                    lastKnownLid = parsed.lid
                    lidAt = packet.timestamp
                }
                val lid = when {
                    parsed.lid != LidState.UNKNOWN -> parsed.lid
                    packet.timestamp - lidAt <= LID_HOLD_MS -> lastKnownLid
                    else -> LidState.UNKNOWN
                }
                _state.update { it.copy(status = parsed.copy(lid = lid)) }
            }
        }
        refresh()
    }

    private fun refresh() {
        val now = System.currentTimeMillis()
        // Apple devices rotate their MAC address, so drop entries we haven't heard from recently.
        latestByAddress.values.removeAll { now - it.timestamp > PACKET_STALE_MS }
        val sorted = latestByAddress.values.sortedByDescending { it.rssi }
        val expired = now - statusAt > STATUS_STALE_MS
        _state.update {
            it.copy(packets = sorted, now = now, status = if (expired) null else it.status)
        }
    }

    private companion object {
        const val TAG = "PodsRaw"
        const val MY_MODEL_ID = AirPodsStatus.AIRPODS_PRO_3

        /** Roughly 1-2 m; worn AirPods measured -50 to -56 dBm with the phone in hand. */
        const val MIN_RSSI = -70

        /** Debug list: forget addresses after this long. */
        const val PACKET_STALE_MS = 10_000L

        /** Main screen: back to "Looking for…" if your AirPods are silent this long. */
        const val STATUS_STALE_MS = 15_000L

        /** How long a lid reading stays valid while only the out-of-case bud is heard. */
        const val LID_HOLD_MS = 5_000L
    }
}
