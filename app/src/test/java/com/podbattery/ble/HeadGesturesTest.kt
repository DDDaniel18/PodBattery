package com.podbattery.ble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class HeadGesturesTest {
    // Gravity as recorded with the AirPods worn (milli-g, tilted axes).
    private val gravity = Vec(240.0, 960.0, 200.0)
    private val up = gravity * (1 / gravity.length)
    // Perpendicular to gravity: the axis a nod turns around.
    private val across = Vec(0.0, 200.0, -960.0).let { it - up * (it dot up) }.let { it * (1 / it.length) }

    /** [cycles] back-and-forth swings at ~1.7 Hz, 25 samples a second, peak [peak]. */
    private fun run(axis: Vec, peak: Double, cycles: Double): HeadGestures.Gesture? {
        val detector = HeadGestures()
        val samples = (cycles / 1.7 * 25).toInt()
        var result: HeadGestures.Gesture? = null
        for (i in 0 until samples) {
            val t = i / 25.0
            val g = detector.onSample(HeadSample(axis * (peak * sin(2 * PI * 1.7 * t)), gravity), (t * 1000).toLong())
            if (g != null && result == null) result = g
        }
        return result
    }

    @Test fun nodIsDetected() = assertEquals(HeadGestures.Gesture.NOD, run(across, 300.0, 3.0))

    @Test fun shakeIsDetected() = assertEquals(HeadGestures.Gesture.SHAKE, run(up, 600.0, 3.0))

    @Test fun smallMovementsAreIgnored() = assertNull(run(up, 120.0, 5.0))

    @Test fun singleTurnIsIgnored() = assertNull(run(up, 800.0, 1.0))

    @Test fun parsesMotionPacket() {
        val hex = "04 00 04 00 17 00 00 00 10 00 45 00 08 fa 05 10 01 3a 3e 08 10 1a 3a 01 50 f3 fa 79 " +
            "ac 40 00 00 03 00 42 0d 2d 50 08 00 00 00 00 00 00 00 00 00 00 ca ff 50 00 4f 00 d4 83 03 00 " +
            "00 00 7f 01 8e 03 06 05 79 01 8d 03 01 01 e2 48 23 37 85 17 00 00"
        val packet = hex.split(" ").map { it.toInt(16).toByte() }.toByteArray()
        val sample = HeadTracking.parse(packet)!!
        assertEquals(Vec(-54.0, 80.0, 79.0), sample.gyro)
        assertEquals(Vec(377.0, 909.0, 257.0), sample.gravity)
    }
}
