package com.ironshield.blocker

import android.app.Application
import com.ironshield.blocker.data.ShieldPreferences
import com.ironshield.blocker.service.BootReceiver

class IronShieldApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ShieldPreferences.getInstance(this)
        BootReceiver.ensureProtectionServicesRunning(this)
    }
}
