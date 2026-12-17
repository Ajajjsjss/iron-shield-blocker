package com.ironshield.blocker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.LockClock
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ironshield.blocker.data.ShieldState
import com.ironshield.blocker.ui.theme.ShieldColors
import com.ironshield.blocker.util.SystemGuardUtils

private data class HardcoreDurationPreset(
    val label: String,
    val durationMs: Long
)

private val HARDCORE_PRESETS = listOf(
    HardcoreDurationPreset("1 Stunde", 1L * 3_600_000L),
    HardcoreDurationPreset("6 Stunden", 6L * 3_600_000L),
    HardcoreDurationPreset("12 Stunden", 12L * 3_600_000L),
    HardcoreDurationPreset("24 Stunden", 24L * 3_600_000L),
    HardcoreDurationPreset("3 Tage", 72L * 3_600_000L),
    HardcoreDurationPreset("7 Tage", 168L * 3_600_000L)
)

private val HOLD_MINUTE_OPTIONS = listOf(5, 10, 15, 20, 30)

@Composable
fun HardcoreTab(
    state: ShieldState,
    onSetHoldMinutes: (Int) -> Unit,
    onStartHardcoreTimedLock: (Long) -> Unit,
    onOpenVpnSettings: () -> Unit
) {
    var pendingLockPreset by remember { mutableStateOf<HardcoreDurationPreset?>(null) }

    if (pendingLockPreset != null) {
        val preset = pendingLockPreset!!
        AlertDialog(
            onDismissRequest = { pendingLockPreset = null },
            containerColor = ShieldColors.Surface,
            title = {
                Text(
                    text = "Hardcore-Zeitsperre starten?",
                    color = ShieldColors.Amber,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Text(
                    text = "Iron Shield wird für ${preset.label} KOMPLETT unabschaltbar gesperrt.\n\n" +
                        "Während dieser Zeit ist sogar der 5-Minuten-Halteknopf deaktiviert und Datum/Uhrzeit-Änderungen werden blockiert. Es gibt keinen vorzeitigen Abbruch.",
                    color = ShieldColors.TextPrimary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onStartHardcoreTimedLock(preset.durationMs)
                        pendingLockPreset = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ShieldColors.Amber)
                ) {
                    Text("Jetzt sperren", color = Color.Black, fontWeight = FontWeight.ExtraBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingLockPreset = null }) {
                    Text("Abbrechen", color = ShieldColors.TextSecondary)
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ShieldColors.Background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Hardcore-Modus",
                color = ShieldColors.TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "Erhöhe die Hürde gegen das Ausschalten: längere Haltezeit (min. 5 Min.) oder komplett unabschaltbare Zeitsperre.",
                color = ShieldColors.TextSecondary,
                fontSize = 12.sp
            )
        }

        // Active Hardcore Lockout Status
        if (state.isHardcoreTimedLockActive) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(ShieldColors.AmberDark.copy(alpha = 0.5f))
                        .border(1.5.dp, ShieldColors.Amber, RoundedCornerShape(18.dp))
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.LockClock,
                        contentDescription = null,
                        tint = ShieldColors.Amber
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "ZEITSPERRE LÄUFT – KEIN AUSSCHALTEN MÖGLICH",
                        color = ShieldColors.Amber,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = SystemGuardUtils.formatDurationHuman(state.hardcoreRemainingMs),
                        color = ShieldColors.TextPrimary,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "Uhrzeit-Manipulation wird durch den System-Uptime-Timer blockiert.",
                        color = ShieldColors.TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // Section 1: Continuous Hold Duration (Minimum 5 minutes enforced)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ShieldColors.Surface)
                    .border(1.dp, ShieldColors.Border, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Timer, contentDescription = null, tint = ShieldColors.Crimson)
                    Text(
                        text = "Halteknopf-Dauer (Minimum 5 Min.)",
                        color = ShieldColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "Aktuell eingestellt: ${state.holdDurationSeconds / 60} Minuten am Stück gedrückt halten. Bei aktivem Schutz kannst du die Zeit nur erhöhen, nicht verkürzen.",
                    color = ShieldColors.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HOLD_MINUTE_OPTIONS.forEach { mins ->
                        val selected = state.holdDurationSeconds == mins * 60
                        val canSelect = !state.isLockedForModifications || mins * 60 >= state.holdDurationSeconds
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    when {
                                        selected -> ShieldColors.Crimson
                                        canSelect -> ShieldColors.SurfaceElevated
                                        else -> ShieldColors.Background
                                    }
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) ShieldColors.Crimson else ShieldColors.Border,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable(enabled = canSelect) { onSetHoldMinutes(mins) }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${mins}m",
                                color = if (canSelect) ShieldColors.TextPrimary else ShieldColors.TextMuted,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }

        // Section 2: Unbreakable Timed Lockout
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ShieldColors.Surface)
                    .border(1.dp, ShieldColors.Border, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.LocalFireDepartment, contentDescription = null, tint = ShieldColors.Amber)
                    Text(
                        text = "Zeitlich komplett unabschaltbare Sperre",
                        color = ShieldColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "Sperrt sogar den 5-Minuten-Halteknopf bis zum Ablauf der Zeit. Ideal für kritische Abende, Wochenenden oder komplette Entzugsphasen.",
                    color = ShieldColors.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )

                HARDCORE_PRESETS.chunked(2).forEach { rowPresets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowPresets.forEach { preset ->
                            OutlinedButton(
                                onClick = { pendingLockPreset = preset },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Text(
                                    text = preset.label,
                                    color = ShieldColors.Amber,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section 3: Android Always-On VPN extra hardening tip
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ShieldColors.Surface)
                    .border(1.dp, ShieldColors.Border, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.VpnKey, contentDescription = null, tint = ShieldColors.Emerald)
                    Text(
                        text = "Profi-Tipp: Immer aktives VPN",
                        color = ShieldColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "Aktiviere in den Android VPN-Einstellungen bei IronShield zusätzlich „Immer aktives VPN“ und „Verbindungen ohne VPN blockieren“. Dann ist Internet ohne den 18+-Filter komplett unmöglich!",
                    color = ShieldColors.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Button(
                    onClick = onOpenVpnSettings,
                    colors = ButtonDefaults.buttonColors(containerColor = ShieldColors.SurfaceElevated),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Android VPN-Einstellungen öffnen",
                        color = ShieldColors.Emerald,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(20.dp)) }
    }
}
