package com.ironshield.blocker

import android.Manifest
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ironshield.blocker.data.ShieldPreferences
import com.ironshield.blocker.service.ShieldWatchdogService
import com.ironshield.blocker.ui.AppBlockerTab
import com.ironshield.blocker.ui.DashboardTab
import com.ironshield.blocker.ui.FilterTab
import com.ironshield.blocker.ui.HardcoreTab
import com.ironshield.blocker.ui.HoldToUnlockDialog
import com.ironshield.blocker.ui.theme.IronShieldTheme
import com.ironshield.blocker.ui.theme.ShieldColors
import com.ironshield.blocker.util.PermissionStatus
import com.ironshield.blocker.util.SystemGuardUtils
import com.ironshield.blocker.vpn.ShieldVpnService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class MainTab(val label: String, val icon: ImageVector) {
    DASHBOARD("Schutz", Icons.Default.Shield),
    APPS("Apps", Icons.Default.Apps),
    FILTER("18+ Filter", Icons.Default.FilterAlt),
    HARDCORE("Hardcore", Icons.Default.LocalFireDepartment)
}

class MainActivity : ComponentActivity() {

    private lateinit var prefs: ShieldPreferences
    private var pendingActivateAfterVpn = false

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            if (pendingActivateAfterVpn || prefs.isProtectionActive()) {
                pendingActivateAfterVpn = false
                armProtectionNow()
            } else {
                Toast.makeText(this, "VPN-Berechtigung erteilt", Toast.LENGTH_SHORT).show()
            }
        } else {
            pendingActivateAfterVpn = false
            Toast.makeText(
                this,
                "VPN-Berechtigung wird für den systemweiten 18+-DNS-Filter benötigt.",
                Toast.LENGTH_LONG
            ).show()
        }
        prefs.refreshState()
    }

    private val deviceAdminLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        prefs.refreshState()
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* optional */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = ShieldPreferences.getInstance(this)
        requestNotificationPermissionIfNeeded()
        com.ironshield.blocker.service.BootReceiver.ensureProtectionServicesRunning(this)

        setContent {
            IronShieldTheme {
                IronShieldMainScreen()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        prefs.refreshState()
        com.ironshield.blocker.service.BootReceiver.ensureProtectionServicesRunning(this)
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun requestVpnConsent(activateAfter: Boolean) {
        val intent = VpnService.prepare(this)
        if (intent != null) {
            pendingActivateAfterVpn = activateAfter
            vpnPermissionLauncher.launch(intent)
        } else {
            if (activateAfter) armProtectionNow()
            else Toast.makeText(this, "VPN ist bereits eingerichtet", Toast.LENGTH_SHORT).show()
        }
    }

    private fun armProtectionNow() {
        val state = prefs.refreshState()
        if (state.isVpnFilterEnabled && VpnService.prepare(this) != null) {
            requestVpnConsent(activateAfter = true)
            return
        }
        prefs.activateProtection()
        ShieldWatchdogService.start(this)
        if (state.isVpnFilterEnabled) {
            ShieldVpnService.start(this)
        }
        val perms = SystemGuardUtils.checkPermissions(this)
        if (!perms.accessibilityEnabled) {
            Toast.makeText(
                this,
                "18+-DNS-Schutz aktiv! Bitte aktiviere noch die Bedienungshilfen für App-Blocker & Manipulationsschutz.",
                Toast.LENGTH_LONG
            ).show()
        } else {
            Toast.makeText(this, "Iron Shield 18+-Schutz ist jetzt AKTIV!", Toast.LENGTH_SHORT).show()
        }
    }

    private fun disarmProtectionNow() {
        if (prefs.deactivateProtection()) {
            ShieldVpnService.stop(this)
            ShieldWatchdogService.stop(this)
            Toast.makeText(this, "Iron Shield Schutz wurde deaktiviert.", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(
                this,
                "Deaktivieren blockiert – Hardcore-Sperre oder 5-Minuten-Schutz aktiv!",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    @Composable
    private fun IronShieldMainScreen() {
        val state by prefs.state.collectAsState()
        var currentTabIndex by remember { mutableIntStateOf(0) }
        var permissions by remember { mutableStateOf(SystemGuardUtils.checkPermissions(this)) }

        val appVersion = remember { com.ironshield.blocker.update.AndroidAutoUpdater.getCurrentVersionName(this@MainActivity) }
        var updateStatusText by remember { mutableStateOf("Auto-Update aktiv – prüft beim Start auf neue APK-Versionen.") }
        var updateBusy by remember { mutableStateOf(false) }
        var updateProgress by remember { mutableStateOf<Int?>(null) }
        val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()

        fun triggerUpdateFlow(silentIfUpToDate: Boolean) {
            if (updateBusy) return
            updateBusy = true
            updateProgress = null
            if (!silentIfUpToDate) {
                updateStatusText = "Suche nach Updates..."
            }
            coroutineScope.launch {
                try {
                    val result = com.ironshield.blocker.update.AndroidAutoUpdater.checkForUpdate(this@MainActivity)
                    if (!result.success) {
                        if (!silentIfUpToDate) updateStatusText = result.message
                        return@launch
                    }
                    if (!result.updateAvailable) {
                        updateStatusText = "Aktuell: v${result.currentVersion} (Auto-Update aktiv)"
                        return@launch
                    }
                    if (!com.ironshield.blocker.update.AndroidAutoUpdater.canRequestPackageInstalls(this@MainActivity)) {
                        updateStatusText = "Update v${result.latestVersion} gefunden! Bitte erlaube „Unbekannte Apps installieren“."
                        com.ironshield.blocker.update.AndroidAutoUpdater.openInstallUnknownAppsSettings(this@MainActivity)
                        return@launch
                    }
                    updateStatusText = "Lade Update v${result.latestVersion} herunter..."
                    updateProgress = 0
                    val apk = com.ironshield.blocker.update.AndroidAutoUpdater.downloadApk(
                        this@MainActivity,
                        result.downloadUrl
                    ) { pct ->
                        runOnUiThread {
                            updateProgress = pct
                            updateStatusText = "Lade Update v${result.latestVersion} herunter... $pct%"
                        }
                    }
                    updateStatusText = "Installiere v${result.latestVersion}..."
                    com.ironshield.blocker.update.AndroidAutoUpdater.launchApkInstaller(this@MainActivity, apk)
                } catch (e: Exception) {
                    updateStatusText = "Update-Fehler: ${e.message}"
                } finally {
                    updateBusy = false
                    updateProgress = null
                }
            }
        }

        // Hold-to-unlock modal state
        var showHoldDialog by remember { mutableStateOf(false) }
        var holdDialogReason by remember { mutableStateOf("Schutz / Einstellungen entsperren") }
        var onHoldCompletedAction by remember { mutableStateOf<(() -> Unit)?>(null) }

        // Read-only diagnostic Admin Panel (triple-tap Shield icon)
        var showAdminPanel by remember { mutableStateOf(false) }

        // Automatic background update check on app launch
        LaunchedEffect(Unit) {
            delay(6_000L)
            triggerUpdateFlow(silentIfUpToDate = true)
        }

        // Fast background refresh for permission badges (off main thread for silky-smooth 60/120fps UI)
        LaunchedEffect(Unit) {
            while (true) {
                val updatedPerms = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    SystemGuardUtils.checkPermissions(this@MainActivity)
                }
                permissions = updatedPerms
                delay(3000L)
            }
        }

        fun promptHoldToUnlock(reason: String, afterUnlock: (() -> Unit)? = null) {
            Toast.makeText(
                this@MainActivity,
                "Dauerhaft gesperrt: Der Schutz kann nicht deaktiviert oder entsperrt werden.",
                Toast.LENGTH_LONG
            ).show()
        }

        if (showHoldDialog) {
            HoldToUnlockDialog(
                requiredDurationSeconds = state.holdDurationSeconds,
                actionDescription = holdDialogReason,
                onUnlockSuccess = {
                    showHoldDialog = false
                    if (prefs.grantTemporaryUnlockWindow()) {
                        Toast.makeText(
                            this@MainActivity,
                            "Entsperrt für 3 Minuten! Du kannst jetzt Änderungen vornehmen.",
                            Toast.LENGTH_LONG
                        ).show()
                        onHoldCompletedAction?.invoke()
                    }
                    onHoldCompletedAction = null
                },
                onDismiss = {
                    showHoldDialog = false
                    onHoldCompletedAction = null
                }
            )
        }

        if (showAdminPanel) {
            com.ironshield.blocker.ui.AdminPanelDialog(
                state = state,
                permissions = permissions,
                appVersion = appVersion,
                onPreviewBlockScreen = {
                    startActivity(
                        android.content.Intent(this@MainActivity, com.ironshield.blocker.ui.BlockedOverlayActivity::class.java).apply {
                            putExtra(com.ironshield.blocker.ui.BlockedOverlayActivity.EXTRA_TITLE, "Test-Sperrbildschirm")
                            putExtra(com.ironshield.blocker.ui.BlockedOverlayActivity.EXTRA_SUBTITLE, "Vorschau aus dem Admin-Panel")
                            putExtra(com.ironshield.blocker.ui.BlockedOverlayActivity.EXTRA_DETAIL, "So sieht die 10-Sekunden-Pflichtpause bei einem Block aus.")
                        }
                    )
                },
                onToggleBackgroundServices = { enable ->
                    prefs.setBackgroundServicesEnabled(enable)
                    if (enable) {
                        try {
                            ShieldWatchdogService.start(this@MainActivity)
                            if (prefs.state.value.isVpnFilterEnabled && VpnService.prepare(this@MainActivity) == null) {
                                ShieldVpnService.start(this@MainActivity)
                            }
                            Toast.makeText(
                                this@MainActivity,
                                "Hintergrund-Dienste eingeschaltet.",
                                Toast.LENGTH_SHORT
                            ).show()
                        } catch (e: Exception) {
                            Toast.makeText(
                                this@MainActivity,
                                "Start-Fehler: ${e.message}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    } else {
                        try {
                            ShieldVpnService.stop(this@MainActivity)
                            ShieldWatchdogService.stop(this@MainActivity)
                            Toast.makeText(
                                this@MainActivity,
                                "Hintergrund-Dienste ausgeschaltet.",
                                Toast.LENGTH_SHORT
                            ).show()
                        } catch (e: Exception) {
                            Toast.makeText(
                                this@MainActivity,
                                "Stopp-Fehler: ${e.message}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                },
                onRestartBackgroundServices = {
                    prefs.setBackgroundServicesEnabled(true)
                    Toast.makeText(
                        this@MainActivity,
                        "Starte Hintergrund-Schutz neu...",
                        Toast.LENGTH_SHORT
                    ).show()
                    coroutineScope.launch {
                        try {
                            ShieldVpnService.stop(this@MainActivity)
                            ShieldWatchdogService.stop(this@MainActivity)
                            delay(300L)
                            if (prefs.areBackgroundServicesEnabled()) {
                                ShieldWatchdogService.start(this@MainActivity)
                                if (prefs.state.value.isVpnFilterEnabled && VpnService.prepare(this@MainActivity) == null) {
                                    ShieldVpnService.start(this@MainActivity)
                                }
                            }
                            Toast.makeText(
                                this@MainActivity,
                                "Hintergrund-Dienste erfolgreich neu gestartet!",
                                Toast.LENGTH_SHORT
                            ).show()
                        } catch (e: Exception) {
                            Toast.makeText(
                                this@MainActivity,
                                "Neustart-Fehler: ${e.message}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                },
                onCheckForUpdate = { triggerUpdateFlow(silentIfUpToDate = false) },
                onDismiss = { showAdminPanel = false }
            )
        }

        Scaffold(
            containerColor = ShieldColors.Background,
            bottomBar = {
                NavigationBar(
                    containerColor = ShieldColors.Surface,
                    contentColor = ShieldColors.TextPrimary
                ) {
                    MainTab.entries.forEachIndexed { index, tab ->
                        val selected = currentTabIndex == index
                        NavigationBarItem(
                            selected = selected,
                            onClick = { currentTabIndex = index },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = {
                                Text(
                                    text = tab.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = ShieldColors.OpalIndigo,
                                selectedTextColor = ShieldColors.TextPrimary,
                                unselectedIconColor = ShieldColors.TextMuted,
                                unselectedTextColor = ShieldColors.TextMuted,
                                indicatorColor = ShieldColors.OpalIndigo.copy(alpha = 0.16f)
                            )
                        )
                    }
                }
            }
        ) { innerPadding ->
            androidx.compose.animation.AnimatedContent(
                targetState = currentTabIndex,
                transitionSpec = {
                    androidx.compose.animation.fadeIn(
                        androidx.compose.animation.core.tween(160)
                    ) togetherWith androidx.compose.animation.fadeOut(
                        androidx.compose.animation.core.tween(120)
                    )
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                label = "tabTransition"
            ) { tabIdx ->
                when (MainTab.entries[tabIdx]) {
                    MainTab.DASHBOARD -> DashboardTab(
                        state = state,
                        permissions = permissions,
                        appVersion = appVersion,
                        updateStatusText = updateStatusText,
                        updateBusy = updateBusy,
                        updateProgress = updateProgress,
                        onCheckForUpdate = { triggerUpdateFlow(silentIfUpToDate = false) },
                        onActivateProtection = { armProtectionNow() },
                        onRequestUnlock = {
                            promptHoldToUnlock("Schutz ausschalten / Admin-Fenster öffnen")
                        },
                        onDeactivateProtection = { disarmProtectionNow() },
                        onRelockImmediately = {
                            prefs.relockImmediately()
                            Toast.makeText(this@MainActivity, "Sofort wieder gesperrt!", Toast.LENGTH_SHORT).show()
                        },
                        onOpenAccessibility = { SystemGuardUtils.openAccessibilitySettings(this@MainActivity) },
                        onRequestVpn = { requestVpnConsent(activateAfter = state.isProtectionActive) },
                        onRequestDeviceAdmin = {
                            deviceAdminLauncher.launch(SystemGuardUtils.buildDeviceAdminIntent(this@MainActivity))
                        },
                        onRequestBatteryWhitelist = {
                            SystemGuardUtils.openBatteryOptimizationSettings(this@MainActivity)
                        },
                        onOpenAdminPanel = { showAdminPanel = true }
                    )

                    MainTab.APPS -> AppBlockerTab(
                        state = state,
                        onBlockApp = { pkg ->
                            prefs.addBlockedPackage(pkg)
                        },
                        onUnblockAppAttempt = {
                            Toast.makeText(
                                this@MainActivity,
                                "Dauerhaft gesperrt: Blockierte Apps können in der App nicht mehr entblockt werden.",
                                Toast.LENGTH_LONG
                            ).show()
                        },
                        onStartAppPass = {
                            Toast.makeText(
                                this@MainActivity,
                                "Dauerhaft gesperrt: Temporäre Freigaben sind deaktiviert.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    )

                    MainTab.FILTER -> FilterTab(
                        state = state,
                        onToggleVpnFilter = { enabled ->
                            if (enabled) {
                                prefs.setVpnFilterEnabled(true)
                                if (state.isProtectionActive) requestVpnConsent(activateAfter = true)
                            } else if (!prefs.setVpnFilterEnabled(false)) {
                                promptHoldToUnlock("18+-DNS-Filter deaktivieren") {
                                    if (prefs.setVpnFilterEnabled(false)) {
                                        ShieldVpnService.stop(this@MainActivity)
                                    }
                                }
                            } else {
                                ShieldVpnService.stop(this@MainActivity)
                            }
                        },
                        onToggleBrowserFilter = { enabled ->
                            if (!prefs.setBrowserFilterEnabled(enabled)) {
                                promptHoldToUnlock("Browser-18+-Filter deaktivieren") {
                                    prefs.setBrowserFilterEnabled(false)
                                }
                            }
                        },
                        onToggleIncognito = { enabled ->
                            if (!prefs.setBlockIncognitoEnabled(enabled)) {
                                promptHoldToUnlock("Inkognito-Blocker deaktivieren") {
                                    prefs.setBlockIncognitoEnabled(false)
                                }
                            }
                        },
                        onToggleTamperGuard = { enabled ->
                            if (!enabled) {
                                Toast.makeText(
                                    this@MainActivity,
                                    "Deinstallations- & Admin-Schutz ist dauerhaft gesperrt und kann nicht deaktiviert werden.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        onSelectDnsProvider = { provider ->
                            prefs.setUpstreamDns(provider)
                            Toast.makeText(
                                this@MainActivity,
                                "DNS-Filter gewechselt auf ${provider.displayName}",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onAddCustomDomain = { domain -> prefs.addCustomDomain(domain) },
                        onRemoveCustomDomain = { domain ->
                            if (!prefs.removeCustomDomain(domain)) {
                                promptHoldToUnlock("Gesperrte Domain entfernen") {
                                    prefs.removeCustomDomain(domain)
                                }
                            }
                        },
                        onAddCustomKeyword = { kw ->
                            val added = prefs.addCustomKeywordsBulk(kw)
                            val msg = when {
                                added == 1 -> "1 Wort zur Blockliste hinzugefügt (dauerhaft gesperrt)."
                                added > 1 -> "$added Wörter zur Blockliste hinzugefügt (dauerhaft gesperrt)."
                                else -> "Kein neues Wort hinzugefügt (min. 2 Zeichen / bereits vorhanden)."
                            }
                            Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                        },
                        onRemoveCustomKeyword = { kw ->
                            if (!prefs.removeCustomKeyword(kw)) {
                                promptHoldToUnlock("Gesperrtes Keyword entfernen") {
                                    prefs.removeCustomKeyword(kw)
                                }
                            }
                        }
                    )

                    MainTab.HARDCORE -> HardcoreTab(
                        state = state,
                        onSetHoldMinutes = { mins ->
                            if (prefs.setHoldDurationSeconds(mins * 60)) {
                                Toast.makeText(
                                    this@MainActivity,
                                    "Haltezeit auf $mins Minuten gesetzt.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                promptHoldToUnlock("Haltezeit verkürzen") {
                                    prefs.setHoldDurationSeconds(mins * 60)
                                }
                            }
                        },
                        onStartHardcoreTimedLock = { durationMs ->
                            prefs.startHardcoreTimedLock(durationMs)
                            armProtectionNow()
                            Toast.makeText(
                                this@MainActivity,
                                "Hardcore-Zeitsperre aktiviert!",
                                Toast.LENGTH_LONG
                            ).show()
                        },
                        onOpenVpnSettings = {
                            SystemGuardUtils.openVpnSettings(this@MainActivity)
                        }
                    )
                }
            }
        }
    }
}
