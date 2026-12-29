package com.ironshield.blocker.data

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class UpstreamDnsProvider(
    val id: String,
    val displayName: String,
    val primaryIp: String,
    val secondaryIp: String,
    val description: String
) {
    CLOUDFLARE_FAMILY(
        id = "cloudflare_family",
        displayName = "Cloudflare Family (1.1.1.3 – YT-Kommentare frei)",
        primaryIp = "1.1.1.3",
        secondaryIp = "1.0.0.3",
        description = "Empfohlen: ultraschnell, blockiert 18+-Seiten & lässt YouTube-Kommentare frei"
    ),
    CLEANBROWSING_ADULT(
        id = "cleanbrowsing_adult",
        displayName = "CleanBrowsing Adult (sperrt YT-Kommentare!)",
        primaryIp = "185.228.168.168",
        secondaryIp = "185.228.169.168",
        description = "Strenger 18+- & SafeSearch-Filter (erzwingt YouTube Eingeschränkten Modus)"
    ),
    ADGUARD_FAMILY(
        id = "adguard_family",
        displayName = "AdGuard Family (sperrt YT-Kommentare!)",
        primaryIp = "94.140.14.15",
        secondaryIp = "94.140.15.16",
        description = "Blockiert 18+, Werbung & Tracker (erzwingt YouTube Eingeschränkten Modus)"
    );

    companion object {
        fun fromId(id: String?): UpstreamDnsProvider =
            entries.firstOrNull { it.id == id } ?: CLOUDFLARE_FAMILY
    }
}

data class ShieldState(
    val isProtectionActive: Boolean = false,
    val holdDurationSeconds: Int = ShieldPreferences.MIN_HOLD_SECONDS,
    val hardcoreLockUntilWallMs: Long = 0L,
    val hardcoreRemainingMs: Long = 0L,
    val isVpnFilterEnabled: Boolean = true,
    val isBrowserFilterEnabled: Boolean = true,
    val isTamperProtectionEnabled: Boolean = true,
    val isBlockIncognitoEnabled: Boolean = false,
    val upstreamDns: UpstreamDnsProvider = UpstreamDnsProvider.CLOUDFLARE_FAMILY,
    val blockedPackages: Set<String> = emptySet(),
    val customDomains: Set<String> = emptySet(),
    val customKeywords: Set<String> = emptySet(),
    val blockedAttemptsTotal: Long = 0L,
    val lastBlockedItem: String = "",
    val protectionStartedAtMs: Long = 0L,
    val temporaryUnlockRemainingMs: Long = 0L,
    val isVpnRunning: Boolean = false,
    val appPassRemainingMs: Map<String, Long> = emptyMap(),
    val appCooldownRemainingMs: Map<String, Long> = emptyMap()
) {
    val isTemporarilyUnlocked: Boolean
        get() = temporaryUnlockRemainingMs > 0L

    val isHardcoreTimedLockActive: Boolean
        get() = isProtectionActive && hardcoreRemainingMs > 0L

    val isLockedForModifications: Boolean
        get() = isProtectionActive && !isTemporarilyUnlocked
}

class ShieldPreferences(context: Context) {

