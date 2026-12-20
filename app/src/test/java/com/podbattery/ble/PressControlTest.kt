package com.podbattery.ble

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PressControlTest {
    private fun hex(s: String) = s.split(" ").map { it.toInt(16).toByte() }.toByteArray()

    @Test fun parsesStemPress() {
        assertEquals(PressType.DOUBLE, PressControl.parse(hex("04 00 04 00 19 00 06 01")))
        assertEquals(PressType.LONG, PressControl.parse(hex("04 00 04 00 19 00 08 02")))
        assertNull(PressControl.parse(hex("04 00 04 00 06 00 00 01")))
    }

    @Test fun stemConfigRedirectsOnlyChangedPresses() {
        val defaults = PressType.entries.associateWith { it.default }
        assertArrayEquals(hex("04 00 04 00 09 00 39 00 00 00 00"), PressControl.stemConfig(defaults))
        val custom = defaults + (PressType.DOUBLE to PressAction.VOLUME_UP) + (PressType.LONG to PressAction.ASSISTANT)
        assertArrayEquals(hex("04 00 04 00 09 00 39 0A 00 00 00"), PressControl.stemConfig(custom))
    }

    @Test fun listeningModesBitmask() {
        val modes = setOf(ListeningMode.ANC, ListeningMode.TRANSPARENCY, ListeningMode.ADAPTIVE)
        assertArrayEquals(hex("04 00 04 00 09 00 1A 0E 00 00 00"), PressControl.listeningModes(modes))
    }

    @Test fun cyclesInIphoneOrder() {
        val modes = setOf(ListeningMode.ANC, ListeningMode.TRANSPARENCY)
        assertEquals(ListeningMode.ANC, PressControl.nextMode(ListeningMode.TRANSPARENCY, modes))
        assertEquals(ListeningMode.TRANSPARENCY, PressControl.nextMode(ListeningMode.ANC, modes))
        assertEquals(ListeningMode.TRANSPARENCY, PressControl.nextMode(ListeningMode.ADAPTIVE, modes))
    }
}
