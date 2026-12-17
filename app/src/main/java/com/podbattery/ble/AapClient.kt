package com.podbattery.ble

import android.bluetooth.BluetoothDevice
import android.util.Log
import com.podbattery.model.AirPodsStatus
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.concurrent.thread

/** Exact battery from the AirPods themselves. Percent 0..100, null = not available (e.g. bud out of reach). */
data class AapBattery(
    val left: Int?,
    val right: Int?,
    val case: Int?,
    val leftCharging: Boolean,
    val rightCharging: Boolean,
    val caseCharging: Boolean,
)

/**
 * Talks Apple's AirPods protocol (AAP) over classic L2CAP PSM 0x1001, the channel Apple devices
 * use. Reverse-engineered by the open-source community (e.g. LibrePods). Reads battery and listening
 * mode; the only thing it changes is the listening mode, through [NoiseControl].
 *
 * Needs the hidden-API developer setting (see AapProbe); without it, socket creation fails.
 */
class AapClient(
    private val device: BluetoothDevice,
    /** In-ear changes; called on the reader thread. */
    private val onEar: (List<BudPlace>) -> Unit = {},
    /** Stem presses redirected to the app (see [PressControl]); called on the reader thread. */
    private val onPress: (PressType) -> Unit = {},
    /** Commands can be sent (through [NoiseControl.send]); called on the reader thread. */
    private val onReady: () -> Unit = {},
    /** Head-tracking samples (only while [HeadTracking.START] is on); called on the reader thread. */
    private val onHead: (HeadSample) -> Unit = {},
) {

    fun battery(): Flow<AapBattery> = callbackFlow {
        val socket = AapProbe.createSocket(device)
        val connected = AtomicBoolean(false)
        // Noise-control session of this connection; guarded by sessionLock so a closing connection
        // never attaches or reports after it detached.
        val sessionLock = Any()
        var closed = false
        var session: NoiseControl.Session? = null
        // connect() can hang (e.g. AirPods still busy right after connecting): closing aborts it.
        val watchdog = launch {
            delay(CONNECT_TIMEOUT_MS)
            if (!connected.get()) {
                Log.w(TAG, "Connect timed out")
                runCatching { socket.close() }
            }
        }
        val reader = thread(name = "aap-reader", isDaemon = true) {
            try {
                socket.connect()
                connected.set(true)
                watchdog.cancel()
                val rawOut = socket.outputStream
                // The reader thread and NoiseControl (UI) both write: one packet at a time.
                val out = object {
                    fun write(b: ByteArray) = synchronized(rawOut) {
                        Log.v(TAG, "-> ${b.toHex()}")
                        rawOut.write(b)
                    }
                }
                out.write(HANDSHAKE)
                Log.d(TAG, "Connected, handshake sent")

                val input = socket.inputStream
                val buffer = ByteArray(1024)
                var subscribed = false
                var gotBattery = false
                // Ask again if the AirPods ignore the first request (no battery after a few seconds).
                val resubscriber = launch {
                    repeat(RESUBSCRIBE_TRIES) {
                        delay(RESUBSCRIBE_MS)
                        if (gotBattery) return@launch
                        Log.d(TAG, "No battery yet, re-requesting notifications")
                        runCatching { out.write(SET_FEATURES); out.write(REQUEST_NOTIFICATIONS) }
                    }
                }
                while (true) {
                    // L2CAP keeps message boundaries: one read = one packet.
                    val n = input.read(buffer)
                    if (n < 0) break
                    val packet = buffer.copyOf(n)
                    // Head samples arrive ~25 times a second: hand them over without logging.
                    val head = HeadTracking.parse(packet)
                    if (head != null) {
                        onHead(head)
                        continue
                    }
                    Log.v(TAG, "<- ${packet.toHex()}")
                    // Subscribe only after the AirPods answer the handshake (01 00 04 00 ...).
                    if (!subscribed && n >= 4 && packet[0] == 0x01.toByte() && packet[2] == 0x04.toByte()) {
                        subscribed = true
                        out.write(SET_FEATURES)
                        out.write(REQUEST_NOTIFICATIONS)
                        out.write(HOST_CAPABILITIES)
                        Log.d(TAG, "Handshake answered, subscribed to notifications")
                        synchronized(sessionLock) {
                            if (!closed) session = NoiseControl.attach { out.write(it) }
                        }
                        onReady()
                    }
                    PressControl.parse(packet)?.let { press ->
                        Log.d(TAG, "Stem press $press")
                        onPress(press)
                    }
                    ListeningMode.parse(packet)?.let { mode ->
                        Log.d(TAG, "Listening mode $mode")
                        synchronized(sessionLock) { session?.let { NoiseControl.onReported(it, mode) } }
                    }
                    AutoPause.parse(packet)?.let(onEar)
                    parseModelNumber(packet)?.let { number ->
                        Log.d(TAG, "Model number $number")
                        AirPodsStatus.MODEL_NUMBERS[number]?.let(ExactBattery::setModel)
                    }
                    parseBattery(packet)?.let {
                        gotBattery = true
                        Log.d(TAG, "Battery $it")
                        trySend(it)
                    }
                }
                resubscriber.cancel()
                close()
            } catch (e: Exception) {
                close(e)
            }
        }
        awaitClose {
            synchronized(sessionLock) {
                closed = true
                session?.let(NoiseControl::detach)
                session = null
            }
            runCatching { socket.close() } // unblocks the reader
            reader.interrupt()
        }
    }

    companion object {
        private const val TAG = "AapClient"
        private const val CONNECT_TIMEOUT_MS = 8_000L
        private const val RESUBSCRIBE_MS = 3_000L
        private const val RESUBSCRIBE_TRIES = 3

        private val HANDSHAKE = bytes(0x00, 0x00, 0x04, 0x00, 0x01, 0x00, 0x02, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00)
        private val SET_FEATURES = bytes(0x04, 0x00, 0x04, 0x00, 0x4D, 0x00, 0xD7, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00)
        private val REQUEST_NOTIFICATIONS = bytes(0x04, 0x00, 0x04, 0x00, 0x0F, 0x00, 0xFF, 0xFF, 0xFF, 0xFF)
        /** "Host capabilities": tells the AirPods which features this phone supports. */
        private val HOST_CAPABILITIES = bytes(0x04, 0x00, 0x04, 0x00, 0x29, 0x00, 0x00, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF)

        private const val COMPONENT_RIGHT = 0x02
        private const val COMPONENT_LEFT = 0x04
        private const val COMPONENT_CASE = 0x08
        private const val STATUS_CHARGING = 0x01
        private const val STATUS_DISCONNECTED = 0x04

        /**
         * Battery notification: 04 00 04 00 04 00 [count] then [count] x 5 bytes:
         * [component] 01 [percent] [status] 01.
         */
        fun parseBattery(p: ByteArray): AapBattery? {
            val header = bytes(0x04, 0x00, 0x04, 0x00, 0x04, 0x00)
            if (p.size < 7 || !p.copyOfRange(0, 6).contentEquals(header)) return null
            val count = p[6].toInt() and 0xFF
            var left: Int? = null
            var right: Int? = null
            var case: Int? = null
            var leftCharging = false
            var rightCharging = false
            var caseCharging = false
            for (k in 0 until count) {
                val i = 7 + k * 5
                if (i + 4 > p.size) break
                val component = p[i].toInt() and 0xFF
                val percent = p[i + 2].toInt() and 0xFF
                val status = p[i + 3].toInt() and 0xFF
                val value = percent.takeIf { status != STATUS_DISCONNECTED && it in 0..100 }
                val charging = status == STATUS_CHARGING
                when (component) {
                    COMPONENT_LEFT -> { left = value; leftCharging = charging }
                    COMPONENT_RIGHT -> { right = value; rightCharging = charging }
                    COMPONENT_CASE -> { case = value; caseCharging = charging }
                }
            }
            return AapBattery(left, right, case, leftCharging, rightCharging, caseCharging)
        }

        private val MODEL_NUMBER = Regex("A\\d{4}")

        /**
         * Device info: 04 00 04 00 1D 00, a few bytes, then NUL-separated strings: name, model
         * number (e.g. "A3055"), maker, serial, firmware...
         */
        fun parseModelNumber(p: ByteArray): String? {
            val header = bytes(0x04, 0x00, 0x04, 0x00, 0x1D, 0x00)
            if (p.size < 7 || !p.copyOfRange(0, 6).contentEquals(header)) return null
            return String(p, 6, p.size - 6, Charsets.ISO_8859_1).split('\u0000').firstOrNull(MODEL_NUMBER::matches)
        }

        private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
    }
}
