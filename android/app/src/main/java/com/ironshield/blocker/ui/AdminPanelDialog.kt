package com.ironshield.blocker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ironshield.blocker.data.ShieldState
import com.ironshield.blocker.ui.theme.ShieldColors
import com.ironshield.blocker.util.PermissionStatus

/**
 * Diagnostic Admin Panel opened by triple-tapping the Shield icon.
 * Allows inspecting system status, restarting services, and toggling background services on/off.
 */
@Composable
fun AdminPanelDialog(
    state: ShieldState,
    permissions: PermissionStatus,
    appVersion: String,
    onPreviewBlockScreen: () -> Unit,
    onToggleBackgroundServices: (Boolean) -> Unit,
    onRestartBackgroundServices: () -> Unit,
    onCheckForUpdate: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF141522),
                            ShieldColors.Surface,
                            ShieldColors.Background
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.28f),
                            ShieldColors.OpalIndigo.copy(alpha = 0.22f),
                            Color.White.copy(alpha = 0.06f)
                        )
                    ),
                    shape = RoundedCornerShape(28.dp)
                )
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ShieldColors.OpalIndigoSoft)
                            .border(1.dp, ShieldColors.OpalIndigo.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AdminPanelSettings,
                            contentDescription = null,
                            tint = ShieldColors.OpalIndigo,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Admin-Panel",
                            color = ShieldColors.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Diagnose & Status · v$appVersion",
                            color = ShieldColors.TextMuted,
                            fontSize = 11.5.sp
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Schließen",
                        tint = ShieldColors.TextSecondary
                    )
                }
            }

            // Permanent Lock Notice
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ShieldColors.EmeraldSoft)
                    .border(1.dp, ShieldColors.Emerald.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = ShieldColors.Emerald,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Admin-Steuerung: Hintergrund-Dienste können hier ausgeschaltet und wieder eingeschaltet werden. Gesperrte Apps & Listen bleiben erhalten.",
                    color = ShieldColors.TextPrimary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }

            // System Status Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(ShieldColors.SurfaceElevated.copy(alpha = 0.72f))
                    .border(1.dp, ShieldColors.Border, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "SYSTEM-STATUS",
                    color = ShieldColors.TextMuted,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                AdminStatusRow("Bedienungshilfen", permissions.accessibilityEnabled)
                AdminStatusRow("Hintergrund-Dienste", state.areBackgroundServicesEnabled, inactiveLabel = "AUS")
                AdminStatusRow("Lokales 18+-DNS-VPN", permissions.vpnPrepared && state.isVpnRunning)
                AdminStatusRow("Geräte-Admin", permissions.deviceAdminEnabled)
                AdminStatusRow("Akku-Optimierung aus", permissions.batteryOptimizationIgnored)
                AdminStatusRow("Permanenter Lock", true)
            }

            // Stats Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(ShieldColors.SurfaceElevated.copy(alpha = 0.72f))
                    .border(1.dp, ShieldColors.Border, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "STATISTIK (NUR LESEN)",
                    color = ShieldColors.TextMuted,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                AdminMetricRow("Blockierte Versuche", state.blockedAttemptsTotal.toString())
                AdminMetricRow("Dauerhaft gesperrte Apps", state.blockedPackages.size.toString())
                AdminMetricRow("Eigene Domains", state.customDomains.size.toString())
                AdminMetricRow("Eigene Keywords", state.customKeywords.size.toString())
                AdminMetricRow("DNS-Anbieter", state.upstreamDns.primaryIp)
                if (state.lastBlockedItem.isNotEmpty()) {
                    HorizontalDivider(color = ShieldColors.Border)
                    Text(
                        text = "Zuletzt: ${state.lastBlockedItem}",
                        color = ShieldColors.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Safe Actions
            Button(
                onClick = {
                    onDismiss()
                    onPreviewBlockScreen()
                },
                colors = ButtonDefaults.buttonColors(containerColor = ShieldColors.OpalIndigo),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Visibility,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Sperrbildschirm testen (10s)",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            val bgEnabled = state.areBackgroundServicesEnabled
            OutlinedButton(
                onClick = {
                    onToggleBackgroundServices(!bgEnabled)
                },
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (bgEnabled) ShieldColors.Amber.copy(alpha = 0.65f) else ShieldColors.Emerald.copy(alpha = 0.65f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PowerSettingsNew,
                    contentDescription = null,
                    tint = if (bgEnabled) ShieldColors.Amber else ShieldColors.Emerald,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (bgEnabled) "Hintergrund-Dienste ausschalten" else "Hintergrund-Dienste einschalten",
                    color = if (bgEnabled) ShieldColors.Amber else ShieldColors.Emerald,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onRestartBackgroundServices()
                },
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, ShieldColors.Emerald.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = ShieldColors.Emerald,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Hintergrund-Dienste neu starten",
                    color = ShieldColors.Emerald,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onCheckForUpdate()
                },
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, ShieldColors.BorderStrong),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = ShieldColors.Sky,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Nach Updates suchen",
                    color = ShieldColors.TextPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun AdminStatusRow(label: String, ok: Boolean, inactiveLabel: String = "FEHLT") {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = ShieldColors.TextSecondary,
            fontSize = 13.sp
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .clip(CircleShape)
                .background(if (ok) ShieldColors.EmeraldSoft else ShieldColors.AmberSoft)
                .padding(horizontal = 9.dp, vertical = 3.dp)
        ) {
            Icon(
                imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                contentDescription = null,
                tint = if (ok) ShieldColors.Emerald else ShieldColors.Amber,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = if (ok) "AKTIV" else inactiveLabel,
                color = if (ok) ShieldColors.Emerald else ShieldColors.Amber,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp
            )
        }
    }
}

@Composable
private fun AdminMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = ShieldColors.TextSecondary,
            fontSize = 13.sp
        )
        Text(
            text = value,
            color = ShieldColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}
