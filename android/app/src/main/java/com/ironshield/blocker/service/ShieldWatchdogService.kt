package com.ironshield.blocker.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.ironshield.blocker.MainActivity
import com.ironshield.blocker.R
import com.ironshield.blocker.data.ShieldPreferences
import com.ironshield.blocker.vpn.ShieldVpnService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Lightweight persistent watchdog foreground service that ensures the local DNS VPN stays
 * running whenever protection is armed and re-engages it if killed by OS memory pressure.
 */
class ShieldWatchdogService : Service() {

    companion object {
        private const val CHANNEL_ID = "ironshield_watchdog_channel"
        private const val NOTIFICATION_ID = 1002
        const val ACTION_START = "com.ironshield.blocker.WATCHDOG_START"
        const val ACTION_STOP = "com.ironshield.blocker.WATCHDOG_STOP"

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            val intent = Intent(context, ShieldWatchdogService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, ShieldWatchdogService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private lateinit var prefs: ShieldPreferences
    private var scope: CoroutineScope? = null
    private var cleanStopRequested: Boolean = false

    override fun onCreate() {
        super.onCreate()
        prefs = ShieldPreferences.getInstance(this)
        isRunning = true
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            if (!prefs.isProtectionActive() || prefs.isTemporarilyUnlocked() || !prefs.areBackgroundServicesEnabled()) {
                cleanStopRequested = true
                scope?.cancel()
                scope = null
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        if (!prefs.areBackgroundServicesEnabled()) {
            cleanStopRequested = true
            scope?.cancel()
            scope = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        cleanStopRequested = false
        isRunning = true
        startForeground(NOTIFICATION_ID, buildNotification())
        startWatchLoop()
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (prefs.isProtectionActive() &&
            !prefs.isTemporarilyUnlocked() &&
            prefs.areBackgroundServicesEnabled()
        ) {
            try {
                start(applicationContext)
            } catch (_: Exception) {
            }
        }
    }

    private fun startWatchLoop() {
        if (scope != null) return
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope = newScope
        newScope.launch {
            while (isActive) {
                val state = prefs.refreshState()
                if (!state.isProtectionActive || !state.areBackgroundServicesEnabled) {
                    cleanStopRequested = true
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    break
                }
                if (state.isVpnFilterEnabled &&
                    !state.isVpnRunning &&
                    VpnService.prepare(this@ShieldWatchdogService) == null
                ) {
                    ShieldVpnService.start(this@ShieldWatchdogService)
                }
                delay(5_000L)
            }
        }
    }

    override fun onDestroy() {
        isRunning = false
        scope?.cancel()
        scope = null
        if (!cleanStopRequested &&
            prefs.isProtectionActive() &&
            !prefs.isTemporarilyUnlocked() &&
            prefs.areBackgroundServicesEnabled()
        ) {
            try {
                start(applicationContext)
            } catch (_: Exception) {
            }
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Iron Shield Dauerschutz",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "Hält den Schutz auch im Hintergrund und nach Neustarts aktiv"
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_shield_notification)
            .setContentTitle("IronShield Dauerschutz aktiv")
            .setContentText("App-Blocker & Manipulationsschutz laufen im Hintergrund")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(openIntent)
            .build()
    }
}