    companion object {
        const val MIN_HOLD_SECONDS = 300 // Hard minimum: 5 minutes
        const val MAX_HOLD_SECONDS = 1800 // Up to 30 minutes in Hardcore mode
        const val UNLOCK_WINDOW_MS = 180_000L // 3-minute admin window after 5-min hold
        const val APP_PASS_DURATION_MS = 180_000L // 3-minute temporary pass per blocked app
        const val APP_PASS_COOLDOWN_MS = 60_000L // 1-minute cooldown after each 3-min pass

        private const val PREFS_NAME = "ironshield_prefs_v1"
        private const val KEY_PROTECTION_ACTIVE = "protection_active"
        private const val KEY_HOLD_DURATION_SEC = "hold_duration_sec"
        private const val KEY_HARDCORE_UNTIL_WALL = "hardcore_until_wall_ms"
        private const val KEY_HARDCORE_REMAINING_ANCHOR = "hardcore_remaining_anchor_ms"
        private const val KEY_HARDCORE_ELAPSED_ANCHOR = "hardcore_elapsed_anchor_ms"
        private const val KEY_VPN_FILTER = "vpn_filter_enabled"
        private const val KEY_BROWSER_FILTER = "browser_filter_enabled"
        private const val KEY_TAMPER_PROTECTION = "tamper_protection_enabled"
        private const val KEY_BLOCK_INCOGNITO = "block_incognito_enabled"
        private const val KEY_UPSTREAM_DNS = "upstream_dns"
        private const val KEY_BLOCKED_PACKAGES = "blocked_packages"
        private const val KEY_CUSTOM_DOMAINS = "custom_domains"
        private const val KEY_CUSTOM_KEYWORDS = "custom_keywords"
        private const val KEY_BLOCKED_TOTAL = "blocked_total"
        private const val KEY_LAST_BLOCKED = "last_blocked"
        private const val KEY_PROTECTION_STARTED_AT = "protection_started_at"
        private const val KEY_APP_PASS_PREFIX = "app_pass_until_wall_"
        private const val KEY_APP_COOLDOWN_PREFIX = "app_cooldown_until_wall_"

        @Volatile
        private var instance: ShieldPreferences? = null

        @Volatile
        private var temporaryUnlockUntilElapsedMs: Long = 0L

        private val appPassUntilElapsedMap = java.util.concurrent.ConcurrentHashMap<String, Long>()
        private val appCooldownUntilElapsedMap = java.util.concurrent.ConcurrentHashMap<String, Long>()

        @Volatile
        private var vpnRunningFlag: Boolean = false

        fun getInstance(context: Context): ShieldPreferences {
            return instance ?: synchronized(this) {
                instance ?: ShieldPreferences(context.applicationContext).also { instance = it }
            }
        }
    }

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(readState())
    val state: StateFlow<ShieldState> = _state.asStateFlow()

    fun refreshState(): ShieldState {
        val current = readState()
        _state.value = current
        return current
    }

    fun setVpnRunning(running: Boolean) {
        vpnRunningFlag = running
        refreshState()
    }

    fun isProtectionActive(): Boolean = true

    fun isTemporarilyUnlocked(): Boolean = false

    fun getTemporaryUnlockRemainingMs(): Long = 0L

    /**
     * Computes remaining Hardcore Timed Lockout duration using BOTH wall clock and monotonic
     * elapsedRealtime so advancing the system clock in Android Settings cannot shorten the lock.
     */
    fun getHardcoreRemainingMs(): Long {
        val untilWall = prefs.getLong(KEY_HARDCORE_UNTIL_WALL, 0L)
        if (untilWall <= 0L) return 0L

        val nowWall = System.currentTimeMillis()
        val wallRemaining = (untilWall - nowWall).coerceAtLeast(0L)

        val anchorRemaining = prefs.getLong(KEY_HARDCORE_REMAINING_ANCHOR, 0L)
        val anchorElapsed = prefs.getLong(KEY_HARDCORE_ELAPSED_ANCHOR, 0L)
        val nowElapsed = SystemClock.elapsedRealtime()

        val monotonicRemaining = if (anchorRemaining > 0L && nowElapsed >= anchorElapsed) {
            (anchorRemaining - (nowElapsed - anchorElapsed)).coerceAtLeast(0L)
        } else {
            // Device rebooted: anchorElapsed reset, re-anchor to wall clock
            if (wallRemaining > 0L) {
                prefs.edit()
                    .putLong(KEY_HARDCORE_REMAINING_ANCHOR, wallRemaining)
                    .putLong(KEY_HARDCORE_ELAPSED_ANCHOR, nowElapsed)
                    .apply()
            }
            wallRemaining
        }

        // Take the MAX of both: advancing the phone clock drops wallRemaining,
        // but monotonicRemaining still protects the true remaining time!
        val effectiveRemaining = maxOf(wallRemaining, monotonicRemaining)
        if (effectiveRemaining <= 0L) {
            clearHardcoreLockInternal()
            return 0L
        }
        return effectiveRemaining
    }

