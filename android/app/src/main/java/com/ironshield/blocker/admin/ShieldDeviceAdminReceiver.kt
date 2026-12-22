package com.ironshield.blocker.admin

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.ironshield.blocker.data.ShieldPreferences
import com.ironshield.blocker.ui.BlockedOverlayActivity

/**
 * Device Administrator receiver that permanently blocks uninstalling Iron Shield
 * and actively kicks the user out + locks the screen if they attempt to disable Device Admin.
 */
class ShieldDeviceAdminReceiver : DeviceAdminReceiver() {

    companion object {
        fun getComponentName(context: Context): ComponentName =
            ComponentName(context.applicationContext, ShieldDeviceAdminReceiver::class.java)
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        try {
            ShieldPreferences.getInstance(context)
                .recordBlockedAttempt("Device-Admin-Deaktivierung blockiert")
        } catch (_: Exception) {
        }

        // Immediately jump back to Home screen & show blocking overlay over the disable prompt
        try {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(homeIntent)

            val blockIntent = Intent(context, BlockedOverlayActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                putExtra(BlockedOverlayActivity.EXTRA_TITLE, "Admin-Modus gesperrt")
                putExtra(
                    BlockedOverlayActivity.EXTRA_SUBTITLE,
                    "Geräte-Admin kann nicht ausgeschaltet werden."
                )
                putExtra(
                    BlockedOverlayActivity.EXTRA_DETAIL,
                    "Iron Shield schützt sich dauerhaft gegen Deaktivierung und Deinstallation."
                )
            }
            context.startActivity(blockIntent)
        } catch (_: Exception) {
        }

        // Immediately lock screen so the "Deaktivieren" confirmation cannot be tapped
        try {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            val admin = getComponentName(context)
            if (dpm != null && dpm.isAdminActive(admin)) {
                dpm.lockNow()
            }
        } catch (_: Exception) {
        }

        return "GESPERRT: Iron Shield Geräte-Admin kann nicht deaktiviert werden!"
    }
}
