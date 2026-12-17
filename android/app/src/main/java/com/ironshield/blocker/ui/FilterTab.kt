package com.ironshield.blocker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ironshield.blocker.blocker.BlocklistEngine
import com.ironshield.blocker.data.ShieldState
import com.ironshield.blocker.data.UpstreamDnsProvider
import com.ironshield.blocker.ui.theme.ShieldColors

@Composable
fun FilterTab(
    state: ShieldState,
    onToggleVpnFilter: (Boolean) -> Unit,
    onToggleBrowserFilter: (Boolean) -> Unit,
    onToggleIncognito: (Boolean) -> Unit,
    onToggleTamperGuard: (Boolean) -> Unit,
    onSelectDnsProvider: (UpstreamDnsProvider) -> Unit,
    onAddCustomDomain: (String) -> Unit,
    onRemoveCustomDomain: (String) -> Unit,
    onAddCustomKeyword: (String) -> Unit,
    onRemoveCustomKeyword: (String) -> Unit
) {
    var domainInput by remember { mutableStateOf("") }
    var keywordInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ShieldColors.Background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "18+-Filter & Schutzmodule",
                color = ShieldColors.TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "${BlocklistEngine.totalBuiltInRuleCount()}+ lokale 18+-Regeln + Upstream-DNS mit Millionen gesperrten Adult-Domains.",
                color = ShieldColors.TextSecondary,
                fontSize = 12.sp
            )
        }

        // Core toggles
        item {
            FilterToggleCard(
                title = "Systemweiter 18+-DNS-Filter (VPN)",
                subtitle = "Blockiert 18+-Domains in allen Apps & Browsern",
                checked = state.isVpnFilterEnabled,
                locked = state.isVpnFilterEnabled && state.isLockedForModifications,
                onCheckedChange = onToggleVpnFilter
            )
        }
        item {
            FilterToggleCard(
                title = "Browser URL- & Keyword-Schutz",
                subtitle = "Erkennt 18+-Webseiten und Suchbegriffe live im Browser",
                checked = state.isBrowserFilterEnabled,
                locked = state.isBrowserFilterEnabled && state.isLockedForModifications,
                onCheckedChange = onToggleBrowserFilter
            )
        }
        item {
            FilterToggleCard(
                title = "Inkognito- / Privaten Modus blockieren",
                subtitle = "Schließt Inkognito-Tabs in Chrome, Firefox, Brave & Co.",
                checked = state.isBlockIncognitoEnabled,
                locked = state.isBlockIncognitoEnabled && state.isLockedForModifications,
                onCheckedChange = onToggleIncognito
            )
        }
        item {
            FilterToggleCard(
                title = "Manipulations- & Deinstallationsschutz",
                subtitle = "Sperrt Deinstallation, App-Info, Stopp erzwingen & Admin-Entzug dauerhaft",
                checked = state.isTamperProtectionEnabled,
                locked = state.isTamperProtectionEnabled && !state.isTemporarilyUnlocked,
                onCheckedChange = onToggleTamperGuard
            )
        }

        // Upstream Adult-Blocking DNS selector
        item {
            Text(
                text = "UPSTREAM 18+-DNS-SERVER",
                color = ShieldColors.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        items(UpstreamDnsProvider.entries.size) { index ->
            val provider = UpstreamDnsProvider.entries[index]
            val selected = state.upstreamDns == provider
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ShieldColors.Surface)
                    .border(
                        width = 1.dp,
                        color = if (selected) ShieldColors.Emerald else ShieldColors.Border,
                        shape = RoundedCornerShape(14.dp)
                    )
                    .clickable { onSelectDnsProvider(provider) }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = if (selected) Icons.Default.RadioButtonChecked else Icons.Default.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (selected) ShieldColors.Emerald else ShieldColors.TextMuted
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = provider.displayName,
                        color = ShieldColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = provider.description,
                        color = ShieldColors.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }

        // Custom Blocked Domains
        item {
            Text(
                text = "EIGENE GESPERRTE WEBSITES",
                color = ShieldColors.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(top = 8.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = domainInput,
                    onValueChange = { domainInput = it },
                    placeholder = { Text("z. B. beispiel.com", fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ShieldColors.Crimson,
                        unfocusedBorderColor = ShieldColors.Border,
                        focusedContainerColor = ShieldColors.Surface,
                        unfocusedContainerColor = ShieldColors.Surface,
                        focusedTextColor = ShieldColors.TextPrimary,
                        unfocusedTextColor = ShieldColors.TextPrimary
                    ),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        if (domainInput.isNotBlank()) {
                            onAddCustomDomain(domainInput)
                            domainInput = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ShieldColors.Crimson),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Hinzufügen")
                }
            }
        }

        items(state.customDomains.sorted().size) { idx ->
            val domain = state.customDomains.sorted()[idx]
            CustomRuleRow(
                text = domain,
                locked = state.isLockedForModifications,
                onRemove = { onRemoveCustomDomain(domain) }
            )
        }

        // Custom Blocked Keywords
        item {
            Text(
                text = "EIGENE GESPERRTE SUCHBEGRIFFE",
                color = ShieldColors.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(top = 8.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = keywordInput,
                    onValueChange = { keywordInput = it },
                    placeholder = { Text("z. B. triggerwort (min. 3 Zeichen)", fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ShieldColors.Crimson,
                        unfocusedBorderColor = ShieldColors.Border,
                        focusedContainerColor = ShieldColors.Surface,
                        unfocusedContainerColor = ShieldColors.Surface,
                        focusedTextColor = ShieldColors.TextPrimary,
                        unfocusedTextColor = ShieldColors.TextPrimary
                    ),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        if (keywordInput.trim().length >= 3) {
                            onAddCustomKeyword(keywordInput)
                            keywordInput = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ShieldColors.Crimson),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Hinzufügen")
                }
            }
        }

        items(state.customKeywords.sorted().size) { idx ->
            val kw = state.customKeywords.sorted()[idx]
            CustomRuleRow(
                text = kw,
                locked = state.isLockedForModifications,
                onRemove = { onRemoveCustomKeyword(kw) }
            )
        }

        item { Spacer(modifier = Modifier.height(20.dp)) }
    }
}

@Composable
private fun FilterToggleCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    locked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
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
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    color = ShieldColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                if (locked) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = ShieldColors.Amber,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Text(
                text = subtitle,
                color = ShieldColors.TextSecondary,
                fontSize = 12.sp
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ShieldColors.TextPrimary,
                checkedTrackColor = ShieldColors.Emerald,
                uncheckedTrackColor = ShieldColors.SurfaceElevated
            )
        )
    }
}

@Composable
private fun CustomRuleRow(
    text: String,
    locked: Boolean,
    onRemove: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ShieldColors.Surface)
            .border(1.dp, ShieldColors.Border, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = text,
            color = ShieldColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
        IconButton(onClick = onRemove) {
            Icon(
                imageVector = if (locked) Icons.Default.Lock else Icons.Default.Delete,
                contentDescription = "Entfernen",
                tint = if (locked) ShieldColors.Amber else ShieldColors.Crimson
            )
        }
    }
}
