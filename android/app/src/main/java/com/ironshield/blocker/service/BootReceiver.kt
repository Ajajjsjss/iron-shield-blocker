package com.ironshield.blocker.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.util.Log
import com.ironshield.blocker.data.ShieldPreferences
import com.ironshield.blocker.vpn.ShieldVpnService

/**
 * Restores IronShield Watchdog & Local DNS VPN automatically after device reboot or app update.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        Log.i("IronShieldBoot", "Received boot/update action: $action")

        val prefs = ShieldPreferences.getInstance(context)
        val state = prefs.refreshState()
        if (!state.isProtectionActive) return

        // Start persistent watchdog foreground service
        ShieldWatchdogService.start(context)

        // Start Local DNS VPN if enabled and VPN consent was previously granted
        if (state.isVpnFilterEnabled && VpnService.prepare(context) == null) {
            ShieldVpnService.start(context)
        }
    }
}
