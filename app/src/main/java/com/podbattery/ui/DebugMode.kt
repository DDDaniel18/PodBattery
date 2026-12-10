package com.podbattery.ui

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Counts quick taps; the [required]th tap in a row (each within [windowMs] of the last) returns true. */
class TapUnlock(private val required: Int = 7, private val windowMs: Long = 1_500L) {
    private var count = 0
    private var last = Long.MIN_VALUE

    fun tap(now: Long): Boolean {
        count = if (last != Long.MIN_VALUE && now - last <= windowMs) count + 1 else 1
        last = now
        if (count < required) return false
        count = 0
        last = Long.MIN_VALUE
        return true
    }
}

/** Hidden debug tools (packet sniffer, AAP probe, test popup). Off by default, remembered. */
object DebugMode {
    private const val PREFS = "debug"
    private const val KEY = "enabled"
    private val _enabled = MutableStateFlow<Boolean?>(null)

    fun flow(context: Context): StateFlow<Boolean?> {
        if (_enabled.value == null) {
            _enabled.value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)
        }
        return _enabled.asStateFlow()
    }

    fun set(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, enabled).apply()
        _enabled.value = enabled
    }
}
