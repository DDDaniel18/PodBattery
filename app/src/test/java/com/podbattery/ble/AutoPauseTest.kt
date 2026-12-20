package com.podbattery.ble

import com.podbattery.ble.AutoPause.Action
import com.podbattery.ble.BudPlace.IN_CASE
import com.podbattery.ble.BudPlace.IN_EAR
import com.podbattery.ble.BudPlace.OUT_OF_EAR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutoPauseTest {
    private val both = listOf(IN_EAR, IN_EAR)
    private val one = listOf(IN_EAR, OUT_OF_EAR)
    private val none = listOf(OUT_OF_EAR, OUT_OF_EAR)
    private val cased = listOf(IN_CASE, IN_CASE)

    @Test fun parsesRealPackets() {
        val p = byteArrayOf(0x04, 0x00, 0x04, 0x00, 0x06, 0x00, 0x00, 0x01)
        assertEquals(one, AutoPause.parse(p))
        assertEquals(cased, AutoPause.parse(byteArrayOf(0x04, 0x00, 0x04, 0x00, 0x06, 0x00, 0x02, 0x02)))
        assertNull(AutoPause.parse(byteArrayOf(0x04, 0x00, 0x04, 0x00, 0x04, 0x00, 0x00, 0x00)))
    }

    @Test fun pausesWhenBudComesOutAndResumesWhenBack() {
        val a = AutoPause()
        assertNull(a.onPlaces(both, musicActive = true))
        assertEquals(Action.PAUSE, a.onPlaces(one, musicActive = true))
        assertEquals(Action.PLAY, a.onPlaces(both, musicActive = false))
    }

    @Test fun doesNothingWhenNothingPlays() {
        val a = AutoPause()
        a.onPlaces(both, musicActive = false)
        assertNull(a.onPlaces(one, musicActive = false))
        assertNull(a.onPlaces(both, musicActive = false))
    }

    @Test fun resumesOnlyWhenAllPausedBudsAreBack() {
        val a = AutoPause()
        a.onPlaces(both, true)
        assertEquals(Action.PAUSE, a.onPlaces(one, true))
        assertNull(a.onPlaces(none, false))
        assertNull(a.onPlaces(one, false))
        assertEquals(Action.PLAY, a.onPlaces(both, false))
    }

    @Test fun noResumeAfterBudsGoBackInTheCase() {
        val a = AutoPause()
        a.onPlaces(both, true)
        assertEquals(Action.PAUSE, a.onPlaces(none, true))
        assertNull(a.onPlaces(cased, false))
        assertNull(a.onPlaces(both, false))
    }

    @Test fun resumesEvenIfMusicStillReportedActive() {
        val a = AutoPause()
        a.onPlaces(both, true)
        a.onPlaces(one, true)
        assertEquals(Action.PLAY, a.onPlaces(both, musicActive = true))
    }

    @Test fun singleBudWithOtherInClosedCase() {
        fun packet(a: Int, b: Int) = byteArrayOf(0x04, 0x00, 0x04, 0x00, 0x06, 0x00, a.toByte(), b.toByte())
        val a = AutoPause()
        a.onPlaces(AutoPause.parse(packet(0, 3))!!, true)
        assertEquals(Action.PAUSE, a.onPlaces(AutoPause.parse(packet(1, 3))!!, true))
        assertEquals(Action.PLAY, a.onPlaces(AutoPause.parse(packet(0, 3))!!, false))
    }

    @Test fun repeatedPacketsAreIgnored() {
        val a = AutoPause()
        a.onPlaces(both, true)
        assertEquals(Action.PAUSE, a.onPlaces(one, true))
        assertNull(a.onPlaces(one, false))
    }
}