    private fun clearHardcoreLockInternal() {
        prefs.edit()
            .putLong(KEY_HARDCORE_UNTIL_WALL, 0L)
            .putLong(KEY_HARDCORE_REMAINING_ANCHOR, 0L)
            .putLong(KEY_HARDCORE_ELAPSED_ANCHOR, 0L)
            .apply()
    }

    fun activateProtection() {
        temporaryUnlockUntilElapsedMs = 0L
        val started = prefs.getLong(KEY_PROTECTION_STARTED_AT, 0L)
        prefs.edit()
            .putBoolean(KEY_PROTECTION_ACTIVE, true)
            .apply {
                if (started <= 0L) {
                    putLong(KEY_PROTECTION_STARTED_AT, System.currentTimeMillis())
                }
            }
            .apply()
        refreshState()
    }

    /**
     * Protection is permanently locked once enabled – no timer, no unlock window, no update reset.
     */
    fun grantTemporaryUnlockWindow(): Boolean = false

    fun relockImmediately() {
        temporaryUnlockUntilElapsedMs = 0L
        refreshState()
    }

    /**
     * Protection can never be deactivated once active.
     */
    fun deactivateProtection(): Boolean = false

    fun startHardcoreTimedLock(durationMs: Long) {
        val safeDuration = durationMs.coerceAtLeast(60_000L)
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val currentRemaining = getHardcoreRemainingMs()
        // Allow extending an existing lock, never shortening it
        val targetDuration = maxOf(safeDuration, currentRemaining)
        temporaryUnlockUntilElapsedMs = 0L
        prefs.edit()
            .putBoolean(KEY_PROTECTION_ACTIVE, true)
            .putLong(KEY_HARDCORE_UNTIL_WALL, nowWall + targetDuration)
            .putLong(KEY_HARDCORE_REMAINING_ANCHOR, targetDuration)
            .putLong(KEY_HARDCORE_ELAPSED_ANCHOR, nowElapsed)
            .apply {
                if (prefs.getLong(KEY_PROTECTION_STARTED_AT, 0L) <= 0L) {
                    putLong(KEY_PROTECTION_STARTED_AT, nowWall)
                }
            }
            .apply()
        refreshState()
    }

    fun setHoldDurationSeconds(seconds: Int): Boolean {
        val clamped = seconds.coerceIn(MIN_HOLD_SECONDS, MAX_HOLD_SECONDS)
        val current = getHoldDurationSeconds()
        // While locked, user can only INCREASE hold time, never decrease it
        if (isProtectionActive() && !isTemporarilyUnlocked() && clamped < current) {
            return false
        }
        prefs.edit().putInt(KEY_HOLD_DURATION_SEC, clamped).apply()
        refreshState()
        return true
    }

    fun getHoldDurationSeconds(): Int =
        prefs.getInt(KEY_HOLD_DURATION_SEC, MIN_HOLD_SECONDS)
            .coerceIn(MIN_HOLD_SECONDS, MAX_HOLD_SECONDS)

    fun setVpnFilterEnabled(enabled: Boolean): Boolean {
        if (!enabled && isProtectionActive() && !isTemporarilyUnlocked()) return false
        prefs.edit().putBoolean(KEY_VPN_FILTER, enabled).apply()
        refreshState()
        return true
    }

    fun setBrowserFilterEnabled(enabled: Boolean): Boolean {
        if (!enabled && isProtectionActive() && !isTemporarilyUnlocked()) return false
        prefs.edit().putBoolean(KEY_BROWSER_FILTER, enabled).apply()
        refreshState()
        return true
    }

    fun setTamperProtectionEnabled(enabled: Boolean): Boolean {
        // Permanently enforced: uninstall & Device Admin guard can never be turned off
        if (!enabled) return false
        prefs.edit().putBoolean(KEY_TAMPER_PROTECTION, true).apply()
        refreshState()
        return true
    }

