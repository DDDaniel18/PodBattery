package com.podbattery.ble

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class BudPlace { IN_EAR, OUT_OF_EAR, IN_CASE }

/**
 * Pauses media when a bud leaves your ear and resumes it when it goes back, like an iPhone.
 * Pure logic: the service feeds it AAP in-ear packets and does the actual pause / play.
 */
class AutoPause {
    enum class Action { PAUSE, PLAY }

    private var inEar: Int? = null
    /** Buds that were in the ear when we paused; null = we didn't pause anything. */
    private var pausedWith: Int? = null

    /** [musicActive]: something is playing right now (pass false to never pause). */
    fun onPlaces(places: List<BudPlace>, musicActive: Boolean): Action? {
        val now = places.count { it == BudPlace.IN_EAR }
        val before = inEar
        inEar = now
        if (before == null || now == before) {
            if (places.all { it == BudPlace.IN_CASE }) pausedWith = null
            return null
        }
        if (now < before) {
            val pause = musicActive && pausedWith == null
            if (pause) pausedWith = before
            // Back in the case = done listening; an iPhone doesn't resume later either.
            if (places.all { it == BudPlace.IN_CASE }) pausedWith = null
            return if (pause) Action.PAUSE else null
        }
        val target = pausedWith ?: return null
        if (now < target) return null
        pausedWith = null
        // Not gated on musicActive: it stays true for a few seconds after a pause, and PLAY (unlike
        // PLAY_PAUSE) does nothing if the music is already playing.
        return Action.PLAY
    }

    companion object {
        /** In-ear packet: 04 00 04 00 06 00 [bud] [bud]; 00 = in ear, 01 = out, 02 = in case. */
        fun parse(p: ByteArray): List<BudPlace>? {
            if (p.size < 8) return null
            val header = byteArrayOf(0x04, 0x00, 0x04, 0x00, 0x06, 0x00)
            if (!p.copyOfRange(0, 6).contentEquals(header)) return null
            // 03 = in a closed case (seen with one bud in the ear and the other in the closed case).
            // Anything else unknown still counts as "not in the ear", so the packet isn't lost.
            return listOf(p[6], p[7]).map {
                when (it.toInt()) {
                    0 -> BudPlace.IN_EAR
                    2, 3 -> BudPlace.IN_CASE
                    else -> BudPlace.OUT_OF_EAR
                }
            }
        }
    }
}

/** "Automatic ear detection" setting. On by default, like an iPhone. */
object EarDetectionPrefs {
    private const val PREFS = "gestures"
    private const val KEY = "earDetection"
    private val _enabled = MutableStateFlow<Boolean?>(null)

    fun enabled(context: Context): Boolean = _enabled.value ?: context
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, true)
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
