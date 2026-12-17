package com.podbattery.ble

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Stem presses, with the code the AirPods use in a stem-press packet. */
enum class PressType(val code: Int, val label: String, val default: PressAction) {
    SINGLE(0x05, "Press once", PressAction.PLAY_PAUSE),
    DOUBLE(0x06, "Press twice", PressAction.NEXT),
    TRIPLE(0x07, "Press three times", PressAction.PREVIOUS),
    LONG(0x08, "Press and hold", PressAction.NOISE_CONTROL);

    /** Bit in the stem-config command: set = send this press to the app instead of handling it. */
    val bit: Int get() = 1 shl (code - 0x05)
}

enum class PressAction(val label: String) {
    PLAY_PAUSE("Play / Pause"),
    NEXT("Next track"),
    PREVIOUS("Previous track"),
    VOLUME_UP("Volume up"),
    VOLUME_DOWN("Volume down"),
    NOISE_CONTROL("Noise control"),
    ASSISTANT("Voice assistant"),
    NONE("Do nothing"),
}

/**
 * Custom stem-press actions, like the AirPods settings on an iPhone (and more: every press can be
 * remapped). Presses left at their default are handled by the AirPods as usual; the others are
 * redirected to the app over AAP (stem-config command 0x39) and run by the service.
 * Protocol from LibrePods.
 */
object PressControl {
    private val HEADER = byteArrayOf(0x04, 0x00, 0x04, 0x00)
    private const val STEM_PRESS = 0x19
    private const val CONTROL = 0x09
    private const val STEM_CONFIG = 0x39
    private const val LISTENING_MODE_CONFIGS = 0x1A
    private const val ALLOW_OFF = 0x34
    private const val OWNS_CONNECTION = 0x06

    /** Stem press: 04 00 04 00 19 00 [press type] [bud: 01 left, 02 right]. */
    fun parse(p: ByteArray): PressType? {
        if (p.size < 8 || !p.copyOfRange(0, 4).contentEquals(HEADER)) return null
        if (p[4].toInt() != STEM_PRESS || p[5].toInt() != 0) return null
        return PressType.entries.firstOrNull { it.code == p[6].toInt() }
    }

    private fun control(id: Int, value: Int) =
        HEADER + byteArrayOf(CONTROL.toByte(), 0x00, id.toByte(), value.toByte(), 0, 0, 0)

    fun stemConfig(actions: Map<PressType, PressAction>): ByteArray =
        control(STEM_CONFIG, PressType.entries.filter { actions[it] != it.default }.sumOf { it.bit })

    /** Modes that press-and-hold cycles through; bit (code - 1) per mode. */
    fun listeningModes(modes: Set<ListeningMode>): ByteArray =
        control(LISTENING_MODE_CONFIGS, modes.sumOf { 1 shl (it.code - 1) })

    /** "Allow Off" (an iPhone setting stored on the AirPods); Off can't be selected without it. */
    fun allowOff(allow: Boolean): ByteArray = control(ALLOW_OFF, if (allow) 0x01 else 0x02)

    /** Packets that apply the saved settings; sent on every connection and after a change. */
    fun setup(context: Context): List<ByteArray> = buildList {
        val actions = PressPrefs.actions(context)
        // Redirected presses go to the device that owns the connection (the AirPods can be
        // connected to a Mac at the same time), so claim it.
        if (PressType.entries.any { actions[it] != it.default }) add(control(OWNS_CONNECTION, 0x01))
        add(stemConfig(actions))
        PressPrefs.modesIfSet(context)?.let { modes ->
            add(allowOff(ListeningMode.OFF in modes))
            add(listeningModes(modes))
        }
    }

    /** Next mode in the press-and-hold cycle, in the order an iPhone uses. */
    fun nextMode(current: ListeningMode?, modes: Set<ListeningMode>): ListeningMode? {
        val order = listOf(ListeningMode.OFF, ListeningMode.TRANSPARENCY, ListeningMode.ADAPTIVE, ListeningMode.ANC)
            .filter { it in modes }
        if (order.isEmpty()) return null
        val i = order.indexOf(current)
        return order[(i + 1) % order.size]
    }
}

object PressPrefs {
    private const val PREFS = "gestures"
    private const val KEY_MODES = "holdModes"
    val DEFAULT_MODES = setOf(ListeningMode.ANC, ListeningMode.TRANSPARENCY, ListeningMode.ADAPTIVE)

    private val _actions = MutableStateFlow<Map<PressType, PressAction>?>(null)
    private val _modes = MutableStateFlow<Set<ListeningMode>?>(null)

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun actions(context: Context): Map<PressType, PressAction> = _actions.value ?: run {
        val p = prefs(context)
        PressType.entries.associateWith { type ->
            PressAction.entries.firstOrNull { it.name == p.getString("press_${type.name}", null) } ?: type.default
        }.also { _actions.value = it }
    }

    fun actionsFlow(context: Context): StateFlow<Map<PressType, PressAction>?> {
        actions(context)
        return _actions.asStateFlow()
    }

    fun setAction(context: Context, type: PressType, action: PressAction) {
        prefs(context).edit().putString("press_${type.name}", action.name).apply()
        _actions.value = actions(context) + (type to action)
    }

    /** Null until the user picks modes: until then the AirPods keep their own setting. */
    fun modesIfSet(context: Context): Set<ListeningMode>? {
        _modes.value?.let { return it }
        val saved = prefs(context).getInt(KEY_MODES, 0).takeIf { it != 0 } ?: return null
        return ListeningMode.entries.filter { saved and (1 shl (it.code - 1)) != 0 }.toSet().also { _modes.value = it }
    }

    fun modesFlow(context: Context): StateFlow<Set<ListeningMode>?> {
        modesIfSet(context)
        return _modes.asStateFlow()
    }

    fun setModes(context: Context, modes: Set<ListeningMode>) {
        prefs(context).edit().putInt(KEY_MODES, modes.sumOf { 1 shl (it.code - 1) }).apply()
        _modes.value = modes
    }
}
