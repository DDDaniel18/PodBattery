package com.podbattery.ble

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.sqrt

/** One head-tracking sample: rotation rate and gravity, both in the AirPods' own (tilted) axes. */
data class HeadSample(val gyro: Vec, val gravity: Vec)

data class Vec(val x: Double, val y: Double, val z: Double) {
    operator fun minus(o: Vec) = Vec(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Double) = Vec(x * k, y * k, z * k)
    infix fun dot(o: Vec) = x * o.x + y * o.y + z * o.z
    val length get() = sqrt(this dot this)
}

/**
 * AirPods head-tracking stream (opcode 0x17). Off by default; while on, the AirPods send ~25
 * samples a second, so keep it on only while it's needed (a ringing call).
 */
object HeadTracking {
    /** Control command OWNS_CONNECTION = 1; the AirPods don't stream to a phone that doesn't own them. */
    val TAKE_OVER = bytes(0x04, 0x00, 0x04, 0x00, 0x09, 0x00, 0x06, 0x01, 0x00, 0x00, 0x00)
    val START = bytes(
        0x04, 0x00, 0x04, 0x00, 0x17, 0x00, 0x00, 0x00, 0x10, 0x00, 0x0F, 0x00, 0x08, 0x73, 0x42, 0x0B,
        0x08, 0x10, 0x10, 0x02, 0x1A, 0x05, 0x01, 0x40, 0x9C, 0x00, 0x00,
    )
    val STOP = bytes(
        0x04, 0x00, 0x04, 0x00, 0x17, 0x00, 0x00, 0x00, 0x10, 0x00, 0x0F, 0x00, 0x08, 0x75, 0x42, 0x0B,
        0x08, 0x10, 0x10, 0x02, 0x1A, 0x05, 0x01, 0x00, 0x00, 0x00, 0x00,
    )

    /**
     * Motion packet: 04 00 04 00 17 00 ... 08 [counter varint] 10 01 3A [len] [sensor data].
     * The counter is 1 or 2 bytes, so fields are found from the 0x3A marker: gyro at +32/+34/+36,
     * gravity (milli-g) at +50/+52/+54, all int16 LE. Packets without a sane gravity are skipped.
     */
    fun parse(p: ByteArray): HeadSample? {
        if (p.size < 6 || p[0] != 0x04.toByte() || p[4] != 0x17.toByte() || p[5] != 0x00.toByte()) return null
        val base = (12 until minOf(p.size, 24)).firstOrNull { p[it] == 0x3A.toByte() } ?: return null
        if (base + 56 > p.size) return null
        fun v(i: Int) = Vec(int16(p, base + i), int16(p, base + i + 2), int16(p, base + i + 4))
        val gravity = v(50)
        if (gravity.length !in 700.0..1300.0) return null
        return HeadSample(v(32), gravity)
    }

    private fun int16(p: ByteArray, i: Int) = ((p[i + 1].toInt() shl 8) or (p[i].toInt() and 0xFF)).toDouble()

    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
}

/**
 * Nod ("yes") and shake ("no") from head-tracking samples. A shake turns the head around the
 * vertical, so the rotation is along gravity; a nod turns it across. A gesture is a few quick
 * back-and-forth swings of the dominant kind.
 */
class HeadGestures {
    enum class Gesture { NOD, SHAKE }

    private data class Swing(val at: Long, val sign: Int)

    private val swings = mapOf(Gesture.NOD to ArrayDeque<Swing>(), Gesture.SHAKE to ArrayDeque())
    private var nodAxis: Vec? = null

    /** [atMs]: sample time. Returns a gesture once, when it completes. */
    fun onSample(sample: HeadSample, atMs: Long): Gesture? {
        val up = sample.gravity * (1 / sample.gravity.length)
        val yaw = sample.gyro dot up
        val across = sample.gyro - up * yaw
        val kind: Gesture
        val sign: Int
        if (abs(yaw) >= across.length) {
            if (abs(yaw) < MIN_RATE) return null
            kind = Gesture.SHAKE
            sign = if (yaw > 0) 1 else -1
        } else {
            if (across.length < MIN_RATE) return null
            kind = Gesture.NOD
            val axis = nodAxis?.takeIf { swings.getValue(Gesture.NOD).isNotEmpty() } ?: across
            nodAxis = axis
            sign = if (across dot axis > 0) 1 else -1
        }
        val list = swings.getValue(kind)
        while (list.isNotEmpty() && atMs - list.first().at > WINDOW_MS) list.removeFirst()
        if (list.lastOrNull()?.sign != sign) list.addLast(Swing(atMs, sign))
        if (list.size < SWINGS) return null
        swings.values.forEach { it.clear() }
        return kind
    }

    private companion object {
        /** Gyro units; a deliberate nod or shake peaks at 300-1000, small movements stay under 150. */
        const val MIN_RATE = 180.0
        const val SWINGS = 4
        const val WINDOW_MS = 1_500L
    }
}

/** "Answer calls with head gestures" setting. Off by default: it needs phone permissions. */
object HeadGesturePrefs {
    private const val PREFS = "gestures"
    private const val KEY = "headGestures"
    private val _enabled = MutableStateFlow<Boolean?>(null)

    fun enabled(context: Context): Boolean = _enabled.value ?: context
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)
        .also { _enabled.value = it }

    fun flow(context: Context): StateFlow<Boolean?> {
        enabled(context)
        return _enabled.asStateFlow()
    }

    fun set(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, enabled).apply()
        _enabled.value = enabled
    }
}
