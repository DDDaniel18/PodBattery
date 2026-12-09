package com.podbattery.ble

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
    private val _state = MutableStateFlow<AapBattery?>(null)
    val state: StateFlow<AapBattery?> = _state.asStateFlow()

    fun update(battery: AapBattery) {
        // A packet can omit a component; keep its last known value instead of blanking it.
        val old = _state.value
        _state.value = if (old == null) battery else battery.copy(
            left = battery.left ?: old.left,
            right = battery.right ?: old.right,
            case = battery.case ?: old.case,
        )
    }

    fun clear() {
        _state.value = null
    }

    /** [base] with exact battery values when available; works even before any broadcast arrives. */
    fun merge(base: AirPodsStatus?): AirPodsStatus? {
        val exact = _state.value ?: return base
        val status = base ?: AirPodsStatus(
            modelId = AirPodsStatus.AIRPODS_PRO_3,
            left = null, right = null, case = null,
            leftCharging = false, rightCharging = false, caseCharging = false,
            leftInEar = false, rightInEar = false,
            lid = LidState.UNKNOWN,
            rssi = 0,
        )
        return status.copy(
            left = exact.left ?: status.left,
            right = exact.right ?: status.right,
            case = exact.case ?: status.case,
            leftCharging = exact.leftCharging,
            rightCharging = exact.rightCharging,
            caseCharging = exact.caseCharging,
            exact = true,
        )
    }
}
