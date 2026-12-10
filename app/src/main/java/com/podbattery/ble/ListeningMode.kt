package com.podbattery.ble

/**
 * AirPods listening mode (noise control), set and reported over AAP as control command 0x0D:
 * `04 00 04 00 09 00 0D [mode] 00 00 00`. Codes as used by LibrePods.
 */
enum class ListeningMode(val code: Int, val label: String, val shortLabel: String) {
    OFF(1, "Off", "OFF"),
    ANC(2, "Noise Cancel", "ANC"),
    TRANSPARENCY(3, "Transparency", "TRANSP"),
    ADAPTIVE(4, "Adaptive", "ADAPT");

    fun command(): ByteArray = HEADER + byteArrayOf(code.toByte(), 0, 0, 0)

    companion object {
        private val HEADER = byteArrayOf(0x04, 0x00, 0x04, 0x00, 0x09, 0x00, 0x0D)

        fun fromCode(code: Int): ListeningMode? = entries.firstOrNull { it.code == code }

        /** The mode in a listening-mode report from the AirPods, or null for any other packet. */
        fun parse(packet: ByteArray): ListeningMode? {
            if (packet.size < HEADER.size + 1) return null
            if (!packet.copyOfRange(0, HEADER.size).contentEquals(HEADER)) return null
            return fromCode(packet[HEADER.size].toInt() and 0xFF)
        }
    }
}
