package com.podbattery.ble

import com.podbattery.model.AirPodsStatus

/** One packet in the capture log, numbered like Wireshark's "No." column. */
class CapturedPacket(val no: Int, val packet: RawPacket)

/** A line in the packet details tree; [start]/[length] = the bytes it covers in the hex dump. */
class Field(
    val label: String,
    val start: Int = -1,
    val length: Int = 0,
    val children: List<Field> = emptyList(),
)

/** Wireshark-style decoding of Apple proximity-pairing packets (layout: see [ProximityParser]). */
object Dissector {

    /** One-line summary for the packet list's Info column. */
    fun info(bytes: ByteArray): String {
        val s = ProximityParser.parse(bytes, 0)
            ?: return "Apple type 0x%02X, %d bytes".format(bytes.getOrNull(0)?.toInt()?.and(0xFF) ?: 0, bytes.size)
        fun pct(v: Int?, charging: Boolean) = (v?.toString() ?: "?") + if (charging) "+" else ""
        val lid = when (s.lid) {
            com.podbattery.model.LidState.OPEN -> " lid=open"
            com.podbattery.model.LidState.CLOSED -> " lid=closed"
            com.podbattery.model.LidState.UNKNOWN -> ""
        }
        val ears = listOfNotNull("L".takeIf { s.leftInEar }, "R".takeIf { s.rightInEar })
        val ear = if (ears.isEmpty()) "" else " ear=" + ears.joinToString("")
        return "${s.modelName} L=${pct(s.left, s.leftCharging)} R=${pct(s.right, s.rightCharging)} " +
            "C=${pct(s.case, s.caseCharging)}$lid$ear"
    }

    fun dissect(c: CapturedPacket, captureStart: Long): List<Field> {
        val p = c.packet
        val b = p.bytes
        val frame = Field(
            "Frame ${c.no}: ${b.size} bytes, RSSI ${p.rssi} dBm",
            0, b.size,
            listOf(
                Field("Arrival: +%.3f s".format((p.timestamp - captureStart) / 1000.0)),
                Field("Source: ${p.address} (random, rotates)"),
                Field("RSSI: ${p.rssi} dBm"),
            ),
        )
        val adv = Field("Bluetooth LE Advertising, Manufacturer Specific (0xFF)")
        return listOf(frame, adv, apple(b))
    }

    private fun apple(b: ByteArray): Field {
        fun u(i: Int) = b[i].toInt() and 0xFF
        val title = "Apple, Inc. (Company ID 0x004C)"
        if (b.size < 9 || u(0) != 0x07) {
            return Field(title, 0, b.size, listOf(Field("Type: 0x%02X (not proximity pairing)".format(b.getOrNull(0) ?: 0), 0, 1)))
        }
        val status = u(5)
        val flipped = !status.bit(5)
        val thisInCase = status.bit(6)
        val earSwapped = flipped xor thisInCase
        val model = (u(3) shl 8) or u(4)
        val modelName = AirPodsStatus.KNOWN_MODELS[model] ?: "Unknown"
        val hiBud = if (flipped) "Left" else "Right"
        val loBud = if (flipped) "Right" else "Left"
        val charge = u(7) shr 4

        val fields = mutableListOf(
            Field("Type: Proximity Pairing (0x07)", 0, 1),
            Field("Length: ${u(1)}", 1, 1),
            Field("Prefix: 0x%02X".format(u(2)), 2, 1),
            Field("Device Model: $modelName (0x%04X)".format(model), 3, 2),
            Field(
                "Status: 0x%02X".format(status), 5, 1,
                listOf(
                    bits(status, 6, "Broadcasting bud in case: ${yes(thisInCase)}", 5),
                    bits(status, 5, "Broadcasting bud: ${if (flipped) "Right" else "Left"}", 5),
                    bits(status, 4, "One bud in case: ${yes(status.bit(4))}", 5),
                    bits(status, 3, "${if (earSwapped) "Left" else "Right"} in ear: ${yes(status.bit(3))}", 5),
                    bits(status, 2, "Both buds in case: ${yes(status.bit(2))}", 5),
                    bits(status, 1, "${if (earSwapped) "Right" else "Left"} in ear: ${yes(status.bit(1))}", 5),
                ),
            ),
            Field(
                "Bud Battery: 0x%02X".format(u(6)), 6, 1,
                listOf(
                    bits(u(6), 4, "$hiBud: ${level(u(6) shr 4)}", 6, width = 4),
                    bits(u(6), 0, "$loBud: ${level(u(6) and 0x0F)}", 6, width = 4),
                ),
            ),
            Field(
                "Charging / Case Battery: 0x%02X".format(u(7)), 7, 1,
                listOf(
                    bits(u(7), 6, "Case charging: ${yes(charge.bit(2))}", 7),
                    bits(u(7), 5, "$hiBud charging: ${yes(charge.bit(1))}", 7),
                    bits(u(7), 4, "$loBud charging: ${yes(charge.bit(0))}", 7),
                    bits(u(7), 0, "Case: ${level(u(7) and 0x0F)}", 7, width = 4),
                ),
            ),
            Field(
                "Lid: 0x%02X".format(u(8)), 8, 1,
                listOf(
                    bits(u(8), 3, "Lid: ${if (u(8).bit(3)) "Closed" else "Open"}", 8),
                    bits(u(8), 0, "Open counter: ${u(8) and 0x07}", 8, width = 3),
                ),
            ),
        )
        if (b.size > 9) fields += Field("Color: 0x%02X".format(u(9)), 9, 1)
        if (b.size > 10) fields += Field("Suffix: 0x%02X".format(u(10)), 10, 1)
        if (b.size > 11) fields += Field("Encrypted Payload: ${b.size - 11} bytes", 11, b.size - 11)
        return Field(title, 0, b.size, fields)
    }

    /** Wireshark bitfield line, e.g. "..1. .... = Broadcasting bud: Left". */
    private fun bits(value: Int, bit: Int, text: String, byte: Int, width: Int = 1): Field {
        val chars = (7 downTo 0).map { n ->
            if (n in bit until bit + width) ('0' + ((value shr n) and 1)) else '.'
        }.joinToString("")
        return Field("${chars.take(4)} ${chars.drop(4)} = $text", byte, 1)
    }

    private fun level(v: Int) = when (v) {
        in 0..10 -> "${v * 10}%"
        15 -> "Unknown (15)"
        else -> "Invalid ($v)"
    }

    private fun yes(b: Boolean) = if (b) "Yes" else "No"
    private fun Int.bit(n: Int) = ((this shr n) and 1) == 1
}
