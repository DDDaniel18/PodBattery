package com.podbattery.service

import com.podbattery.ui.i18n.Strings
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
import android.media.AudioManager
import android.os.IBinder
import android.util.Log
import android.view.KeyEvent
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.podbattery.ble.AapClient
import com.podbattery.ble.AapProbe
import com.podbattery.ble.AapStatus
import com.podbattery.ble.AirPodsScanner
import com.podbattery.ble.AutoPause
import com.podbattery.ble.BudPlace
import com.podbattery.ble.EarDetectionPrefs
import com.podbattery.ble.NoiseControl
import com.podbattery.ble.PressAction
import com.podbattery.ble.PressControl
import com.podbattery.ble.PressPrefs
import com.podbattery.ble.PressType
import com.podbattery.ble.ExactBattery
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
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Runs while your AirPods are connected: scans their broadcast and keeps a silent notification
 * with the battery levels up to date. Started and stopped by [AirPodsConnectionReceiver].
 */
class BatteryService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val tracker = AirPodsTracker()
    private val autoPause = AutoPause()
    private val callGestures by lazy { CallGestures(this) }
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
        ExactBattery.init(this)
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
        callGestures.register()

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
                launch { readExactBattery() }
                AirPodsScanner(this@BatteryService).scan(lowLatency = false)
                    .catch { e -> Log.w(TAG, "Scan stopped", e); stopSelf() }
                    .collect { packet ->
                        // Opening the lid connects the AirPods, so this faster scan often sees the
                        // opening before the background scan does.
                        ProximityParser.parse(packet.bytes, packet.rssi)?.let {
                            PopupTrigger.onPacket(this@BatteryService, packet.bytes, it, "connection service")
                        }
                        if (tracker.onPacket(packet)) onStatusChanged()
                    }
            }
        }
        return START_NOT_STICKY
    }

    /**
     * Exact battery over the AAP connection. Works only with the hidden-API developer setting;
     * otherwise the broadcast values (10% steps) are used. Retries a few times: right after
     * connecting, the AirPods may not accept the channel yet.
     */
    private suspend fun readExactBattery() {
        // Keep trying while the service runs: the AirPods often refuse the channel for a few
        // seconds right after connecting, and the link can drop when a bud goes back in the case.
        var attempt = 0
        while (currentCoroutineContext().isActive) {
            attempt++
            val device = AapProbe.connectedAirPods(this)
            if (device == null) AapStatus.set("AirPods not connected")
            if (device != null) {
                try {
                    AapStatus.set("Connecting…")
                    AapClient(
                        device, onEar = ::onEar, onPress = ::onPress, onReady = ::applyPressSetup,
                        onHead = callGestures::onSample,
                    ).battery().collect {
                        attempt = 0
                        ExactBattery.update(it)
                        onStatusChanged()
                    }
                    Log.d(TAG, "AAP channel closed")
                    AapStatus.set("Closed, reconnecting")
                } catch (e: Exception) {
                    Log.w(TAG, "AAP attempt $attempt failed: ${e.message}")
                    AapStatus.set("Failed (try $attempt): ${e.message}")
                }
            }
            delay(if (attempt < 5) AAP_RETRY_MS else AAP_SLOW_RETRY_MS)
        }
    }

    private fun onEar(places: List<BudPlace>) {
        val audio = getSystemService(AudioManager::class.java)
        val active = EarDetectionPrefs.enabled(this) && audio.isMusicActive
        val key = when (autoPause.onPlaces(places, active)) {
            AutoPause.Action.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE
            AutoPause.Action.PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY
            null -> return
        }
        Log.d(TAG, "Ear detection: $places -> ${KeyEvent.keyCodeToString(key)}")
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
    }

    private fun applyPressSetup() {
        PressControl.setup(this).forEach(NoiseControl::send)
    }

    private fun onPress(press: PressType) {
        val action = PressPrefs.actions(this)[press] ?: return
        Log.d(TAG, "Press $press -> $action")
        val audio = getSystemService(AudioManager::class.java)
        fun key(code: Int) {
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        }
        when (action) {
            PressAction.PLAY_PAUSE -> key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            PressAction.NEXT -> key(KeyEvent.KEYCODE_MEDIA_NEXT)
            PressAction.PREVIOUS -> key(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            PressAction.VOLUME_UP ->
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            PressAction.VOLUME_DOWN ->
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            PressAction.NOISE_CONTROL -> {
                val modes = PressPrefs.modesIfSet(this) ?: PressPrefs.DEFAULT_MODES
                PressControl.nextMode(NoiseControl.reportedMode(), modes)?.let(NoiseControl::request)
            }
            // Allowed from the background because the app holds the overlay permission.
            PressAction.ASSISTANT -> runCatching {
                startActivity(Intent(Intent.ACTION_VOICE_COMMAND).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { Log.w(TAG, "Could not open the assistant", it) }
            PressAction.NONE -> Unit
        }
    }

    private suspend fun onStatusChanged() {
        updateNotification()
        ExactBattery.merge(tracker.latest)?.let { StatusStore.publish(this, it) }
        StatusStore.setLive(this, true)
    }

    private fun updateNotification() {
        // Show the last known values even if they are a bit old: better than "Reading…" again.
        val status = ExactBattery.merge(tracker.latest) ?: return
        val text = BatteryNotification.summary(status, Strings.of(this))
        if (text == shownText) return
        shownText = text
        getSystemService(NotificationManager::class.java)
            .notify(BatteryNotification.ID, BatteryNotification.build(this, status))
    }

    override fun onDestroy() {
        scope.cancel()
        callGestures.unregister()
        AapStatus.set("Service not running")
        ExactBattery.clear()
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
        const val AAP_RETRY_MS = 3_000L
        const val AAP_SLOW_RETRY_MS = 30_000L
    }
}
