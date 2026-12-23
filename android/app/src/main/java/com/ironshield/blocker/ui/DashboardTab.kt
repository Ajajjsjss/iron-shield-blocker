package com.ironshield.blocker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.GppMaybe
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ironshield.blocker.data.ShieldState
import com.ironshield.blocker.ui.theme.ShieldColors
import com.ironshield.blocker.util.PermissionStatus
import com.ironshield.blocker.util.SystemGuardUtils

@Composable
fun DashboardTab(
    state: ShieldState,
    permissions: PermissionStatus,
    appVersion: String,
    updateStatusText: String,
    updateBusy: Boolean,
    updateProgress: Int?,
    onCheckForUpdate: () -> Unit,
    onActivateProtection: () -> Unit,
    onRequestUnlock: () -> Unit,
    onDeactivateProtection: () -> Unit,
    onRelockImmediately: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onRequestVpn: () -> Unit,
    onRequestDeviceAdmin: () -> Unit,
    onRequestBatteryWhitelist: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ShieldColors.Background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Temporary Admin Unlock Window Banner
        if (state.isProtectionActive && state.isTemporarilyUnlocked) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ShieldColors.AmberDark.copy(alpha = 0.45f))
                        .border(1.dp, ShieldColors.Amber, RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LockOpen,
                            contentDescription = null,
                            tint = ShieldColors.Amber
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ADMIN-FENSTER OFFEN",
                                color = ShieldColors.Amber,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = "Sperrt sich automatisch wieder in ${
                                    SystemGuardUtils.formatDurationHuman(state.temporaryUnlockRemainingMs)
                                }",
                                color = ShieldColors.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onDeactivateProtection,
                            colors = ButtonDefaults.buttonColors(containerColor = ShieldColors.Crimson),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Schutz ausschalten", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        OutlinedButton(
                            onClick = onRelockImmediately,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Sofort sperren", color = ShieldColors.TextPrimary, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        // Main Hero Shield Card
        item {
            val active = state.isProtectionActive
            val accent = when {
                state.isHardcoreTimedLockActive -> ShieldColors.Amber
                active -> ShieldColors.Emerald
                else -> ShieldColors.Crimson
            }
            val bgGrad = Brush.verticalGradient(
                listOf(accent.copy(alpha = 0.22f), ShieldColors.Surface)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(bgGrad)
                    .border(1.5.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(22.dp))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f))
                        .border(2.dp, accent, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (active) Icons.Default.GppGood else Icons.Default.GppMaybe,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(42.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = when {
                        state.isHardcoreTimedLockActive -> "HARDCORE-SPERRE AKTIV"
                        active -> "18+-SCHUTZ AKTIV"
                        else -> "SCHUTZ INAKTIV"
                    },
                    color = accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.5.sp
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = when {
                        state.isHardcoreTimedLockActive ->
                            "Unabschaltbar für noch ${SystemGuardUtils.formatDurationHuman(state.hardcoreRemainingMs)}"
                        active ->
                            "Ausschalten nur nach ${state.holdDurationSeconds / 60} Min. Dauerhalten"
                        else ->
                            "Aktiviere den Schutz, um 18+-Seiten & Apps zu blockieren"
                    },
                    color = ShieldColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Spacer(modifier = Modifier.height(18.dp))

                // Stats row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatMiniCard(
                        label = "Blockiert",
                        value = state.blockedAttemptsTotal.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    StatMiniCard(
                        label = "Gesperrte Apps",
                        value = state.blockedPackages.size.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    StatMiniCard(
                        label = "Haltezeit",
                        value = "${state.holdDurationSeconds / 60} Min",
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Primary Action Button
                if (!active) {
                    Button(
                        onClick = onActivateProtection,
                        colors = ButtonDefaults.buttonColors(containerColor = ShieldColors.Emerald),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = Color.Black
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "SCHUTZ JETZT AKTIVIEREN",
                            color = Color.Black,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                } else if (state.isHardcoreTimedLockActive) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(ShieldColors.AmberDark.copy(alpha = 0.5f))
                            .border(1.dp, ShieldColors.Amber, RoundedCornerShape(14.dp))
                            .padding(vertical = 14.dp, horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "AUSSCHALT-KNOPF GESPERRT",
                                color = ShieldColors.Amber,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = SystemGuardUtils.formatDurationHuman(state.hardcoreRemainingMs),
                                color = ShieldColors.TextPrimary,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                } else if (!state.isTemporarilyUnlocked) {
                    Button(
                        onClick = onRequestUnlock,
                        colors = ButtonDefaults.buttonColors(containerColor = ShieldColors.SurfaceElevated),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .border(1.dp, ShieldColors.Crimson.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                    ) {
                        Icon(
                            imageVector = Icons.Default.LockOpen,
                            contentDescription = null,
                            tint = ShieldColors.Crimson
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "ENTSPERREN (${state.holdDurationSeconds / 60} MIN. HALTEN)",
                            color = ShieldColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Last blocked log
        if (state.lastBlockedItem.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ShieldColors.Surface)
                        .border(1.dp, ShieldColors.Border, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = ShieldColors.Crimson,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Zuletzt blockiert",
                            color = ShieldColors.TextMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = state.lastBlockedItem,
                            color = ShieldColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        // System Permissions Setup Checklist
        item {
            Text(
                text = "SYSTEM-BERECHTIGUNGEN (EINRICHTUNG)",
                color = ShieldColors.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(top = 6.dp, start = 4.dp)
            )
        }

        item {
            PermissionRowCard(
                icon = Icons.Default.Security,
                title = "Bedienungshilfen (Pflicht)",
                subtitle = "App-Blocker, Browser-18+-Filter & Manipulationsschutz",
                granted = permissions.accessibilityEnabled,
                onAction = onOpenAccessibility
            )
        }

        item {
            PermissionRowCard(
                icon = Icons.Default.VpnLock,
                title = "Lokales 18+-DNS-VPN (Pflicht)",
                subtitle = if (state.isVpnRunning) "Aktiv – filtert 18+-Domains systemweit"
                else "Blockiert 18+-Webseiten in allen Apps & Browsern",
                granted = permissions.vpnPrepared && (!state.isProtectionActive || state.isVpnRunning),
                onAction = onRequestVpn
            )
        }

        item {
            PermissionRowCard(
                icon = Icons.Default.AdminPanelSettings,
                title = "Geräte-Admin (Deinstallationsschutz)",
                subtitle = "Verhindert einfaches Deinstallieren von Iron Shield",
                granted = permissions.deviceAdminEnabled,
                onAction = onRequestDeviceAdmin
            )
        }

        item {
            PermissionRowCard(
                icon = Icons.Default.BatterySaver,
                title = "Akku-Optimierung aus (Autostart)",
                subtitle = "Hält Schutz nach Neustarts & im Hintergrund aktiv",
                granted = permissions.batteryOptimizationIgnored,
                onAction = onRequestBatteryWhitelist
            )
        }

        // In-app Auto-Update card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ShieldColors.Surface)
                    .border(1.dp, ShieldColors.Border, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "App-Updates (v$appVersion)",
                            color = ShieldColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = updateStatusText,
                            color = ShieldColors.TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onCheckForUpdate,
                        enabled = !updateBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = ShieldColors.SurfaceElevated),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (updateBusy) "Lädt..." else "Update prüfen",
                            color = ShieldColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (updateProgress != null && updateProgress in 0..100) {
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { updateProgress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = ShieldColors.Emerald,
                        trackColor = ShieldColors.SurfaceElevated
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun StatMiniCard(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ShieldColors.Background.copy(alpha = 0.7f))
            .border(1.dp, ShieldColors.Border, RoundedCornerShape(12.dp))
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            color = ShieldColors.TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = label,
            color = ShieldColors.TextMuted,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun PermissionRowCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ShieldColors.Surface)
            .border(
                width = 1.dp,
                color = if (granted) ShieldColors.Emerald.copy(alpha = 0.45f) else ShieldColors.Border,
                shape = RoundedCornerShape(16.dp)
            )
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (granted) ShieldColors.Emerald.copy(alpha = 0.16f)
                    else ShieldColors.SurfaceElevated
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (granted) Icons.Default.CheckCircle else icon,
                contentDescription = null,
                tint = if (granted) ShieldColors.Emerald else ShieldColors.TextSecondary,
                modifier = Modifier.size(22.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = ShieldColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                color = ShieldColors.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
        if (!granted) {
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(containerColor = ShieldColors.Crimson),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("Aktivieren", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        } else {
            Text(
                text = "AKTIV",
                color = ShieldColors.Emerald,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}
