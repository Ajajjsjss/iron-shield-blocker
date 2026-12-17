package com.ironshield.blocker.admin

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/**
 * Device Administrator receiver that blocks uninstalling IronShield while active.
 */
class ShieldDeviceAdminReceiver : DeviceAdminReceiver() {

    companion object {
        fun getComponentName(context: Context): ComponentName =
            ComponentName(context.applicationContext, ShieldDeviceAdminReceiver::class.java)
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        return "WARNUNG: Iron Shield Deinstallationsschutz ist aktiv! Das Deaktivieren des Geräte-Admins ist blockiert."
    }
}
