package com.podbattery.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.reflect.InvocationTargetException

/**
 * Experiment: can this phone open Apple's private AirPods channel (AAP, classic L2CAP PSM 0x1001)
 * without root? Only opens and closes the connection: sends nothing to the AirPods.
 * Android has no public API for classic L2CAP, so this uses hidden methods via reflection.
 */
object AapProbe {
    private const val TAG = "AapProbe"
    private const val PSM_AAP = 0x1001
    private const val TIMEOUT_MS = 10_000L

    @SuppressLint("MissingPermission") // checked below
    suspend fun run(context: Context): String = withContext(Dispatchers.IO) {
        val result = probe(context)
        Log.i(TAG, result)
        result
    }

    @SuppressLint("MissingPermission")
    private suspend fun probe(context: Context): String {
        val canConnect = ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED
        if (!canConnect) return "FAILED: Bluetooth connect permission missing"

        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            ?: return "FAILED: no Bluetooth adapter"
        // Several AirPods can be paired (old or other people's): use the connected one.
        val airPods = adapter.bondedDevices.filter { it.name?.contains("AirPods", ignoreCase = true) == true }
        if (airPods.isEmpty()) return "FAILED: no paired AirPods found"
        val device = airPods.firstOrNull { isConnected(it) }
            ?: return "FAILED: none of your ${airPods.size} paired AirPods is connected. Put them in your ears first."

        val socket = try {
            createSocket(device)
        } catch (e: Throwable) {
            return "BLOCKED: can't create socket. ${e.message}"
        }

        return try {
            coroutineScope {
                // connect() blocks and can't be cancelled; closing the socket aborts it.
                val timeout = launch {
                    delay(TIMEOUT_MS)
                    runCatching { socket.close() }
                }
                try {
                    socket.connect()
                    "SUCCESS: AAP channel opened to ${device.name}"
                } finally {
                    timeout.cancel()
                }
            }
        } catch (e: Throwable) {
            "FAILED to connect: ${describe(e)}"
        } finally {
            runCatching { socket.close() }
        }
    }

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
