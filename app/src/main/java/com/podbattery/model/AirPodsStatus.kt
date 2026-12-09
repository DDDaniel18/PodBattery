package com.podbattery.model

/** Battery values are percentages in 10% steps; null means the value is unknown (e.g. bud out of range). */
data class AirPodsStatus(
    val modelId: Int,
    val left: Int?,
    val right: Int?,
    val case: Int?,
    val leftCharging: Boolean,
    val rightCharging: Boolean,
    val caseCharging: Boolean,
    val rssi: Int,
) {
    val modelName: String
        get() = KNOWN_MODELS[modelId] ?: "Unknown model (0x%04X)".format(modelId)

    companion object {
        // Model IDs seen in the proximity-pairing broadcast. The AirPods Pro 3 ID is not confirmed yet:
        // read it from the debug list in the app and add it here.
        val KNOWN_MODELS = mapOf(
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
