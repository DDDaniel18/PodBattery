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

    /** Has noise control (ANC / Transparency); plain AirPods don't. */
    val hasAnc: Boolean
        get() = modelId in ANC_MODELS

    companion object {
        const val AIRPODS_PRO_3 = 0x2720
        const val AIRPODS_4 = 0x1920
        const val AIRPODS_4_ANC = 0x1B20

        // Model IDs seen in the proximity-pairing broadcast. Only Pro 3 is confirmed on a real
        // device; the rest come from CAPod / LibrePods.
        val KNOWN_MODELS = mapOf(
            AIRPODS_PRO_3 to "AirPods Pro 3",
            0x0220 to "AirPods (1st gen)",
            0x0F20 to "AirPods (2nd gen)",
            0x1320 to "AirPods (3rd gen)",
            AIRPODS_4 to "AirPods 4",
            AIRPODS_4_ANC to "AirPods 4 (ANC)",
            0x0E20 to "AirPods Pro",
            0x1420 to "AirPods Pro 2",
            0x2420 to "AirPods Pro 2 (USB-C)",
            0x0A20 to "AirPods Max",
            0x1F20 to "AirPods Max (USB-C)",
        )

        val ANC_MODELS = setOf(AIRPODS_PRO_3, AIRPODS_4_ANC, 0x0E20, 0x1420, 0x2420, 0x0A20, 0x1F20)

        /**
         * Bud model numbers reported over AAP. Needed because some AirPods (e.g. AirPods 4) only
         * send the encrypted broadcast, which has no model. A3055 is confirmed on a real device.
         */
        val MODEL_NUMBERS = mapOf(
            "A3050" to AIRPODS_4, "A3053" to AIRPODS_4, "A3054" to AIRPODS_4,
            "A3055" to AIRPODS_4_ANC, "A3056" to AIRPODS_4_ANC, "A3057" to AIRPODS_4_ANC,
            "A2698" to 0x1420, "A2699" to 0x1420, "A2931" to 0x1420,
            "A3047" to 0x2420, "A3048" to 0x2420, "A3049" to 0x2420,
        )

        fun isSupported(modelId: Int): Boolean = modelId in KNOWN_MODELS
    }
}
