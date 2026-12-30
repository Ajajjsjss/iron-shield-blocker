package com.ironshield.blocker.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.util.Log
import com.ironshield.blocker.data.ShieldPreferences
import com.ironshield.blocker.vpn.ShieldVpnService

/**
 * Always restores Iron Shield Watchdog & Local DNS VPN automatically after device reboot
 * AND after every app update (MY_PACKAGE_REPLACED). Protection is permanent and never resets.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        Log.i("IronShieldBoot", "Received boot/update action: $action – resuming permanent protection")
        ensureProtectionServicesRunning(context)
    }

    companion object {
        fun ensureProtectionServicesRunning(context: Context) {
            val appCtx = context.applicationContext
            val prefs = ShieldPreferences.getInstance(appCtx)
            val state = prefs.refreshState()
            if (!state.isProtectionActive || !state.areBackgroundServicesEnabled) return

            try {
                if (!ShieldWatchdogService.isRunning) {
                    ShieldWatchdogService.start(appCtx)
                }
            } catch (e: Exception) {
                Log.w("IronShieldBoot", "Watchdog start deferred: ${e.message}")
            }

            try {
                if (state.isVpnFilterEnabled &&
                    !state.isVpnRunning &&
                    VpnService.prepare(appCtx) == null
                ) {
                    ShieldVpnService.start(appCtx)
                }
            } catch (e: Exception) {
                Log.w("IronShieldBoot", "VPN start deferred: ${e.message}")
            }
        }
    }
}
