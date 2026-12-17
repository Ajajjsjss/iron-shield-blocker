package com.ironshield.blocker.util

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils
import com.ironshield.blocker.accessibility.ShieldAccessibilityService
import com.ironshield.blocker.admin.ShieldDeviceAdminReceiver

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val icon: Drawable?,
    val category: AppCategory
)

enum class AppCategory(val displayName: String) {
    ALL("Alle"),
    BROWSER("Browser"),
    SOCIAL("Social Media"),
    OTHER("Sonstige")
}

data class PermissionStatus(
    val accessibilityEnabled: Boolean,
    val vpnPrepared: Boolean,
    val deviceAdminEnabled: Boolean,
    val batteryOptimizationIgnored: Boolean,
    val overlayAllowed: Boolean
) {
    val coreReady: Boolean
        get() = accessibilityEnabled && vpnPrepared

    val allReady: Boolean
        get() = accessibilityEnabled && vpnPrepared && deviceAdminEnabled && batteryOptimizationIgnored
}

object SystemGuardUtils {

    private val SOCIAL_HINTS = setOf(
        "instagram", "tiktok", "musically", "snapchat", "twitter", "reddit",
        "telegram", "discord", "facebook", "threads", "tinder", "bumble",
        "hinge", "badoo", "lovoo", "grindr", "twitch", "youtube", "pinterest",
        "tumblr", "vkontakte", "kick"
    )

    private val BROWSER_HINTS = setOf(
        "chrome", "firefox", "sbrowser", "brave", "opera", "emmx", "duckduckgo",
        "vivaldi", "kiwibrowser", "yandex.browser", "ecosia", "torbrowser",
        "via.gp", "ucmobile", "browser"
    )

    fun checkPermissions(context: Context): PermissionStatus {
        return PermissionStatus(
            accessibilityEnabled = isAccessibilityServiceEnabled(context),
            vpnPrepared = VpnService.prepare(context) == null,
            deviceAdminEnabled = isDeviceAdminActive(context),
            batteryOptimizationIgnored = isIgnoringBatteryOptimizations(context),
            overlayAllowed = Settings.canDrawOverlays(context)
        )
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        if (ShieldAccessibilityService.isRunning) return true
        val expected = "${context.packageName}/${ShieldAccessibilityService::class.java.name}"
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val component = splitter.next()
            if (component.equals(expected, ignoreCase = true) ||
                component.contains(ShieldAccessibilityService::class.java.simpleName)
            ) {
                return true
            }
        }
        return false
    }

    fun isDeviceAdminActive(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return false
        return dpm.isAdminActive(ShieldDeviceAdminReceiver.getComponentName(context))
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun openAccessibilitySettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun buildDeviceAdminIntent(context: Context): Intent {
        return Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(
                DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                ShieldDeviceAdminReceiver.getComponentName(context)
            )
            putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Aktiviert den Deinstallationsschutz von Iron Shield, damit die App im Schwächemoment nicht einfach entfernt werden kann."
            )
        }
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            context.startActivity(
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun openVpnSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            Intent(Settings.ACTION_VPN_SETTINGS)
        } else {
            Intent(Settings.ACTION_WIRELESS_SETTINGS)
        }
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun loadLaunchableApps(context: Context): List<InstalledAppInfo> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveList = pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
        val seen = HashSet<String>()
        val apps = mutableListOf<InstalledAppInfo>()

        for (ri in resolveList) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (pkg == context.packageName || !seen.add(pkg)) continue
            if (pkg == "com.android.settings") continue // Handled separately by Tamper Guard

            val label = ri.loadLabel(pm)?.toString()?.trim().takeUnless { it.isNullOrEmpty() } ?: pkg
            val icon = try {
                ri.loadIcon(pm)
            } catch (_: Exception) {
                null
            }
            val lowerPkg = pkg.lowercase()
            val cat = when {
                BROWSER_HINTS.any { lowerPkg.contains(it) } -> AppCategory.BROWSER
                SOCIAL_HINTS.any { lowerPkg.contains(it) } -> AppCategory.SOCIAL
                else -> AppCategory.OTHER
            }
            apps.add(InstalledAppInfo(pkg, label, icon, cat))
        }

        return apps.sortedBy { it.label.lowercase() }
    }

    fun formatDurationHuman(ms: Long): String {
        if (ms <= 0L) return "00:00"
        val totalSeconds = (ms + 999L) / 1000L
        val days = totalSeconds / 86_400L
        val hours = (totalSeconds % 86_400L) / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        return when {
            days > 0 -> "${days}T ${hours}Std ${minutes}Min"
            hours > 0 -> String.format("%d:%02d:%02d", hours, minutes, seconds)
            else -> String.format("%02d:%02d", minutes, seconds)
        }
    }
}
