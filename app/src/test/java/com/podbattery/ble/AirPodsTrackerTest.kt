package com.podbattery.ble

import com.podbattery.model.AirPodsStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AirPodsTrackerTest {
    private fun packet(model: Int, at: Long, rssi: Int = -50) = RawPacket(
        address = "00:00:00:00:00:00",
        rssi = rssi,
        bytes = byteArrayOf(
            0x07, 0x19, 0x01, (model shr 8).toByte(), model.toByte(),
            0x20, 0x88.toByte(), 0x05, 0x00, 0x00, 0x00,
        ),
        timestamp = at,
    )

    @Test fun acceptsEveryKnownModel() {
        for (model in AirPodsStatus.KNOWN_MODELS.keys) {
            val tracker = AirPodsTracker()
            assertTrue("0x%04X".format(model), tracker.onPacket(packet(model, 1_000)))
            assertEquals(model, tracker.latest?.modelId)
        }
    }

    @Test fun ignoresUnknownModel() {
        val tracker = AirPodsTracker()
        assertFalse(tracker.onPacket(packet(0x9999, 1_000)))
        assertNull(tracker.latest)
    }

    @Test fun sticksToTrackedModelUntilStale() {
        val tracker = AirPodsTracker()
        tracker.onPacket(packet(AirPodsStatus.AIRPODS_4, 1_000))
        assertFalse(tracker.onPacket(packet(AirPodsStatus.AIRPODS_PRO_3, 2_000)))
        assertEquals(AirPodsStatus.AIRPODS_4, tracker.latest?.modelId)

        val later = 1_000 + AirPodsTracker.STATUS_STALE_MS + 1
        assertTrue(tracker.onPacket(packet(AirPodsStatus.AIRPODS_PRO_3, later)))
        assertEquals(AirPodsStatus.AIRPODS_PRO_3, tracker.latest?.modelId)
    }

    @Test fun ancOnlyOnModelsThatHaveIt() {
        val base = ProximityParser.parse(packet(AirPodsStatus.AIRPODS_4, 0).bytes, -50)!!
        assertFalse(base.hasAnc)
        assertTrue(base.copy(modelId = AirPodsStatus.AIRPODS_4_ANC).hasAnc)
        assertTrue(base.copy(modelId = AirPodsStatus.AIRPODS_PRO_3).hasAnc)
    }
}
