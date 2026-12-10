package com.podbattery.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TapUnlockTest {
    @Test fun seventhQuickTapUnlocks() {
        val t = TapUnlock()
        repeat(6) { assertFalse(t.tap(it * 200L)) }
        assertTrue(t.tap(6 * 200L))
    }

    @Test fun slowTapsStartOver() {
        val t = TapUnlock()
        repeat(6) { t.tap(it * 200L) }
        assertFalse(t.tap(6 * 200L + 5_000L)) // pause > window: counting restarts at 1
    }

    @Test fun countsAgainAfterUnlock() {
        val t = TapUnlock()
        repeat(7) { t.tap(it * 100L) }
        assertFalse(t.tap(800L))
    }
}
