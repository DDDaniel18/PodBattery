package com.podbattery.ble

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NoiseControlTest {
    private val sent = mutableListOf<ByteArray>()

    @Before fun reset() {
        NoiseControl.detach(NoiseControl.attach {})
        sent.clear()
    }

    @Test fun requestWithoutConnectionSendsNothing() {
        assertFalse(NoiseControl.request(ListeningMode.ANC))
        assertNull(NoiseControl.mode.value)
        assertFalse(NoiseControl.available.value)
    }

    @Test fun requestSendsCommandAndShowsModeRightAway() {
        NoiseControl.attach { sent += it }
        assertTrue(NoiseControl.available.value)
        assertTrue(NoiseControl.request(ListeningMode.TRANSPARENCY))
        assertArrayEquals(ListeningMode.TRANSPARENCY.command(), sent.single())
        assertEquals(ListeningMode.TRANSPARENCY, NoiseControl.mode.value)
    }

    @Test fun reportFromAirPodsWins() {
        val s = NoiseControl.attach { sent += it }
        NoiseControl.request(ListeningMode.OFF)
        NoiseControl.onReported(s, ListeningMode.ANC)
        assertEquals(ListeningMode.ANC, NoiseControl.mode.value)
    }

    @Test fun reportArrivingDuringWriteIsNotOverwritten() {
        lateinit var s: NoiseControl.Session
        s = NoiseControl.attach { NoiseControl.onReported(s, ListeningMode.ANC) }
        NoiseControl.request(ListeningMode.OFF)
        assertEquals(ListeningMode.ANC, NoiseControl.mode.value)
    }

    @Test fun unconfirmedRequestSettlesBackToReportedMode() {
        val s = NoiseControl.attach { sent += it }
        NoiseControl.onReported(s, ListeningMode.ANC)
        NoiseControl.request(ListeningMode.OFF)
        NoiseControl.settle()
        assertEquals(ListeningMode.ANC, NoiseControl.mode.value)
    }

    @Test fun confirmedRequestStaysAfterSettle() {
        val s = NoiseControl.attach { sent += it }
        NoiseControl.onReported(s, ListeningMode.ANC)
        NoiseControl.request(ListeningMode.TRANSPARENCY)
        NoiseControl.onReported(s, ListeningMode.TRANSPARENCY)
        NoiseControl.settle()
        assertEquals(ListeningMode.TRANSPARENCY, NoiseControl.mode.value)
    }

    @Test fun failedWriteIsReportedAndKeepsMode() {
        val s = NoiseControl.attach { throw java.io.IOException("socket closed") }
        NoiseControl.onReported(s, ListeningMode.ADAPTIVE)
        assertFalse(NoiseControl.request(ListeningMode.OFF))
        assertEquals(ListeningMode.ADAPTIVE, NoiseControl.mode.value)
    }

    @Test fun detachClearsModeAndAvailability() {
        val s = NoiseControl.attach { sent += it }
        NoiseControl.onReported(s, ListeningMode.ANC)
        NoiseControl.detach(s)
        assertNull(NoiseControl.mode.value)
        assertFalse(NoiseControl.available.value)
        assertFalse(NoiseControl.request(ListeningMode.ANC))
    }

    @Test fun lateReportFromClosedConnectionIsIgnored() {
        val s = NoiseControl.attach { sent += it }
        NoiseControl.detach(s)
        NoiseControl.onReported(s, ListeningMode.ANC)
        assertNull(NoiseControl.mode.value)
    }

    @Test fun oldConnectionDetachDoesNotKillNewOne() {
        val old = NoiseControl.attach { sent += it }
        NoiseControl.attach { sent += it }
        NoiseControl.detach(old)
        assertTrue(NoiseControl.available.value)
    }

    @Test fun disconnectDuringWriteLeavesNoStaleMode() {
        lateinit var s: NoiseControl.Session
        s = NoiseControl.attach { NoiseControl.detach(s) }
        NoiseControl.request(ListeningMode.OFF)
        assertNull(NoiseControl.mode.value)
    }
}