    fun setBlockIncognitoEnabled(enabled: Boolean): Boolean {
        if (!enabled && isProtectionActive() && !isTemporarilyUnlocked()) return false
        prefs.edit().putBoolean(KEY_BLOCK_INCOGNITO, enabled).apply()
        refreshState()
        return true
    }

    fun setUpstreamDns(provider: UpstreamDnsProvider) {
        prefs.edit().putString(KEY_UPSTREAM_DNS, provider.id).apply()
        refreshState()
    }

    fun addBlockedPackage(packageName: String) {
        val updated = getBlockedPackages().toMutableSet()
        updated.add(packageName)
        prefs.edit().putStringSet(KEY_BLOCKED_PACKAGES, updated).apply()
        refreshState()
    }

    fun removeBlockedPackage(packageName: String): Boolean {
        if (isProtectionActive() && !isTemporarilyUnlocked()) return false
        val updated = getBlockedPackages().toMutableSet()
        updated.remove(packageName)
        prefs.edit().putStringSet(KEY_BLOCKED_PACKAGES, updated).apply()
        refreshState()
        return true
    }

    fun getBlockedPackages(): Set<String> =
        prefs.getStringSet(KEY_BLOCKED_PACKAGES, emptySet())?.toSet() ?: emptySet()

    fun addCustomDomain(domain: String) {
        val cleaned = domain.trim().lowercase()
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .substringBefore("/")
            .trim()
        if (cleaned.isEmpty() || !cleaned.contains(".")) return
        val updated = getCustomDomains().toMutableSet()
        updated.add(cleaned)
        prefs.edit().putStringSet(KEY_CUSTOM_DOMAINS, updated).apply()
        refreshState()
    }

    fun removeCustomDomain(domain: String): Boolean {
        if (isProtectionActive() && !isTemporarilyUnlocked()) return false
        val updated = getCustomDomains().toMutableSet()
        updated.remove(domain)
        prefs.edit().putStringSet(KEY_CUSTOM_DOMAINS, updated).apply()
        refreshState()
        return true
    }

    fun getCustomDomains(): Set<String> =
        prefs.getStringSet(KEY_CUSTOM_DOMAINS, emptySet())?.toSet() ?: emptySet()

    fun addCustomKeyword(keyword: String) {
        val cleaned = keyword.trim().lowercase()
        if (cleaned.length < 3) return
        val updated = getCustomKeywords().toMutableSet()
        updated.add(cleaned)
        prefs.edit().putStringSet(KEY_CUSTOM_KEYWORDS, updated).apply()
        refreshState()
    }

    fun removeCustomKeyword(keyword: String): Boolean {
        if (isProtectionActive() && !isTemporarilyUnlocked()) return false
        val updated = getCustomKeywords().toMutableSet()
        updated.remove(keyword)
        prefs.edit().putStringSet(KEY_CUSTOM_KEYWORDS, updated).apply()
        refreshState()
        return true
    }

    fun getCustomKeywords(): Set<String> =
        prefs.getStringSet(KEY_CUSTOM_KEYWORDS, emptySet())?.toSet() ?: emptySet()

    fun recordBlockedAttempt(item: String) {
        val total = prefs.getLong(KEY_BLOCKED_TOTAL, 0L) + 1L
        prefs.edit()
            .putLong(KEY_BLOCKED_TOTAL, total)
            .putString(KEY_LAST_BLOCKED, item.take(80))
            .apply()
        refreshState()
    }

    fun startAppTempPass(packageName: String): Boolean {
        if (packageName !in getBlockedPackages()) return false
        if (getAppPassRemainingMs(packageName) > 0L) return false
        if (getAppCooldownRemainingMs(packageName) > 0L) return false

        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val passUntilWall = nowWall + APP_PASS_DURATION_MS
        val cooldownUntilWall = passUntilWall + APP_PASS_COOLDOWN_MS

        appPassUntilElapsedMap[packageName] = nowElapsed + APP_PASS_DURATION_MS
        appCooldownUntilElapsedMap[packageName] = nowElapsed + APP_PASS_DURATION_MS + APP_PASS_COOLDOWN_MS

        prefs.edit()
            .putLong(KEY_APP_PASS_PREFIX + packageName, passUntilWall)
            .putLong(KEY_APP_COOLDOWN_PREFIX + packageName, cooldownUntilWall)
            .apply()
        refreshState()
        return true
    }

