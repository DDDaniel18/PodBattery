package com.podbattery.ble

import com.podbattery.model.AirPodsStatus
import com.podbattery.model.LidState

/**
 * Decodes Apple's "proximity pairing" BLE message (manufacturer data, company ID 0x004C).
 * Android strips the 2-byte company ID, so index 0 is the message type.
 *
 *  [0]    0x07 = proximity pairing
 *  [1]    payload length (0x19)
 *  [2]    prefix (0x01)
 *  [3..4] device model (big-endian)
 *  [5]    status bits (bit 0 = lowest):
 *           1, 3 = in ear (which bud is which depends on bits 5 and 6)
 *           2 = both buds in case, 4 = one bud in case,
 *           5 = broadcasting bud is the left one (clear => left/right values are swapped),
 *           6 = broadcasting bud is in the case
 *  [6]    battery: two 4-bit values for the buds (0..10 => 0..100%, 15 => unknown)
 *  [7]    high nibble: charging flags (bit 0/1 buds, bit 2 case), low nibble: case battery
 *  [8]    lid: bit 3 set => closed (only valid when a bud is in the case)
 *  [9..10] color, suffix
 *  [11..] encrypted payload (needs a key from the AirPods, not used)
 *
 * Bit meanings follow CAPod (github.com/d4rken-org/capod) and match real AirPods Pro 3 (0x2720)
 * captures.
 */
object ProximityParser {
    const val APPLE_COMPANY_ID = 0x004C
    const val TYPE_PROXIMITY_PAIRING: Byte = 0x07
    private const val PAYLOAD_LENGTH = 0x19
    private const val PREFIX = 0x01
    private const val MIN_LENGTH = 9

    fun parse(data: ByteArray, rssi: Int): AirPodsStatus? {
        if (data.size < MIN_LENGTH || data[0] != TYPE_PROXIMITY_PAIRING) return null
        fun u(i: Int) = data[i].toInt() and 0xFF
        if (u(1) != PAYLOAD_LENGTH || u(2) != PREFIX) return null

        val modelId = (u(3) shl 8) or u(4)

        val status = u(5)
        val flipped = !status.bit(5)
        val thisPodInCase = status.bit(6)
        val bothInCase = status.bit(2)
        val earBitsSwapped = flipped xor thisPodInCase

        val budsHigh = u(6) shr 4
        val budsLow = u(6) and 0x0F
        val leftRaw = if (flipped) budsHigh else budsLow
        val rightRaw = if (flipped) budsLow else budsHigh

        val chargeFlags = u(7) shr 4
        val caseRaw = u(7) and 0x0F

        val lid = when {
            !(thisPodInCase || bothInCase) -> LidState.UNKNOWN
            u(8).bit(3) -> LidState.CLOSED
            else -> LidState.OPEN
        }

        return AirPodsStatus(
            modelId = modelId,
            left = toPercent(leftRaw),
            right = toPercent(rightRaw),
            case = toPercent(caseRaw),
            leftCharging = chargeFlags.bit(if (flipped) 1 else 0),
            rightCharging = chargeFlags.bit(if (flipped) 0 else 1),
            caseCharging = chargeFlags.bit(2),
            leftInEar = status.bit(if (earBitsSwapped) 3 else 1),
            rightInEar = status.bit(if (earBitsSwapped) 1 else 3),
            lid = lid,
            rssi = rssi,
        )
    }

    private fun Int.bit(n: Int): Boolean = ((this shr n) and 1) == 1

    private fun toPercent(value: Int): Int? = if (value in 0..10) value * 10 else null
}

fun ByteArray.toHex(): String = joinToString(" ") { "%02X".format(it) }
