package com.podbattery.ble

import com.podbattery.model.AirPodsStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AapModelNumberTest {
    private fun hex(s: String) = s.split(" ").map { it.toInt(16).toByte() }.toByteArray()

    // Start of the device-info packet from real AirPods 4 (ANC).
    private val airPods4Anc = hex(
        "04 00 04 00 1D 00 02 E3 00 04 00 41 69 72 50 6F 64 73 00 41 33 30 35 35 00 " +
            "41 70 70 6C 65 20 49 6E 63 2E 00 48 44 57 37 36 36 4E 34 39 43 00",
    )

    @Test fun readsModelNumber() {
        assertEquals("A3055", AapClient.parseModelNumber(airPods4Anc))
        assertEquals(AirPodsStatus.AIRPODS_4_ANC, AirPodsStatus.MODEL_NUMBERS["A3055"])
    }

    @Test fun ignoresOtherPackets() {
        assertNull(AapClient.parseModelNumber(hex("04 00 04 00 04 00 03 02 01 64 01 01")))
        assertNull(AapClient.parseModelNumber(hex("04 00 04 00 1D 00")))
    }
}
