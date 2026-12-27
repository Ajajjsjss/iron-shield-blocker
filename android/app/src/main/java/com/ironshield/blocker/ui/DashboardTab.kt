package com.ironshield.blocker.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
    val active = state.isProtectionActive
    val accent by animateColorAsState(
        targetValue = when {
            state.isHardcoreTimedLockActive -> ShieldColors.Amber
            active -> ShieldColors.Emerald
            else -> ShieldColors.Crimson
        },
        animationSpec = tween(350),
        label = "shieldAccent"
    )

    val pulse = rememberInfiniteTransition(label = "pulse")
    val pulseScale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = if (active) 1.07f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    val readyCount = listOf(
        permissions.accessibilityEnabled,
        permissions.vpnPrepared && (!state.isProtectionActive || state.isVpnRunning),
        permissions.deviceAdminEnabled,
        permissions.batteryOptimizationIgnored
    ).count { it }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ShieldColors.Background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Brand Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(ShieldColors.Crimson, Color(0xFFBE123C))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Iron Shield",
                            color = ShieldColors.TextPrimary,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.3).sp
                        )
                        Text(
                            text = "18+ & App Blocker",
                            color = ShieldColors.TextMuted,
                            fontSize = 11.5.sp
                        )
                    }
                }

                // Live status pill
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f))
                        .border(1.dp, accent.copy(alpha = 0.45f), CircleShape)
                        .padding(horizontal = 11.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Text(
                        text = when {
                            state.isHardcoreTimedLockActive -> "HARDCORE"
                            active -> "AKTIV"
                            else -> "BEREIT"
                        },
                        color = accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp
                    )
                }
            }
        }

        // Temporary Admin Unlock Window Banner
        if (state.isProtectionActive && state.isTemporarilyUnlocked) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(ShieldColors.AmberSoft)
                        .border(1.dp, ShieldColors.Amber.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ShieldColors.Amber.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LockOpen,
                                contentDescription = null,
                                tint = ShieldColors.Amber,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ADMIN-FENSTER OFFEN",
                                color = ShieldColors.Amber,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = "Sperrt wieder in ${
                                    SystemGuardUtils.formatDurationHuman(state.temporaryUnlockRemainingMs)
                                }",
                                color = ShieldColors.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onDeactivateProtection,
                            colors = ButtonDefaults.buttonColors(containerColor = ShieldColors.Crimson),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                        ) {
                            Text("Ausschalten", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        OutlinedButton(
                            onClick = onRelockImmediately,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                        ) {
                            Text("Sofort sperren", color = ShieldColors.TextPrimary, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        // Main Hero Shield Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                accent.copy(alpha = 0.20f),
                                ShieldColors.Surface,
                                ShieldColors.Surface
                            )
                        )
                    )
                    .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(26.dp))
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(contentAlignment = Alignment.Center) {
                    // Ambient outer halo
                    Box(
                        modifier = Modifier
                            .size(104.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.11f))
                    )
                    Box(
                        modifier = Modifier
                            .size(80.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.18f))
                            .border(2.dp, accent.copy(alpha = 0.9f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (active) Icons.Rounded.GppGood else Icons.Rounded.GppMaybe,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(42.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = when {
                        state.isHardcoreTimedLockActive -> "Hardcore-Sperre aktiv"
                        active -> "Schutz ist aktiviert"
                        else -> "Schutz ist pausiert"
                    },
                    color = ShieldColors.TextPrimary,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.3).sp
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = when {
                        state.isHardcoreTimedLockActive ->
                            "Unabschaltbar für noch ${SystemGuardUtils.formatDurationHuman(state.hardcoreRemainingMs)}"
                        active ->
                            "Entsperren nur nach ${state.holdDurationSeconds / 60} Min. Dauerhalten"
                        else ->
                            "Blockiert 18+-Seiten, Apps & Deinstallation"
                    },
                    color = ShieldColors.TextSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(18.dp))

                // 3-Column Metrics Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatTile(
                        icon = Icons.Rounded.Block,
                        tint = ShieldColors.Crimson,
                        value = state.blockedAttemptsTotal.toString(),
                        label = "Blockiert",
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        icon = Icons.Rounded.Apps,
                        tint = ShieldColors.Sky,
                        value = state.blockedPackages.size.toString(),
                        label = "Apps",
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        icon = Icons.Rounded.Timer,
                        tint = ShieldColors.Amber,
                        value = "${state.holdDurationSeconds / 60}m",
                        label = "Haltezeit",
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Primary CTA
                if (!active) {
                    Button(
                        onClick = onActivateProtection,
                        colors = ButtonDefaults.buttonColors(containerColor = ShieldColors.Emerald),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = Color(0xFF03140E),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Schutz jetzt aktivieren",
                            color = Color(0xFF03140E),
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                } else if (state.isHardcoreTimedLockActive) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(ShieldColors.AmberSoft)
                            .border(1.dp, ShieldColors.Amber.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                            .padding(vertical = 12.dp, horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "AUSSCHALT-KNOPF GESPERRT",
                                color = ShieldColors.Amber,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.sp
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
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .border(1.dp, ShieldColors.Crimson.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LockOpen,
                            contentDescription = null,
                            tint = ShieldColors.Crimson,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Entsperren (${state.holdDurationSeconds / 60} Min. halten)",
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
                        .clip(RoundedCornerShape(16.dp))
                        .background(ShieldColors.Surface)
                        .border(1.dp, ShieldColors.Border, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ShieldColors.CrimsonSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = ShieldColors.Crimson,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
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
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // System Permissions Grouped Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(ShieldColors.Surface)
                    .border(1.dp, ShieldColors.Border, RoundedCornerShape(22.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "System-Schutzmodule",
                            color = ShieldColors.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$readyCount von 4 Modulen eingerichtet",
                            color = if (readyCount == 4) ShieldColors.Emerald else ShieldColors.TextMuted,
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        text = "$readyCount/4",
                        color = if (readyCount == 4) ShieldColors.Emerald else ShieldColors.Amber,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                }

                LinearProgressIndicator(
                    progress = { readyCount / 4f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(5.dp)
                        .clip(CircleShape),
                    color = if (readyCount == 4) ShieldColors.Emerald else ShieldColors.Amber,
                    trackColor = ShieldColors.SurfaceElevated,
                    strokeCap = StrokeCap.Round
                )

                Spacer(modifier = Modifier.height(8.dp))

                PermissionListRow(
                    icon = Icons.Rounded.Security,
                    title = "Bedienungshilfen",
                    subtitle = "App-Blocker, Browser-Filter & Aktive-Apps-Sperre",
                    granted = permissions.accessibilityEnabled,
                    onAction = onOpenAccessibility
                )
                HorizontalDivider(color = ShieldColors.Border, modifier = Modifier.padding(horizontal = 16.dp))
                PermissionListRow(
                    icon = Icons.Rounded.VpnLock,
                    title = "Lokales 18+-DNS-VPN",
                    subtitle = if (state.isVpnRunning) "Filtert Domains systemweit"
                    else "18+-Schutz für alle Apps & Browser",
                    granted = permissions.vpnPrepared && (!state.isProtectionActive || state.isVpnRunning),
                    onAction = onRequestVpn
                )
                HorizontalDivider(color = ShieldColors.Border, modifier = Modifier.padding(horizontal = 16.dp))
                PermissionListRow(
                    icon = Icons.Rounded.AdminPanelSettings,
                    title = "Geräte-Admin",
                    subtitle = "Dauerhafter Deinstallationsschutz",
                    granted = permissions.deviceAdminEnabled,
                    onAction = onRequestDeviceAdmin
                )
                HorizontalDivider(color = ShieldColors.Border, modifier = Modifier.padding(horizontal = 16.dp))
                PermissionListRow(
                    icon = Icons.Rounded.BatterySaver,
                    title = "Akku-Optimierung aus",
                    subtitle = "Hält Schutz nach Neustarts aktiv",
                    granted = permissions.batteryOptimizationIgnored,
                    onAction = onRequestBatteryWhitelist
                )
                Spacer(modifier = Modifier.height(4.dp))
            }
        }

        // In-app Auto-Update card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(ShieldColors.Surface)
                    .border(1.dp, ShieldColors.Border, RoundedCornerShape(20.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(ShieldColors.SkySoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = ShieldColors.Sky,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "App-Updates · v$appVersion",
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
                    Button(
                        onClick = onCheckForUpdate,
                        enabled = !updateBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = ShieldColors.SurfaceElevated),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (updateBusy) "Lädt..." else "Prüfen",
                            color = ShieldColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (updateProgress != null && updateProgress in 0..100) {
                    LinearProgressIndicator(
                        progress = { updateProgress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = ShieldColors.Emerald,
                        trackColor = ShieldColors.SurfaceElevated,
                        strokeCap = StrokeCap.Round
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(10.dp)) }
    }
}

@Composable
private fun StatTile(
    icon: ImageVector,
    tint: Color,
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(ShieldColors.Background.copy(alpha = 0.72f))
            .border(1.dp, ShieldColors.Border, RoundedCornerShape(16.dp))
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            color = ShieldColors.TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace
        )
        Text(
            text = label,
            color = ShieldColors.TextMuted,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun PermissionListRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(if (granted) ShieldColors.EmeraldSoft else ShieldColors.SurfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else icon,
                contentDescription = null,
                tint = if (granted) ShieldColors.Emerald else ShieldColors.TextSecondary,
                modifier = Modifier.size(20.dp)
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
                color = ShieldColors.TextMuted,
                fontSize = 11.5.sp,
                lineHeight = 15.sp
            )
        }
        if (!granted) {
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(containerColor = ShieldColors.Crimson),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("Einrichten", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        } else {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(ShieldColors.EmeraldSoft)
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "AKTIV",
                    color = ShieldColors.Emerald,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp
                )
            }
        }
    }
}
