package com.podbattery.ble

import android.content.Context
import android.content.SharedPreferences
import com.podbattery.model.AirPodsStatus
import com.podbattery.model.LidState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Latest exact battery from the AAP connection (filled by the connection service while the
 * AirPods are connected). Everyone else merges it over the 10%-step broadcast values.
 */
object ExactBattery {
    private const val PREFS = "exact_battery"
    private const val MAX_AGE_MS = 12 * 60 * 60 * 1000L
    /** Exact and broadcast case values may differ this much (broadcast is in 10% steps). */
    private const val TOLERANCE = 10

    private val _state = MutableStateFlow<AapBattery?>(null)
    val state: StateFlow<AapBattery?> = _state.asStateFlow()

    private var prefs: SharedPreferences? = null
    private var lastCase: Int? = null
    private var lastCaseAt = 0L
    /** Model to show when only AAP data is available (the AAP battery packet has no model). */
    private var lastModel = AirPodsStatus.AIRPODS_PRO_3
    /** [lastModel] came from the connected AirPods themselves, so it beats any broadcast. */
    private var modelFromAap = false

    /** Load the last exact case value (the AirPods only report the case while a bud is inside). */
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        lastCase = p.getInt("case", -1).takeIf { it >= 0 }
        lastCaseAt = p.getLong("caseAt", 0L)
        lastModel = p.getInt("model", lastModel)
    }

    fun update(battery: AapBattery) {
        // A packet can omit a component; keep its last known value instead of blanking it.
        val old = _state.value
        _state.value = if (old == null) battery else battery.copy(
            left = battery.left ?: old.left,
            right = battery.right ?: old.right,
            case = battery.case ?: old.case,
            caseCharging = if (battery.case != null) battery.caseCharging else old.caseCharging,
        )
        battery.case?.let { case ->
            lastCase = case
            lastCaseAt = System.currentTimeMillis()
            prefs?.edit()?.putInt("case", case)?.putLong("caseAt", lastCaseAt)?.apply()
        }
    }

    fun setModel(modelId: Int) {
        modelFromAap = true
        saveModel(modelId)
    }

    private fun saveModel(modelId: Int) {
        if (modelId == lastModel) return
        lastModel = modelId
        prefs?.edit()?.putInt("model", modelId)?.apply()
    }

    fun clear() {
        _state.value = null
        modelFromAap = false
    }

    /** Best case value: live exact > remembered exact (if it still fits the broadcast) > broadcast. */
    private fun bestCase(live: Int?, broadcast: Int?): Int? {
        if (live != null) return live
        val remembered = lastCase?.takeIf { System.currentTimeMillis() - lastCaseAt < MAX_AGE_MS }
            ?: return broadcast
        return if (broadcast == null || kotlin.math.abs(remembered - broadcast) <= TOLERANCE) remembered else broadcast
    }

    /** [base] with exact battery values when available; works even before any broadcast arrives. */
    fun merge(base: AirPodsStatus?): AirPodsStatus? {
        if (base != null && !modelFromAap && AirPodsStatus.isSupported(base.modelId)) saveModel(base.modelId)
        val exact = _state.value
        if (exact == null) {
            return base?.copy(case = bestCase(null, base.case))
        }
        val status = base ?: AirPodsStatus(
            modelId = lastModel,
            left = null, right = null, case = null,
            leftCharging = false, rightCharging = false, caseCharging = false,
            leftInEar = false, rightInEar = false,
            lid = LidState.UNKNOWN,
            rssi = 0,
        )
        return status.copy(
            modelId = if (modelFromAap) lastModel else status.modelId,
            left = exact.left ?: status.left,
            right = exact.right ?: status.right,
            case = bestCase(exact.case, status.case),
            leftCharging = exact.leftCharging,
            rightCharging = exact.rightCharging,
            caseCharging = if (exact.case != null) exact.caseCharging else status.caseCharging,
            exact = true,
        )
    }
}
