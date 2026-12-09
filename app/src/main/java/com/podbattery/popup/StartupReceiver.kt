package com.podbattery.popup

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Re-arms the background scan after a reboot or an app update (both cancel it). */
class StartupReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> BackgroundScan.arm(context)
        }
    }
}
