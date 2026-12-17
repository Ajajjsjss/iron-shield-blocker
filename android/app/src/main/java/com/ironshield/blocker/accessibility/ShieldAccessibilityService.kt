package com.ironshield.blocker.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.ironshield.blocker.blocker.BlocklistEngine
import com.ironshield.blocker.data.ShieldPreferences
import com.ironshield.blocker.ui.BlockedOverlayActivity

/**
 * Core Accessibility Service handling:
 * 1. Extra App Blocker (blocks user-selected apps instantly)
 * 2. Browser URL, Search Query, Keyword & Optional Incognito Blocker
 * 3. Anti-Tamper & Uninstall Guard (blocks Force Stop, Uninstall, Clear Data,
 *    Accessibility/Device Admin/VPN tampering, and Date/Time cheating in Hardcore Mode)
 */
class ShieldAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "ShieldAccessibility"
        private const val BLOCK_COOLDOWN_MS = 750L
        private const val MAX_TRAVERSAL_NODES = 110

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

        private val TIME_SETTINGS_KEYWORDS = listOf(
            "datum & uhrzeit", "datum und uhrzeit", "date & time", "date and time",
            "uhrzeit einstellen", "set time", "set date", "datum einstellen",
            "automatische uhrzeit", "set time automatically"
        )
    }

    private lateinit var prefs: ShieldPreferences
    private var lastBlockTriggeredElapsedMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefs = ShieldPreferences.getInstance(this)
        isRunning = true
        Log.i(TAG, "IronShield Accessibility Service connected")
    }

    override fun onDestroy() {
        isRunning = false
        super.onDestroy()
    }

    override fun onInterrupt() {
        Log.w(TAG, "Accessibility Service interrupted")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return

        // Never interfere with our own app
        if (pkg == packageName) return

        val state = prefs.refreshState()
        if (state.isTemporarilyUnlocked) return

        val root = rootInActiveWindow

        // 1. ALWAYS-ON Anti-Tamper & Uninstall Protection (active even when 18+ filter is off!)
        if (state.isTamperProtectionEnabled && pkg in TAMPER_WATCH_PACKAGES && root != null) {
            if (checkTamperAttempt(root, pkg, state.isHardcoreTimedLockActive)) {
                return
            }
        }

        // Remaining blockers require active protection
        if (!state.isProtectionActive) return

        // 2. Extra App Blocker (highest priority)
        if (pkg in state.blockedPackages) {
            val appLabel = resolveAppLabel(pkg)
            triggerBlock(
                title = "App blockiert",
                subtitle = "$appLabel ist in Iron Shield gesperrt.",
                detail = "Entsperre zuerst über den ${state.holdDurationSeconds / 60}-Minuten-Halteknopf in Iron Shield.",
                loggedItem = "App: $appLabel",
                pressBackFirst = false
            )
            return
        }

        if (root == null) return

        // 3. Browser URL, Keyword & Incognito Blocker
        if (state.isBrowserFilterEnabled && pkg in BROWSER_PACKAGES) {
            inspectBrowserWindow(
                root = root,
                customDomains = state.customDomains,
                customKeywords = state.customKeywords,
                blockIncognito = state.isBlockIncognitoEnabled
            )
        }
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

        if (referencesIronShield) {
            val isPackageInstaller = pkg.contains("packageinstaller")
            val hasSensitiveControl = SENSITIVE_TAMPER_KEYWORDS.any { combined.contains(it) }

            // Allow one-time Device Admin activation if not yet active and screen is an activation prompt
            val isActivatingDeviceAdmin = !com.ironshield.blocker.util.SystemGuardUtils.isDeviceAdminActive(this) &&
                (combined.contains("geräteadministrator aktivieren") ||
                    combined.contains("activate device admin") ||
                    combined.contains("diesen geräteadministrator aktivieren") ||
                    combined.contains("activate this device admin")) &&
                !isPackageInstaller &&
                !combined.contains("deaktivieren") &&
                !combined.contains("deinstallieren")

            // Allow one-time Battery Optimization whitelist dialog
            val isBatteryWhitelistDialog = combined.contains("akku") ||
                combined.contains("battery") ||
                combined.contains("hintergrund")

            if (!isActivatingDeviceAdmin && !isBatteryWhitelistDialog) {
                val isSettingsOrPlay = pkg == "com.android.settings" ||
                    pkg == "com.android.vending" ||
                    pkg.contains("security") ||
                    pkg.contains("safecenter") ||
                    pkg.contains("lool")

                if (isPackageInstaller || hasSensitiveControl || isSettingsOrPlay) {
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

            if (text.isNotEmpty()) {
                val res = if (isUrlOrSearchField) {
                    BlocklistEngine.shouldBlockUrlOrText(text, customDomains, customKeywords)
                } else if (text.length in 4..140) {
                    BlocklistEngine.shouldBlockUrlOrText(text, customDomains, customKeywords)
                } else {
                    null
                }

                if (res != null && res.blocked) {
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
        pressBackFirst: Boolean
    ) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastBlockTriggeredElapsedMs < BLOCK_COOLDOWN_MS) return
        lastBlockTriggeredElapsedMs = now

        prefs.recordBlockedAttempt(loggedItem)

        if (pressBackFirst) {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
        performGlobalAction(GLOBAL_ACTION_HOME)

        val intent = Intent(this, BlockedOverlayActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(BlockedOverlayActivity.EXTRA_TITLE, title)
            putExtra(BlockedOverlayActivity.EXTRA_SUBTITLE, subtitle)
            putExtra(BlockedOverlayActivity.EXTRA_DETAIL, detail)
        }
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Could not launch BlockedOverlayActivity: ${e.message}")
        }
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
