package com.podbattery.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import java.lang.reflect.InvocationTargetException

/**
 * Helpers for Apple's private AirPods channel (AAP, classic L2CAP PSM 0x1001). Android has no public
 * API for classic L2CAP, so this uses hidden methods via reflection (needs hidden_api_policy=1).
 */
object AapProbe {
    private const val PSM_AAP = 0x1001

    /** The paired AirPods that are connected right now, if any. */
    @SuppressLint("MissingPermission")
    fun connectedAirPods(context: Context): BluetoothDevice? {
        val canConnect = ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED
        if (!canConnect) return null
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return null
        return adapter.bondedDevices
            .filter { it.name?.contains("AirPods", ignoreCase = true) == true }
            .firstOrNull { isConnected(it) }
    }

    /** BluetoothDevice.isConnected() is hidden; it reports the classic (ACL) link. */
    private fun isConnected(device: BluetoothDevice): Boolean = runCatching {
        device.javaClass.getMethod("isConnected").invoke(device) as Boolean
    }.getOrDefault(false)

    fun createSocket(device: BluetoothDevice): BluetoothSocket {
        val errors = mutableListOf<String>()
        for (name in listOf("createInsecureL2capSocket", "createL2capSocket")) {
            try {
                val method = device.javaClass.getMethod(name, Int::class.javaPrimitiveType)
                return method.invoke(device, PSM_AAP) as BluetoothSocket
            } catch (e: Throwable) {
                errors += "$name -> ${describe(e)}"
            }
        }
        throw IllegalStateException(errors.joinToString("; "))
    }

    private fun describe(e: Throwable): String {
        val cause = if (e is InvocationTargetException) e.targetException ?: e else e
        return "${cause.javaClass.simpleName}: ${cause.message}"
    }
}
