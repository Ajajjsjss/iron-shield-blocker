package com.ironshield.blocker.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.util.Log
import com.ironshield.blocker.data.ShieldPreferences
import com.ironshield.blocker.vpn.ShieldVpnService

/**
 * Handles device reboot and app update broadcasts:
 * - On app UPDATE (MY_PACKAGE_REPLACED): resets protection to inactive and stops VPN/Watchdog
 *   so the user manually re-activates protection after reviewing the update.
 * - On device REBOOT (BOOT_COMPLETED / QUICKBOOT_POWERON): automatically restores active protection.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        Log.i("IronShieldBoot", "Received boot/update action: $action")

        if (action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            resetProtectionAfterUpdate(context)
            return
        }

        ensureProtectionServicesRunning(context)
    }

    companion object {
        fun resetProtectionAfterUpdate(context: Context) {
            val appCtx = context.applicationContext
            val prefs = ShieldPreferences.getInstance(appCtx)
            prefs.resetProtectionForAppUpdate()

            try {
                ShieldVpnService.stop(appCtx)
            } catch (_: Exception) {
            }
            try {
                ShieldWatchdogService.stop(appCtx)
            } catch (_: Exception) {
            }
            Log.i("IronShieldBoot", "Protection reset after app update – user must re-activate manually.")
        }

        fun ensureProtectionServicesRunning(context: Context) {
            val appCtx = context.applicationContext
            val prefs = ShieldPreferences.getInstance(appCtx)
            val state = prefs.refreshState()
            if (!state.isProtectionActive || state.isTemporarilyUnlocked) return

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
