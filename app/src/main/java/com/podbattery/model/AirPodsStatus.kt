package com.podbattery.model

enum class LidState { OPEN, CLOSED, UNKNOWN }

/** Battery values are percentages in 10% steps; null means the value is unknown (e.g. bud out of range). */
data class AirPodsStatus(
    val modelId: Int,
    val left: Int?,
    val right: Int?,
    val case: Int?,
    val leftCharging: Boolean,
    val rightCharging: Boolean,
    val caseCharging: Boolean,
    val leftInEar: Boolean,
    val rightInEar: Boolean,
    /** Only known when the broadcasting bud is in the case. */
    val lid: LidState,
    val rssi: Int,
    /** Battery values are exact (1% steps) from the direct AAP connection, not the broadcast. */
    val exact: Boolean = false,
) {
    val modelName: String
        get() = KNOWN_MODELS[modelId] ?: "Unknown model (0x%04X)".format(modelId)

    companion object {
        const val AIRPODS_PRO_3 = 0x2720

        // Model IDs seen in the proximity-pairing broadcast.
        val KNOWN_MODELS = mapOf(
            AIRPODS_PRO_3 to "AirPods Pro 3", // confirmed from a real device, Dec 2026
            0x0220 to "AirPods (1st gen)",
            0x0F20 to "AirPods (2nd gen)",
            0x1320 to "AirPods (3rd gen)",
            0x0E20 to "AirPods Pro",
            0x1420 to "AirPods Pro 2",
            0x2420 to "AirPods Pro 2 (USB-C)",
            0x0A20 to "AirPods Max",
        )
    }
}
