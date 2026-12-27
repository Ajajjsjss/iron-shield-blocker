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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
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
            containerColor = ShieldColors.SurfaceElevated,
            title = {
                Text(
                    text = "Hardcore-Sperre starten?",
                    color = ShieldColors.Amber,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Text(
                    text = "Iron Shield wird für ${preset.label} KOMPLETT unabschaltbar gesperrt.\n\n" +
                        "Während dieser Zeit ist sogar der 5-Minuten-Halteknopf deaktiviert und Datum/Uhrzeit-Änderungen werden blockiert.",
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
                    colors = ButtonDefaults.buttonColors(containerColor = ShieldColors.Amber),
                    shape = RoundedCornerShape(10.dp)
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
            Column {
                Text(
                    text = "Hardcore-Modus",
                    color = ShieldColors.TextPrimary,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.4).sp
                )
                Text(
                    text = "Maximale Disziplin durch höhere Haltezeit oder unabschaltbare Zeitsperre",
                    color = ShieldColors.TextMuted,
                    fontSize = 12.sp
                )
            }
        }

        if (state.isHardcoreTimedLockActive) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(ShieldColors.Amber.copy(alpha = 0.22f), ShieldColors.AmberSoft)
                            )
                        )
                        .border(1.5.dp, ShieldColors.Amber.copy(alpha = 0.75f), RoundedCornerShape(22.dp))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LockClock,
                        contentDescription = null,
                        tint = ShieldColors.Amber,
                        modifier = Modifier.size(30.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "ZEITSPERRE LÄUFT",
                        color = ShieldColors.Amber,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.2.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = SystemGuardUtils.formatDurationHuman(state.hardcoreRemainingMs),
                        color = ShieldColors.TextPrimary,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "Uhrzeit-Manipulation wird blockiert.",
                        color = ShieldColors.TextSecondary,
                        fontSize = 11.5.sp
                    )
                }
            }
        }

        // Hold Duration Segmented Selector
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(ShieldColors.Surface)
                    .border(1.dp, ShieldColors.Border, RoundedCornerShape(22.dp))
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
                            .background(ShieldColors.CrimsonSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Timer, contentDescription = null, tint = ShieldColors.Crimson, modifier = Modifier.size(20.dp))
                    }
                    Column {
                        Text(
                            text = "Halteknopf-Dauer",
                            color = ShieldColors.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Aktuell ${state.holdDurationSeconds / 60} Min. · Minimum 5 Min.",
                            color = ShieldColors.TextMuted,
                            fontSize = 12.sp
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ShieldColors.Background)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                                        else -> Color.Transparent
                                    }
                                )
                                .clickable(enabled = canSelect) { onSetHoldMinutes(mins) }
                                .padding(vertical = 11.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${mins}m",
                                color = when {
                                    selected -> Color.White
                                    canSelect -> ShieldColors.TextSecondary
                                    else -> ShieldColors.TextMuted.copy(alpha = 0.45f)
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }

        // Timed Lockout Grid
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(ShieldColors.Surface)
                    .border(1.dp, ShieldColors.Border, RoundedCornerShape(22.dp))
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
                            .background(ShieldColors.AmberSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = ShieldColors.Amber, modifier = Modifier.size(20.dp))
                    }
                    Column {
                        Text(
                            text = "Unabschaltbare Zeitsperre",
                            color = ShieldColors.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Sperrt sogar den 5-Minuten-Halteknopf",
                            color = ShieldColors.TextMuted,
                            fontSize = 12.sp
                        )
                    }
                }

                HARDCORE_PRESETS.chunked(2).forEach { rowPresets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowPresets.forEach { preset ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(ShieldColors.AmberSoft.copy(alpha = 0.65f))
                                    .border(1.dp, ShieldColors.Amber.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                    .clickable { pendingLockPreset = preset }
                                    .padding(vertical = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = preset.label,
                                    color = ShieldColors.Amber,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.5.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // Always-On VPN Hardening Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(ShieldColors.Surface)
                    .border(1.dp, ShieldColors.Border, RoundedCornerShape(22.dp))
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
                            .background(ShieldColors.EmeraldSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.VpnKey, contentDescription = null, tint = ShieldColors.Emerald, modifier = Modifier.size(20.dp))
                    }
                    Column {
                        Text(
                            text = "Immer aktives VPN",
                            color = ShieldColors.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Internet ohne 18+-Filter unmöglich machen",
                            color = ShieldColors.TextMuted,
                            fontSize = 12.sp
                        )
                    }
                }
                Button(
                    onClick = onOpenVpnSettings,
                    colors = ButtonDefaults.buttonColors(containerColor = ShieldColors.SurfaceElevated),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(
                        text = "VPN-Einstellungen öffnen",
                        color = ShieldColors.Emerald,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }
    }
}
