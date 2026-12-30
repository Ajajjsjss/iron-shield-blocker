package com.ironshield.blocker.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import com.ironshield.blocker.MainActivity
import com.ironshield.blocker.R
import com.ironshield.blocker.blocker.BlocklistEngine
import com.ironshield.blocker.data.ShieldPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/**
 * Lightweight, zero-overhead Local DNS-only VPN Service.
 * Routes ONLY virtual DNS IPs (IPv4 10.215.173.2 & IPv6 fd00:215:173::2) through the TUN
 * so normal browsing/video speed is unaffected while EVERY DNS request system-wide is filtered
 * against IronShield's local 18+ blocklist + Upstream Adult-Blocking DNS (1.1.1.3 / CleanBrowsing / AdGuard).
 */
class ShieldVpnService : VpnService() {

    companion object {
        private const val TAG = "ShieldVpnService"
        private const val CHANNEL_ID = "ironshield_vpn_channel"
        private const val NOTIFICATION_ID = 1001

        private const val VIRTUAL_IPV4_CLIENT = "10.215.173.1"
        private const val VIRTUAL_IPV4_DNS = "10.215.173.2"
        private const val VIRTUAL_IPV6_CLIENT = "fd00:215:173::1"
        private const val VIRTUAL_IPV6_DNS = "fd00:215:173::2"

        const val ACTION_START = "com.ironshield.blocker.VPN_START"
        const val ACTION_STOP = "com.ironshield.blocker.VPN_STOP"

        fun start(context: Context) {
            val intent = Intent(context, ShieldVpnService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, ShieldVpnService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private lateinit var prefs: ShieldPreferences
    private var vpnInterface: ParcelFileDescriptor? = null
    private var serviceScope: CoroutineScope? = null
    private val writeLock = Any()
    private var cleanStopRequested: Boolean = false

    override fun onCreate() {
        super.onCreate()
        prefs = ShieldPreferences.getInstance(this)
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                if (!prefs.isProtectionActive() || prefs.isTemporarilyUnlocked() || !prefs.areBackgroundServicesEnabled()) {
                    cleanStopRequested = true
                    teardownVpn()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return START_NOT_STICKY
                }
            }
            else -> {
                cleanStopRequested = false
                startForeground(NOTIFICATION_ID, buildNotification())
                if (prefs.isProtectionActive() &&
                    prefs.areBackgroundServicesEnabled() &&
                    prefs.state.value.isVpnFilterEnabled
                ) {
                    establishVpnIfNeeded()
                } else {
                    cleanStopRequested = true
                    teardownVpn()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return START_NOT_STICKY
                }
            }
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (prefs.isProtectionActive() &&
            prefs.areBackgroundServicesEnabled() &&
            prefs.state.value.isVpnFilterEnabled &&
            !prefs.isTemporarilyUnlocked() &&
            prepare(this) == null
        ) {
            try {
                start(applicationContext)
            } catch (_: Exception) {
            }
        }
    }

    override fun onRevoke() {
        Log.w(TAG, "VPN permission revoked by system/user")
        teardownVpn()
        super.onRevoke()
    }

    override fun onDestroy() {
        teardownVpn()
        if (!cleanStopRequested &&
            prefs.isProtectionActive() &&
            prefs.areBackgroundServicesEnabled() &&
            prefs.state.value.isVpnFilterEnabled &&
            !prefs.isTemporarilyUnlocked() &&
            prepare(this) == null
        ) {
            try {
                start(applicationContext)
            } catch (_: Exception) {
            }
        }
        super.onDestroy()
    }

    private fun establishVpnIfNeeded() {
        if (vpnInterface != null) return

        try {
            val builder = Builder()
                .setSession("Iron Shield 18+ DNS-Filter")
                .setMtu(1500)
                .addAddress(VIRTUAL_IPV4_CLIENT, 32)
                .addDnsServer(VIRTUAL_IPV4_DNS)
                .addRoute(VIRTUAL_IPV4_DNS, 32)
                .addAddress(VIRTUAL_IPV6_CLIENT, 128)
                .addDnsServer(VIRTUAL_IPV6_DNS)
                .addRoute(VIRTUAL_IPV6_DNS, 128)

            // Exclude ourselves so our protected upstream sockets never loop
            try {
                builder.addDisallowedApplication(packageName)
            } catch (e: Exception) {
                Log.w(TAG, "Could not disallow own package: ${e.message}")
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setMetered(false)
            }

            val tun = builder.establish()
            if (tun == null) {
                Log.e(TAG, "VpnService.Builder.establish() returned null (permission missing)")
                prefs.setVpnRunning(false)
                stopSelf()
                return
            }

            vpnInterface = tun
            prefs.setVpnRunning(true)

            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            serviceScope = scope
            scope.launch {
                runTunLoop(tun, scope)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to establish VPN", e)
            teardownVpn()
        }
    }

    private fun runTunLoop(tun: ParcelFileDescriptor, scope: CoroutineScope) {
        val input = FileInputStream(tun.fileDescriptor)
        val output = FileOutputStream(tun.fileDescriptor)
        val packetBuf = ByteArray(32767)

        while (scope.isActive && vpnInterface != null) {
            val len = try {
                input.read(packetBuf)
            } catch (e: Exception) {
                if (scope.isActive) Log.w(TAG, "TUN read ended: ${e.message}")
                break
            }
            if (len <= 0) continue

            val rawCopy = packetBuf.copyOf(len)
            val parsed = DnsPacketProcessor.parsePacket(rawCopy, len) ?: continue

            scope.launch {
                handleDnsRequest(parsed, output)
            }
        }
    }

    private fun handleDnsRequest(request: ParsedDnsRequest, tunOut: FileOutputStream) {
        val currentState = prefs.state.value
        val filterActive = currentState.isProtectionActive &&
            currentState.isVpnFilterEnabled &&
            !currentState.isTemporarilyUnlocked

        if (filterActive) {
            val blockResult = BlocklistEngine.shouldBlockDomain(
                rawDomain = request.domainName,
                customDomains = currentState.customDomains,
                customKeywords = currentState.customKeywords
            )
            if (blockResult.blocked) {
                Log.i(TAG, "DNS BLOCKED: ${request.domainName} (${blockResult.reason})")
                prefs.recordBlockedAttempt(request.domainName)
                val nxPayload = DnsPacketProcessor.buildNxDomainDnsPayload(request.dnsPayload)
                val responsePacket = DnsPacketProcessor.buildResponsePacket(request, nxPayload)
                writePacketToTun(tunOut, responsePacket)
                return
            }
        }

        if (BlocklistEngine.isAllowedDomain(request.domainName)) {
            val allowedResponse = forwardDnsQuery(request.dnsPayload, "1.1.1.1")
                ?: forwardDnsQuery(request.dnsPayload, "1.0.0.1")
            if (allowedResponse != null) {
                val responsePacket = DnsPacketProcessor.buildResponsePacket(request, allowedResponse)
                writePacketToTun(tunOut, responsePacket)
            }
            return
        }

        // Forward to Adult-Blocking Upstream DNS (e.g. Cloudflare Family 1.1.1.3)
        val provider = currentState.upstreamDns
        val upstreamResponse = forwardDnsQuery(request.dnsPayload, provider.primaryIp)
            ?: forwardDnsQuery(request.dnsPayload, provider.secondaryIp)
            ?: forwardDnsQuery(request.dnsPayload, "1.1.1.3")

        if (upstreamResponse != null) {
            val responsePacket = DnsPacketProcessor.buildResponsePacket(request, upstreamResponse)
            writePacketToTun(tunOut, responsePacket)
        }
    }

    private fun forwardDnsQuery(dnsPayload: ByteArray, upstreamIp: String): ByteArray? {
        var socket: DatagramSocket? = null
        return try {
            socket = DatagramSocket()
            if (!protect(socket)) {
                Log.w(TAG, "Failed to protect upstream UDP socket")
                return null
            }
            socket.soTimeout = 2500
            val address = InetAddress.getByName(upstreamIp)
            val sendPacket = DatagramPacket(dnsPayload, dnsPayload.size, address, 53)
            socket.send(sendPacket)

            val recvBuf = ByteArray(4096)
            val recvPacket = DatagramPacket(recvBuf, recvBuf.size)
            socket.receive(recvPacket)
            recvBuf.copyOf(recvPacket.length)
        } catch (e: Exception) {
            Log.d(TAG, "Upstream DNS $upstreamIp failed: ${e.message}")
            null
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun writePacketToTun(tunOut: FileOutputStream, packet: ByteArray) {
        if (packet.isEmpty()) return
        synchronized(writeLock) {
            try {
                tunOut.write(packet)
            } catch (e: Exception) {
                Log.d(TAG, "TUN write error: ${e.message}")
            }
        }
    }

    private fun teardownVpn() {
        serviceScope?.cancel()
        serviceScope = null
        try {
            vpnInterface?.close()
        } catch (_: Exception) {
        }
        vpnInterface = null
        prefs.setVpnRunning(false)
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "IronShield 18+ DNS-Schutz",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Aktiver systemweiter 18+-DNS-Filter"
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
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
            .setContentTitle("IronShield 18+ Schutz aktiv")
            .setContentText("Systemweiter 18+-DNS-Filter & App-Sperre laufen")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openIntent)
            .build()
    }
}
