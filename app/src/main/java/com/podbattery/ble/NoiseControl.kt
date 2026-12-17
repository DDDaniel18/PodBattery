package com.podbattery.ble

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Current AirPods listening mode, and the way to change it. [AapClient] attaches a writer while its
 * AAP connection is open (one connection for battery and commands); the UI only talks to this object.
 *
 * Each connection gets a [Session]; calls with a session that is no longer current are ignored, so a
 * dying connection can't leave a stale mode or a dead "enabled" switch behind.
 */
object NoiseControl {
    class Session internal constructor(val writer: (ByteArray) -> Unit)

    private val _mode = MutableStateFlow<ListeningMode?>(null)
    private val _available = MutableStateFlow(false)

    /** Mode to show: the tapped one until the AirPods confirm, else the last reported. Null = unknown. */
    val mode: StateFlow<ListeningMode?> = _mode.asStateFlow()

    /** True while an AAP connection can carry commands. */
    val available: StateFlow<Boolean> = _available.asStateFlow()

    private val lock = Any()
    private var current: Session? = null
    private var reported: ListeningMode? = null

    /**
     * Ask the AirPods to switch. Shows [mode] right away; call [settle] a little later to fall back to
     * the reported mode if the AirPods never confirmed it. Returns false if nothing was sent.
     */
    fun request(mode: ListeningMode): Boolean {
        val session = synchronized(lock) {
            val s = current ?: return false
            _mode.value = mode
            s
        }
        return try {
            session.writer(mode.command())
            true
        } catch (e: Exception) {
            synchronized(lock) { if (current === session) _mode.value = reported }
            false
        }
    }

    /** The mode the AirPods last reported (not an unconfirmed tap). */
    fun reportedMode(): ListeningMode? = synchronized(lock) { reported }

    /** Send any AAP packet over the open connection. Returns false if nothing was sent. */
    fun send(packet: ByteArray): Boolean {
        val session = synchronized(lock) { current } ?: return false
        return runCatching { session.writer(packet) }.isSuccess
    }

    /** Drop an unconfirmed tap: show what the AirPods last reported. */
    fun settle() = synchronized(lock) {
        if (current != null) _mode.value = reported
    }

    fun attach(writer: (ByteArray) -> Unit): Session = synchronized(lock) {
        Session(writer).also {
            current = it
            reported = null
            _mode.value = null
            _available.value = true
        }
    }

    fun onReported(session: Session, mode: ListeningMode) = synchronized(lock) {
        if (current !== session) return@synchronized
        reported = mode
        _mode.value = mode
    }

    fun detach(session: Session) = synchronized(lock) {
        if (current !== session) return@synchronized
        current = null
        reported = null
        _available.value = false
        _mode.value = null
    }
}
