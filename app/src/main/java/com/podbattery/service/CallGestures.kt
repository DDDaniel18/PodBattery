package com.podbattery.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.telecom.TelecomManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.podbattery.ble.HeadGesturePrefs
import com.podbattery.ble.HeadGestures
import com.podbattery.ble.HeadSample
import com.podbattery.ble.HeadTracking
import com.podbattery.ble.NoiseControl

/**
 * Answer a ringing call by nodding, decline it by shaking your head, like an iPhone. Head tracking
 * runs only while a call rings. Needs READ_PHONE_STATE (ringing) and ANSWER_PHONE_CALLS.
 */
class CallGestures(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val telephony = context.getSystemService(TelephonyManager::class.java)
    private val detector = HeadGestures()
    @Volatile private var tracking = false
    private var registered = false

    private val listener = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
        override fun onCallStateChanged(state: Int) {
            if (state == TelephonyManager.CALL_STATE_RINGING) start() else stop()
        }
    }

    private val timeout = Runnable { stop() }

    fun register() {
        if (registered || !hasPermissions(context)) return
        telephony.registerTelephonyCallback(context.mainExecutor, listener)
        registered = true
    }

    fun unregister() {
        stop()
        if (registered) telephony.unregisterTelephonyCallback(listener)
        registered = false
    }

    /** From the AAP reader thread. */
    fun onSample(sample: HeadSample) {
        if (!tracking) return
        val gesture = detector.onSample(sample, System.currentTimeMillis()) ?: return
        main.post { onGesture(gesture) }
    }

    private fun start() {
        if (tracking || !HeadGesturePrefs.enabled(context) || !hasPermissions(context)) return
        if (!NoiseControl.send(HeadTracking.TAKE_OVER)) return
        tracking = true
        main.postDelayed({ if (tracking) NoiseControl.send(HeadTracking.START) }, TAKE_OVER_DELAY_MS)
        main.postDelayed(timeout, RING_TIMEOUT_MS)
        Log.d(TAG, "Call ringing: head tracking on")
    }

    private fun stop() {
        main.removeCallbacks(timeout)
        if (!tracking) return
        tracking = false
        NoiseControl.send(HeadTracking.STOP)
        Log.d(TAG, "Head tracking off")
    }

    private fun onGesture(gesture: HeadGestures.Gesture) {
        if (!tracking) return
        Log.d(TAG, "Head gesture $gesture")
        val telecom = context.getSystemService(TelecomManager::class.java)
        try {
            when (gesture) {
                HeadGestures.Gesture.NOD -> telecom.acceptRingingCall()
                HeadGestures.Gesture.SHAKE -> telecom.endCall()
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "No permission to handle the call", e)
        }
        stop()
    }

    companion object {
        private const val TAG = "CallGestures"
        private const val TAKE_OVER_DELAY_MS = 500L
        private const val RING_TIMEOUT_MS = 60_000L

        val PERMISSIONS = arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.ANSWER_PHONE_CALLS)

        fun hasPermissions(context: Context) = PERMISSIONS.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }
}
