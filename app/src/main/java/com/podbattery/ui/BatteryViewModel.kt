package com.podbattery.ui

import com.podbattery.service.BatteryService
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.podbattery.ble.AapProbe
import com.podbattery.ble.AirPodsScanner
import com.podbattery.ble.AirPodsTracker
import com.podbattery.ble.ExactBattery
import com.podbattery.ble.CapturedPacket
import com.podbattery.ble.RawPacket
import com.podbattery.ble.toHex
import com.podbattery.data.StatusStore
import com.podbattery.model.AirPodsStatus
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
    /** Bluetooth is turned off (or missing): nothing to scan until it's on. */
    val bluetoothOff: Boolean = false,
    val error: String? = null,
    /** Status from the most recent broadcast of your AirPods. */
    val status: AirPodsStatus? = null,
    /** Latest raw packet per device address, strongest first: debug view. */
    val packets: List<RawPacket> = emptyList(),
    /** Every received packet, newest last (Wireshark-style log, capped). */
    val capture: List<CapturedPacket> = emptyList(),
    val captureStart: Long = System.currentTimeMillis(),
    /** Clock used to show packet ages in the debug view. */
    val now: Long = 0L,
    /** Result of the AAP connection experiment (debug panel). */
    val probeResult: String? = null,
)

class BatteryViewModel(app: Application) : AndroidViewModel(app) {
    private val scanner = AirPodsScanner(app)
    private val tracker = AirPodsTracker()
    private val latestByAddress = LinkedHashMap<String, RawPacket>()
    private val capture = ArrayDeque<CapturedPacket>()
    private var captureSeq = 0
    private var scanJob: Job? = null

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    /** True while the screen is visible and wants updates. */
    private var wanted = false

    // Start or stop scanning by itself when Bluetooth is turned on or off.
    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                BluetoothAdapter.STATE_ON -> startScanIfReady()
                BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> {
                    stopScan()
                    _state.update { it.copy(bluetoothOff = true, error = null) }
                }
            }
        }
    }

    init {
        ExactBattery.init(app)
        ContextCompat.registerReceiver(
            app, bluetoothReceiver,
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    fun start() {
        wanted = true
        startScanIfReady()
        ensureService()
    }

    /**
     * The service (AAP connection: exact battery, noise control) normally starts when the AirPods
     * connect. If it isn't running though they are connected (app updated, process killed), start it
     * now; the app is in the foreground, so that's allowed. A running service ignores the extra start.
     */
    private fun ensureService() {
        val app = getApplication<Application>()
        if (AapProbe.connectedAirPods(app) == null) return
        try {
            ContextCompat.startForegroundService(app, Intent(app, BatteryService::class.java))
        } catch (e: Exception) {
            Log.w("BatteryViewModel", "Could not start BatteryService", e)
        }
    }

    fun runProbe() {
        _state.update { it.copy(probeResult = "Running… (up to 10 s)") }
        viewModelScope.launch {
            val result = AapProbe.run(getApplication())
            _state.update { it.copy(probeResult = result) }
        }
    }

    fun stop() {
        wanted = false
        stopScan()
    }

    private fun startScanIfReady() {
        if (!wanted || scanJob?.isActive == true) return
        if (!scanner.isBluetoothOn) {
            _state.update { it.copy(bluetoothOff = true, scanning = false, error = null) }
            return
        }
        _state.update { it.copy(bluetoothOff = false, scanning = true, error = null) }
        scanJob = viewModelScope.launch {
            // Ticks even when no packets arrive, so stale data disappears on time.
            val ticker = launch {
                while (isActive) {
                    delay(1_000)
                    refresh()
                }
            }
            scanner.scan()
                .catch { e -> _state.update { it.copy(error = e.message ?: "Bluetooth scan stopped") } }
                .collect(::onPacket)
            // The scan ended (usually an error): stop ticking so the job finishes and Retry works.
            ticker.cancel()
            _state.update { it.copy(scanning = false) }
        }
    }

    private fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        _state.update { it.copy(scanning = false) }
    }

    override fun onCleared() {
        getApplication<Application>().unregisterReceiver(bluetoothReceiver)
    }

    private fun onPacket(packet: RawPacket) {
        Log.d(TAG, "${packet.address} rssi=${packet.rssi} ${packet.bytes.toHex()}")
        latestByAddress[packet.address] = packet
        capture.addLast(CapturedPacket(++captureSeq, packet))
        while (capture.size > CAPTURE_MAX) capture.removeFirst()
        if (tracker.onPacket(packet)) {
            tracker.latest?.let { status ->
                viewModelScope.launch { StatusStore.publish(getApplication(), ExactBattery.merge(status) ?: status) }
            }
        }
        refresh()
    }

    private fun refresh() {
        val now = System.currentTimeMillis()
        // Apple devices rotate their MAC address, so drop entries we haven't heard from recently.
        latestByAddress.values.removeAll { now - it.timestamp > PACKET_STALE_MS }
        // Capture TTL: forget packets older than CAPTURE_TTL_MS.
        while (capture.isNotEmpty() && now - capture.first().packet.timestamp > CAPTURE_TTL_MS) capture.removeFirst()
        val sorted = latestByAddress.values.sortedByDescending { it.rssi }
        _state.update { it.copy(packets = sorted, capture = capture.toList(), now = now, status = ExactBattery.merge(tracker.current(now))) }
    }

    fun clearCapture() {
        capture.clear()
        captureSeq = 0
        _state.update { it.copy(capture = emptyList(), captureStart = System.currentTimeMillis()) }
    }

    private companion object {
        const val CAPTURE_MAX = 300
        const val CAPTURE_TTL_MS = 5 * 60 * 1000L
        const val TAG = "PodsRaw"

        /** Debug list: forget addresses after this long. */
        const val PACKET_STALE_MS = 10_000L
    }
}
