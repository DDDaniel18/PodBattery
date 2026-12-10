package com.podbattery.ble

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ListeningModeTest {
    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    @Test fun parsesAncReport() {
        assertEquals(ListeningMode.ANC, ListeningMode.parse(bytes(0x04, 0x00, 0x04, 0x00, 0x09, 0x00, 0x0D, 0x02, 0x00, 0x00, 0x00)))
    }

    @Test fun ignoresBatteryPacket() {
        assertNull(ListeningMode.parse(bytes(0x04, 0x00, 0x04, 0x00, 0x04, 0x00, 0x01, 0x02, 0x01, 0x50, 0x00, 0x01)))
    }

    @Test fun ignoresUnknownModeCode() {
        assertNull(ListeningMode.parse(bytes(0x04, 0x00, 0x04, 0x00, 0x09, 0x00, 0x0D, 0x05, 0x00, 0x00, 0x00)))
    }

    @Test fun ignoresTruncatedPacket() {
        assertNull(ListeningMode.parse(bytes(0x04, 0x00, 0x04, 0x00, 0x09, 0x00, 0x0D)))
    }

    @Test fun buildsAdaptiveCommand() {
        assertArrayEquals(
            bytes(0x04, 0x00, 0x04, 0x00, 0x09, 0x00, 0x0D, 0x04, 0x00, 0x00, 0x00),
            ListeningMode.ADAPTIVE.command(),
        )
    }
}
