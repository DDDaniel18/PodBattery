package com.podbattery.ble

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** State of the AAP connection, as text for the debug panel. Set by BatteryService. */
object AapStatus {
    private val _text = MutableStateFlow("Service not running")
    val text: StateFlow<String> = _text.asStateFlow()

    fun set(text: String) {
        _text.value = text
    }
}