    fun getAppPassRemainingMs(packageName: String): Long {
        val wallUntil = prefs.getLong(KEY_APP_PASS_PREFIX + packageName, 0L)
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()

        val wallRem = (wallUntil - nowWall).coerceAtLeast(0L)
        val elapsedUntil = appPassUntilElapsedMap[packageName] ?: 0L
        val monoRem = if (elapsedUntil > 0L) (elapsedUntil - nowElapsed).coerceAtLeast(0L) else wallRem

        // Take MIN so turning phone clock backward cannot extend a 3-min pass
        return if (elapsedUntil > 0L) minOf(wallRem, monoRem) else wallRem
    }

    fun getAppCooldownRemainingMs(packageName: String): Long {
        if (getAppPassRemainingMs(packageName) > 0L) return 0L
        val wallUntil = prefs.getLong(KEY_APP_COOLDOWN_PREFIX + packageName, 0L)
        if (wallUntil <= 0L) return 0L

        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()

        val wallRem = (wallUntil - nowWall).coerceAtLeast(0L)
        val elapsedUntil = appCooldownUntilElapsedMap[packageName] ?: 0L
        val monoRem = if (elapsedUntil > 0L) (elapsedUntil - nowElapsed).coerceAtLeast(0L) else wallRem

        // Take MAX so advancing phone clock cannot skip the 1-min cooldown
        return if (elapsedUntil > 0L) maxOf(wallRem, monoRem) else wallRem
    }

    fun isAppTemporarilyAllowed(packageName: String): Boolean {
        return getAppPassRemainingMs(packageName) > 0L
    }

    private fun readState(): ShieldState {
        val blocked = getBlockedPackages()
        val passMap = mutableMapOf<String, Long>()
        val cooldownMap = mutableMapOf<String, Long>()
        for (pkg in blocked) {
            val pRem = getAppPassRemainingMs(pkg)
            if (pRem > 0L) {
                passMap[pkg] = pRem
            } else {
                val cRem = getAppCooldownRemainingMs(pkg)
                if (cRem > 0L) cooldownMap[pkg] = cRem
            }
        }

        return ShieldState(
            isProtectionActive = isProtectionActive(),
            holdDurationSeconds = getHoldDurationSeconds(),
            hardcoreLockUntilWallMs = prefs.getLong(KEY_HARDCORE_UNTIL_WALL, 0L),
            hardcoreRemainingMs = getHardcoreRemainingMs(),
            isVpnFilterEnabled = prefs.getBoolean(KEY_VPN_FILTER, true),
            isBrowserFilterEnabled = prefs.getBoolean(KEY_BROWSER_FILTER, true),
            isTamperProtectionEnabled = prefs.getBoolean(KEY_TAMPER_PROTECTION, true),
            isBlockIncognitoEnabled = prefs.getBoolean(KEY_BLOCK_INCOGNITO, false),
            upstreamDns = UpstreamDnsProvider.fromId(prefs.getString(KEY_UPSTREAM_DNS, null)),
            blockedPackages = blocked,
            customDomains = getCustomDomains(),
            customKeywords = getCustomKeywords(),
            blockedAttemptsTotal = prefs.getLong(KEY_BLOCKED_TOTAL, 0L),
            lastBlockedItem = prefs.getString(KEY_LAST_BLOCKED, "") ?: "",
            protectionStartedAtMs = prefs.getLong(KEY_PROTECTION_STARTED_AT, 0L),
            temporaryUnlockRemainingMs = getTemporaryUnlockRemainingMs(),
            isVpnRunning = vpnRunningFlag,
            appPassRemainingMs = passMap,
            appCooldownRemainingMs = cooldownMap
        )
    }
}
