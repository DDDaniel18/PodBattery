package com.podbattery.ble

import com.podbattery.model.AirPodsStatus
import com.podbattery.model.LidState

/**
 * Turns the stream of raw broadcasts into the current status of *your* AirPods.
 * Shared by the screen and the notification service.
 *
 * - Each bud broadcasts the state of both, so the newest matching packet wins.
 * - The broadcast has no per-device ID, so "yours" = a supported model, near the phone. Once a
 *   model is tracked, other models are ignored until it goes stale, so two pairs nearby don't
 *   make it flip back and forth.
 * - Only a bud in the case knows the lid state; the buds take turns broadcasting, so the
 *   last known lid state is carried over the other bud's packets for a few seconds.
 */
class AirPodsTracker(private val accepts: (Int) -> Boolean = AirPodsStatus::isSupported) {
    private var lastKnownLid = LidState.UNKNOWN
    private var lidAt = 0L

    /** Last status seen, however old. */
    var latest: AirPodsStatus? = null
        private set
    var latestAt = 0L
        private set

    /** Returns true if the packet came from your AirPods and updated [latest]. */
    fun onPacket(packet: RawPacket): Boolean {
        if (packet.rssi < MIN_RSSI) return false
        val parsed = ProximityParser.parse(packet.bytes, packet.rssi) ?: return false
        if (!accepts(parsed.modelId)) return false
        val tracked = latest?.takeIf { packet.timestamp - latestAt <= STATUS_STALE_MS }
        if (tracked != null && tracked.modelId != parsed.modelId) return false

        if (parsed.lid != LidState.UNKNOWN) {
            lastKnownLid = parsed.lid
            lidAt = packet.timestamp
        }
        val lid = when {
            parsed.lid != LidState.UNKNOWN -> parsed.lid
            packet.timestamp - lidAt <= LID_HOLD_MS -> lastKnownLid
            else -> LidState.UNKNOWN
        }
        latest = parsed.copy(lid = lid)
        latestAt = packet.timestamp
        return true
    }

    /** [latest], or null if your AirPods have been silent for too long. */
    fun current(now: Long = System.currentTimeMillis()): AirPodsStatus? =
        latest?.takeIf { now - latestAt <= STATUS_STALE_MS }

    companion object {
        /** Roughly 1-2 m; worn AirPods measured -50 to -56 dBm with the phone in hand. */
        const val MIN_RSSI = -70
        const val STATUS_STALE_MS = 15_000L
        const val LID_HOLD_MS = 5_000L
    }
}
