package com.ironshield.blocker

import android.app.Application
import com.ironshield.blocker.data.ShieldPreferences

class IronShieldApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ShieldPreferences.getInstance(this)
    }
}
