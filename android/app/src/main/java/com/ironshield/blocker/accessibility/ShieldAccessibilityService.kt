package com.ironshield.blocker.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.ironshield.blocker.blocker.BlocklistEngine
import com.ironshield.blocker.data.ShieldPreferences
import com.ironshield.blocker.service.ShieldWatchdogService
import com.ironshield.blocker.ui.BlockedOverlayActivity
import com.ironshield.blocker.vpn.ShieldVpnService
import android.net.VpnService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Core Accessibility Service handling:
 * 1. Extra App Blocker (blocks user-selected apps instantly)
 * 2. Browser URL, Search Query, Keyword & Optional Incognito Blocker
 * 3. Anti-Tamper & Uninstall Guard (blocks Force Stop, Uninstall, Clear Data,
 *    Accessibility/Device Admin/VPN tampering, Date/Time cheating in Hardcore Mode,
 *    AND Recents -> "Aktive Apps" / FGS Task Manager stop dialog)
 * 4. Unkillable Service Guardian (immediately restarts VPN & Watchdog if stopped)
 */
class ShieldAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "ShieldAccessibility"
        private const val BLOCK_COOLDOWN_MS = 650L
        private const val GUARDIAN_INTERVAL_MS = 2500L
        private const val MAX_TRAVERSAL_NODES = 60
        private const val CONTENT_SCAN_THROTTLE_MS = 120L

        @Volatile
        var isRunning: Boolean = false
            private set

        private val BROWSER_PACKAGES = setOf(
            "com.android.chrome",
            "com.chrome.beta",
            "com.chrome.dev",
            "com.chrome.canary",
            "org.mozilla.firefox",
            "org.mozilla.firefox_beta",
            "org.mozilla.focus",
            "com.sec.android.app.sbrowser",
            "com.sec.android.app.sbrowser.beta",
            "com.brave.browser",
            "com.opera.browser",
            "com.opera.mini.native",
            "com.opera.gx",
            "com.microsoft.emmx",
            "com.duckduckgo.mobile.android",
            "com.vivaldi.browser",
            "com.kiwibrowser.browser",
            "com.yandex.browser",
            "com.ecosia.android",
            "mark.via.gp",
            "com.UCMobile.intl",
            "org.torproject.torbrowser",
            "com.mi.globalbrowser",
            "com.android.browser"
        )

        private val TAMPER_WATCH_PACKAGES = setOf(
            "com.android.settings",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.samsung.android.packageinstaller",
            "com.miui.packageinstaller",
            "com.miui.securitycenter",
            "com.samsung.android.lool",
            "com.oplus.safecenter",
            "com.coloros.safecenter",
            "com.huawei.systemmanager",
            "com.android.vending"
        )

        // Hosts of the Recents -> "Aktive Apps" / Foreground Service Task Manager overlay
        private val ACTIVE_APPS_WATCH_PACKAGES = setOf(
            "com.android.systemui",
            "com.sec.android.app.launcher",
            "com.miui.home",
            "com.android.launcher3",
            "com.google.android.apps.nexuslauncher",
            "com.oplus.launcher",
            "com.oneplus.launcher",
            "com.huawei.android.launcher",
            "com.motorola.launcher3",
            "com.nothing.launcher"
        )

        private val URL_VIEW_ID_HINTS = listOf(
            "url_bar",
            "location_bar",
            "omnibox",
            "mozac_browser_toolbar_url_view",
            "address",
            "search_box",
            "url_field"
        )

        private val SENSITIVE_TAMPER_KEYWORDS = listOf(
            "deinstallieren", "uninstall",
            "stopp erzwingen", "beenden erzwingen", "force stop",
            "speicher löschen", "daten löschen", "clear data", "clear storage",
            "deaktivieren", "disable", "entfernen", "remove",
            "trennen", "disconnect", "vpn-profil löschen", "forget vpn",
            "bedienungshilfen", "eingabehilfe", "accessibility",
            "geräteadministrator", "geräte-admin", "device admin"
        )

        private val FGS_HEADER_KEYWORDS = listOf(
            "aktive apps", "active apps",
            "im hintergrund aktiv", "im hintergrund ausgeführt",
            "running in background", "active in background",
            "apps im hintergrund", "background apps"
        )

        private val FGS_STOP_KEYWORDS = listOf(
            "stopp", "stop", "anhalten", "beenden", "close", "end"
        )

        private val TIME_SETTINGS_KEYWORDS = listOf(
            "datum & uhrzeit", "datum und uhrzeit", "date & time", "date and time",
            "uhrzeit einstellen", "set time", "set date", "datum einstellen",
            "automatische uhrzeit", "set time automatically"
        )
    }

    private lateinit var prefs: ShieldPreferences
    private var lastBlockTriggeredElapsedMs: Long = 0L
    private var lastGuardianCheckElapsedMs: Long = 0L
    private var lastBrowserScanElapsedMs: Long = 0L
    private var guardianScope: CoroutineScope? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefs = ShieldPreferences.getInstance(this)
        isRunning = true
        com.ironshield.blocker.service.BootReceiver.ensureProtectionServicesRunning(this)
        startServiceGuardianLoop()
        Log.i(TAG, "Iron Shield Accessibility Service connected – permanent lock active")
    }

    override fun onDestroy() {
        isRunning = false
        TopmostBlockOverlayManager.dismissIfSafe(this)
        guardianScope?.cancel()
        guardianScope = null
        super.onDestroy()
    }

    override fun onInterrupt() {
        Log.w(TAG, "Accessibility Service interrupted")
    }

    private fun startServiceGuardianLoop() {
        if (guardianScope != null) return
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        guardianScope = scope
        scope.launch {
            while (isActive) {
                ensureCoreServicesRunning()
                delay(GUARDIAN_INTERVAL_MS)
            }
        }
    }

    private fun ensureCoreServicesRunning() {
        val state = prefs.state.value
        if (!state.isProtectionActive || state.isTemporarilyUnlocked) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastGuardianCheckElapsedMs < 2500L) return
        lastGuardianCheckElapsedMs = now

        try {
            if (!ShieldWatchdogService.isRunning) {
                ShieldWatchdogService.start(this)
            }
            if (state.isVpnFilterEnabled &&
                !state.isVpnRunning &&
                VpnService.prepare(this) == null
            ) {
                ShieldVpnService.start(this)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Guardian restart failed: ${e.message}")
        }

        // Kick out immediately if a blocked app is currently in foreground
        try {
            if (state.blockedPackages.isNotEmpty()) {
                val activePkg = rootInActiveWindow?.packageName?.toString()
                if (activePkg != null && activePkg != packageName &&
                    activePkg in state.blockedPackages
                ) {
                    val appLabel = resolveAppLabel(activePkg)
                    triggerBlock(
                        title = "App dauerhaft blockiert",
                        subtitle = "$appLabel ist in Iron Shield gesperrt.",
                        detail = "Blockierte Apps können in Iron Shield nicht mehr entblockt oder freigegeben werden.",
                        loggedItem = "App: $appLabel",
                        pressBackFirst = false
                    )
                }
            }
        } catch (_: Exception) {
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return

        // Fast-path exit for our own app
        if (pkg == packageName) return

        // Topmost TYPE_ACCESSIBILITY_OVERLAY is already pinned above everything during the 10s lock
        if (TopmostBlockOverlayManager.isLockActive()) {
            return
        }

        // Hard-lock the 10-second Block Screen fallback Activity if active
        if (BlockedOverlayActivity.isLockActive()) {
            try {
                startActivity(BlockedOverlayActivity.buildBringToFrontIntent(this))
            } catch (_: Exception) {
            }
            return
        }

        // Lock-free in-memory state read (avoids SharedPreferences allocations per event!)
        val state = prefs.state.value
        if (state.isTemporarilyUnlocked) return

        val isTamperPkg = state.isTamperProtectionEnabled && pkg in TAMPER_WATCH_PACKAGES
        val isBlockedApp = state.isProtectionActive && pkg in state.blockedPackages
        val isBrowserPkg = state.isProtectionActive && state.isBrowserFilterEnabled && pkg in BROWSER_PACKAGES

        // Zero-cost fast exit for normal apps (massive speed boost across the whole phone!)
        if (!isTamperPkg && !isBlockedApp && !isBrowserPkg) return

        // 1. Extra App Blocker (instant block before even traversing accessibility tree!)
        if (isBlockedApp) {
            val appLabel = resolveAppLabel(pkg)
            triggerBlock(
                title = "App dauerhaft blockiert",
                subtitle = "$appLabel ist in Iron Shield gesperrt.",
                detail = "Blockierte Apps können in Iron Shield nicht mehr entblockt oder freigegeben werden.",
                loggedItem = "App: $appLabel",
                pressBackFirst = false
            )
            return
        }

        val root = rootInActiveWindow ?: return

        // 2. ALWAYS-ON Anti-Tamper & Uninstall Protection
        if (isTamperPkg) {
            if (checkTamperAttempt(root, pkg, state.isHardcoreTimedLockActive)) {
                return
            }
        }

        // 3. Browser URL, Keyword & Incognito Blocker (instant on window/text change, throttled on scroll)
        if (isBrowserPkg) {
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
                val now = SystemClock.elapsedRealtime()
                if (now - lastBrowserScanElapsedMs < CONTENT_SCAN_THROTTLE_MS) return
                lastBrowserScanElapsedMs = now
            } else {
                lastBrowserScanElapsedMs = SystemClock.elapsedRealtime()
            }
            inspectBrowserWindow(
                root = root,
                customDomains = state.customDomains,
                customKeywords = state.customKeywords,
                blockIncognito = state.isBlockIncognitoEnabled
            )
        }
    }

    /**
     * Detects Android 13-15 Recents -> "Aktive Apps" / Foreground Service Task Manager dialog
     * (Samsung One UI, Pixel, Xiaomi, OnePlus, etc.) and closes it immediately so Iron Shield
     * cannot be stopped via the Stop button.
     */
    private fun checkActiveAppsTaskManager(pkg: String, activeRoot: AccessibilityNodeInfo?): Boolean {
        val candidateRoots = mutableListOf<AccessibilityNodeInfo>()
        if (activeRoot != null) candidateRoots.add(activeRoot)
        try {
            for (win in windows) {
                val wRoot = win.root ?: continue
                val wPkg = wRoot.packageName?.toString()
                if (wPkg != null && wPkg != packageName &&
                    (wPkg in ACTIVE_APPS_WATCH_PACKAGES || wPkg in TAMPER_WATCH_PACKAGES)
                ) {
                    candidateRoots.add(wRoot)
                }
            }
        } catch (_: Exception) {
            // Ignore window list errors on restricted builds
        }

        for (candidate in candidateRoots) {
            val texts = collectWindowTexts(candidate, MAX_TRAVERSAL_NODES)
            if (texts.isEmpty()) continue
            val combined = texts.joinToString(" | ").lowercase()

            val referencesIronShield = combined.contains("iron shield") ||
                combined.contains("ironshield") ||
                combined.contains(packageName.lowercase())

            val hasFgsHeader = FGS_HEADER_KEYWORDS.any { combined.contains(it) }
            val hasStopButton = FGS_STOP_KEYWORDS.any { stopWord ->
                texts.any { it.trim().equals(stopWord, ignoreCase = true) ||
                    it.lowercase().contains("stopp") ||
                    it.lowercase().contains("anhalten")
                }
            }

            // Trigger ONLY when the actual "Aktive Apps" / FGS manager dialog is open
            // (so normal Recents app-switching still works smoothly!)
            if ((hasFgsHeader && hasStopButton) || (referencesIronShield && hasStopButton && pkg in ACTIVE_APPS_WATCH_PACKAGES)) {
                triggerBlock(
                    title = "Aktive Apps blockiert",
                    subtitle = "Iron Shield darf nicht über „Aktive Apps“ angehalten werden.",
                    detail = "Um Iron Shield auszuschalten, öffne die App und halte den Ausschalt-Knopf ununterbrochen gedrückt.",
                    loggedItem = "Aktive-Apps-Stopp blockiert ($pkg)",
                    pressBackFirst = true
                )
                return true
            }
        }
        return false
    }

    private fun checkTamperAttempt(
        root: AccessibilityNodeInfo,
        pkg: String,
        hardcoreLockActive: Boolean
    ): Boolean {
        val texts = collectWindowTexts(root, MAX_TRAVERSAL_NODES)
        if (texts.isEmpty()) return false
        val combined = texts.joinToString(" | ").lowercase()

        val referencesIronShield = combined.contains("iron shield") ||
            combined.contains("ironshield") ||
            combined.contains(packageName.lowercase())

        val deviceAdminAlreadyActive = com.ironshield.blocker.util.SystemGuardUtils.isDeviceAdminActive(this)
        val batteryAlreadyIgnored = com.ironshield.blocker.util.SystemGuardUtils.isIgnoringBatteryOptimizations(this)
        val isDeviceAdminScreen = combined.contains("geräteadministrator") ||
            combined.contains("geräte-admin") ||
            combined.contains("device admin") ||
            combined.contains("admin-apps")

        if (deviceAdminAlreadyActive && isDeviceAdminScreen &&
            (pkg == "com.android.settings" || pkg == "com.samsung.android.settings" || pkg.contains("security"))
        ) {
            triggerBlock(
                title = "Admin-Modus gesperrt",
                subtitle = "Der Geräte-Admin kann nicht ausgeschaltet werden.",
                detail = "Iron Shield sperrt die Geräteadministrator-Einstellungen dauerhaft.",
                loggedItem = "Device-Admin-Sperre ($pkg)",
                pressBackFirst = true,
                lockScreenToo = true
            )
            return true
        }

        if (referencesIronShield) {
            val isPackageInstaller = pkg.contains("packageinstaller")
            val hasSensitiveControl = SENSITIVE_TAMPER_KEYWORDS.any { combined.contains(it) }

            // Allow ONLY the one-time Device Admin activation confirmation if not yet active
            val isActivatingDeviceAdmin = !deviceAdminAlreadyActive &&
                (combined.contains("geräteadministrator aktivieren") ||
                    combined.contains("activate device admin") ||
                    combined.contains("diesen geräteadministrator aktivieren") ||
                    combined.contains("activate this device admin")) &&
                !isPackageInstaller &&
                !combined.contains("deaktivieren") &&
                !combined.contains("deinstallieren")

            // Allow safe Iron Shield APK Update/Install prompts (both In-App Auto-Updater AND direct GitHub APK downloads)
            // Uninstall, remove, disable, force-stop and clear-data stay 100% permanently blocked!
            val isSelfUpdateInstallPrompt = isPackageInstaller &&
                (combined.contains("aktualisieren") || combined.contains("aktualisierung") ||
                    combined.contains("update") || combined.contains("installieren") ||
                    combined.contains("install")) &&
                !combined.contains("deinstallieren") &&
                !combined.contains("uninstall") &&
                !combined.contains("entfernen") &&
                !combined.contains("remove") &&
                !combined.contains("deaktivieren") &&
                !combined.contains("disable") &&
                !combined.contains("stopp erzwingen") &&
                !combined.contains("force stop") &&
                !combined.contains("speicher löschen") &&
                !combined.contains("daten löschen") &&
                !combined.contains("clear data")

            // Allow ONLY the "Install unknown apps" toggle screen when triggered by our own updater
            val isUnknownAppsPermissionPrompt = !isPackageInstaller &&
                com.ironshield.blocker.update.AndroidAutoUpdater.isSelfUpdateWindowActive() &&
                !isDeviceAdminScreen &&
                !combined.contains("deinstallieren") &&
                !combined.contains("uninstall") &&
                !combined.contains("stopp erzwingen") &&
                !combined.contains("force stop") &&
                !combined.contains("speicher löschen") &&
                !combined.contains("daten löschen") &&
                !combined.contains("clear data") &&
                (combined.contains("unbekannte apps") ||
                    combined.contains("unknown apps") ||
                    combined.contains("aus dieser quelle zulassen") ||
                    combined.contains("allow from this source"))

            // Strict battery optimization whitelist dialog check (NEVER match App-Info!)
            val isBatteryWhitelistDialog = !batteryAlreadyIgnored &&
                !isDeviceAdminScreen &&
                !combined.contains("deinstallieren") &&
                !combined.contains("uninstall") &&
                !combined.contains("stopp erzwingen") &&
                !combined.contains("force stop") &&
                !combined.contains("app-info") &&
                (combined.contains("akkuoptimierung") ||
                    combined.contains("battery optimization") ||
                    combined.contains("akkuverbrauch") ||
                    combined.contains("im hintergrund laufen lassen"))

            if (!isActivatingDeviceAdmin && !isSelfUpdateInstallPrompt && !isUnknownAppsPermissionPrompt && !isBatteryWhitelistDialog) {
                if (isPackageInstaller || hasSensitiveControl) {
                    triggerBlock(
                        title = "Deinstallationsschutz aktiv",
                        subtitle = "Iron Shield kann nicht deinstalliert oder beendet werden.",
                        detail = "Der allgemeine Deinstallations- & Manipulationsschutz ist dauerhaft aktiv.",
                        loggedItem = "Deinstallations-/Manipulationsversuch ($pkg)",
                        pressBackFirst = true
                    )
                    return true
                }
            }
        }

        // During Hardcore Timed Lockout, also prevent changing system Date & Time
        if (hardcoreLockActive && pkg == "com.android.settings") {
            if (TIME_SETTINGS_KEYWORDS.any { combined.contains(it) }) {
                triggerBlock(
                    title = "Hardcore-Zeitsperre aktiv",
                    subtitle = "Datum & Uhrzeit sind während der Hardcore-Sperre blockiert.",
                    detail = "Die Sperrzeit läuft weiter bis zum regulären Ende.",
                    loggedItem = "Uhrzeit-Manipulation blockiert",
                    pressBackFirst = true
                )
                return true
            }
        }

        return false
    }

    private fun inspectBrowserWindow(
        root: AccessibilityNodeInfo,
        customDomains: Set<String>,
        customKeywords: Set<String>,
        blockIncognito: Boolean
    ) {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0

        while (queue.isNotEmpty() && visited < MAX_TRAVERSAL_NODES) {
            val node = queue.removeFirst()
            visited++

            val viewId = node.viewIdResourceName?.lowercase() ?: ""
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()

            if (blockIncognito) {
                if (BlocklistEngine.isIncognitoIndicator(text) ||
                    BlocklistEngine.isIncognitoIndicator(desc)
                ) {
                    triggerBlock(
                        title = "Inkognito-Modus blockiert",
                        subtitle = "Privates Surfen ist durch IronShield gesperrt.",
                        detail = "Nutze einen regulären Browser-Tab mit aktivem 18+-Schutz.",
                        loggedItem = "Inkognito-Tab",
                        pressBackFirst = true
                    )
                    return
                }
            }

            val isUrlOrSearchField = URL_VIEW_ID_HINTS.any { viewId.contains(it) } ||
                node.className?.toString()?.contains("EditText", ignoreCase = true) == true

            if (text.isNotEmpty() && isUrlOrSearchField) {
                val res = BlocklistEngine.shouldBlockUrlOrText(text, customDomains, customKeywords)
                if (res.blocked) {
                    triggerBlock(
                        title = "18+-Inhalt blockiert",
                        subtitle = res.reason,
                        detail = "Regel: ${res.matchedRule}",
                        loggedItem = "Browser: ${res.matchedRule}",
                        pressBackFirst = true
                    )
                    return
                }
            }

            val childCount = node.childCount
            for (i in 0 until childCount) {
                val child = node.getChild(i)
                if (child != null) queue.add(child)
            }
        }
    }

    private fun collectWindowTexts(root: AccessibilityNodeInfo, maxNodes: Int): List<String> {
        val result = mutableListOf<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < maxNodes) {
            val node = queue.removeFirst()
            visited++
            node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { result.add(it) }
            node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { result.add(it) }
            val childCount = node.childCount
            for (i in 0 until childCount) {
                val child = node.getChild(i)
                if (child != null) queue.add(child)
            }
        }
        return result
    }

    private fun triggerBlock(
        title: String,
        subtitle: String,
        detail: String,
        loggedItem: String,
        pressBackFirst: Boolean,
        lockScreenToo: Boolean = false
    ) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastBlockTriggeredElapsedMs < BLOCK_COOLDOWN_MS) return
        lastBlockTriggeredElapsedMs = now

        if (lockScreenToo) {
            if (pressBackFirst) {
                performGlobalAction(GLOBAL_ACTION_BACK)
            }
            performGlobalAction(GLOBAL_ACTION_HOME)
            try {
                val dpm = getSystemService(android.content.Context.DEVICE_POLICY_SERVICE) as? android.app.admin.DevicePolicyManager
                if (dpm != null && dpm.isAdminActive(com.ironshield.blocker.admin.ShieldDeviceAdminReceiver.getComponentName(this))) {
                    dpm.lockNow()
                }
            } catch (_: Exception) {
            }
            guardianScope?.launch { prefs.recordBlockedAttempt(loggedItem) }
            return
        }

        // Show topmost overlay FIRST on the current frame (< 16ms), zero SharedPreferences wait!
        TopmostBlockOverlayManager.show(
            service = this,
            title = title,
            subtitle = subtitle,
            detail = detail
        )

        if (pressBackFirst) {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }

        guardianScope?.launch { prefs.recordBlockedAttempt(loggedItem) }
    }

    private fun resolveAppLabel(pkg: String): String {
        return try {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(ai).toString()
        } catch (_: Exception) {
            pkg
        }
    }
}
