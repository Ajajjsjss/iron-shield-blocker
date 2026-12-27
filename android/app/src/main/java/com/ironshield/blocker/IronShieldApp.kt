package com.ironshield.blocker

import android.app.Application
import com.ironshield.blocker.data.ShieldPreferences
import com.ironshield.blocker.service.BootReceiver

class IronShieldApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val prefs = ShieldPreferences.getInstance(this)
        if (prefs.checkAndResetIfUpdated(this)) {
            BootReceiver.resetProtectionAfterUpdate(this)
        }
    }
}
