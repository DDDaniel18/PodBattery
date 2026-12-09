package com.podbattery.ble

import com.podbattery.model.AirPodsStatus

/**
 * Decodes Apple's "proximity pairing" BLE message (manufacturer data, company ID 0x004C).
 * Android strips the 2-byte company ID, so index 0 is the message type.
 *
 *  [0]    0x07 = proximity pairing
 *  [1]    payload length
 *  [2]    prefix
 *  [3..4] device model (big-endian)
 *  [5]    status flags; bit 0x20 clear => left/right are swapped
 *  [6]    battery: two 4-bit values for the buds (0..10 => 0..100%, 15 => unknown)
 *  [7]    high nibble: charging flags, low nibble: case battery
 *  [8]    lid open counter
 *
 * Layout is from older AirPods; verify it against the AirPods Pro 3 using the raw packet list.
 */
object ProximityParser {
    const val APPLE_COMPANY_ID = 0x004C
    const val TYPE_PROXIMITY_PAIRING: Byte = 0x07
    private const val MIN_LENGTH = 9

    fun parse(data: ByteArray, rssi: Int): AirPodsStatus? {
        if (data.size < MIN_LENGTH || data[0] != TYPE_PROXIMITY_PAIRING) return null
        fun u(i: Int) = data[i].toInt() and 0xFF

        val modelId = (u(3) shl 8) or u(4)
        val flipped = (u(5) and 0x20) == 0

        val budsHigh = u(6) shr 4
        val budsLow = u(6) and 0x0F
        val leftRaw = if (flipped) budsHigh else budsLow
        val rightRaw = if (flipped) budsLow else budsHigh

        val chargeFlags = u(7) shr 4
        val caseRaw = u(7) and 0x0F

        return AirPodsStatus(
            modelId = modelId,
            left = toPercent(leftRaw),
            right = toPercent(rightRaw),
            case = toPercent(caseRaw),
            leftCharging = (chargeFlags and (if (flipped) 0b0010 else 0b0001)) != 0,
            rightCharging = (chargeFlags and (if (flipped) 0b0001 else 0b0010)) != 0,
            caseCharging = (chargeFlags and 0b0100) != 0,
            rssi = rssi,
        )
    }

    private fun toPercent(value: Int): Int? = if (value in 0..10) value * 10 else null
}

fun ByteArray.toHex(): String = joinToString(" ") { "%02X".format(it) }
