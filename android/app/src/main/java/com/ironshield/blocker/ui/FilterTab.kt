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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "18+ Filter",
                        color = ShieldColors.TextPrimary,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.4).sp
                    )
                    Text(
                        text = "DNS-Schutz, Browser-Filter & eigene Regeln",
                        color = ShieldColors.TextMuted,
                        fontSize = 12.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(ShieldColors.EmeraldSoft)
                        .border(1.dp, ShieldColors.Emerald.copy(alpha = 0.4f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "${BlocklistEngine.totalBuiltInRuleCount()}+ Regeln",
                        color = ShieldColors.Emerald,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Grouped Protection Toggles Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(ShieldColors.Surface)
                    .border(1.dp, ShieldColors.Border, RoundedCornerShape(22.dp))
            ) {
                FilterSwitchRow(
                    icon = Icons.Rounded.Dns,
                    iconTint = ShieldColors.Emerald,
                    title = "18+-DNS-Filter (VPN)",
                    subtitle = "Blockiert Domains systemweit in allen Apps",
                    checked = state.isVpnFilterEnabled,
                    locked = state.isVpnFilterEnabled && state.isLockedForModifications,
                    onCheckedChange = onToggleVpnFilter
                )
                HorizontalDivider(color = ShieldColors.Border, modifier = Modifier.padding(horizontal = 16.dp))
                FilterSwitchRow(
                    icon = Icons.Rounded.Language,
                    iconTint = ShieldColors.Sky,
                    title = "Browser URL- & Keyword-Schutz",
                    subtitle = "Erkennt 18+-Seiten & Suchbegriffe live",
                    checked = state.isBrowserFilterEnabled,
                    locked = state.isBrowserFilterEnabled && state.isLockedForModifications,
                    onCheckedChange = onToggleBrowserFilter
                )
                HorizontalDivider(color = ShieldColors.Border, modifier = Modifier.padding(horizontal = 16.dp))
                FilterSwitchRow(
                    icon = Icons.Rounded.VisibilityOff,
                    iconTint = ShieldColors.Amber,
                    title = "Inkognito-Modus blockieren",
                    subtitle = "Schließt private Tabs in Browsern sofort",
                    checked = state.isBlockIncognitoEnabled,
                    locked = state.isBlockIncognitoEnabled && state.isLockedForModifications,
                    onCheckedChange = onToggleIncognito
                )
                HorizontalDivider(color = ShieldColors.Border, modifier = Modifier.padding(horizontal = 16.dp))
                FilterSwitchRow(
                    icon = Icons.Rounded.AdminPanelSettings,
                    iconTint = ShieldColors.Crimson,
                    title = "Deinstallations- & Admin-Schutz",
                    subtitle = "IMMER AN · sperrt Deinstallation & Aktive Apps",
                    checked = true,
                    locked = true,
                    onCheckedChange = onToggleTamperGuard
                )
            }
        }

        // Upstream Adult-Blocking DNS selector
        item {
            Text(
                text = "UPSTREAM 18+-DNS-SERVER",
                color = ShieldColors.TextMuted,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(top = 6.dp, start = 4.dp)
            )
        }

        items(UpstreamDnsProvider.entries.size) { index ->
            val provider = UpstreamDnsProvider.entries[index]
            val selected = state.upstreamDns == provider
            val isRecommended = provider == UpstreamDnsProvider.CLOUDFLARE_FAMILY
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (selected) ShieldColors.EmeraldSoft.copy(alpha = 0.55f) else ShieldColors.Surface)
                    .border(
                        width = 1.dp,
                        color = if (selected) ShieldColors.Emerald.copy(alpha = 0.7f) else ShieldColors.Border,
                        shape = RoundedCornerShape(18.dp)
                    )
                    .clickable { onSelectDnsProvider(provider) }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = if (selected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (selected) ShieldColors.Emerald else ShieldColors.TextMuted
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = provider.displayName,
                            color = ShieldColors.TextPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = provider.description,
                        color = ShieldColors.TextSecondary,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp
                    )
                    if (isRecommended) {
                        Spacer(modifier = Modifier.height(5.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(ShieldColors.Emerald.copy(alpha = 0.16f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "EMPFOHLEN · YT-KOMMENTARE FREI",
                                color = ShieldColors.Emerald,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }

        // Custom Blocked Domains
        item {
            Text(
                text = "EIGENE GESPERRTE WEBSITES",
                color = ShieldColors.TextMuted,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(top = 8.dp, start = 4.dp)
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
                    placeholder = { Text("z. B. beispiel.com", color = ShieldColors.TextMuted, fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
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
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(15.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Hinzufügen", tint = Color.White)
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

        // Custom Blocked Keywords / Word List
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, start = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "EIGENE WORT-BLOCKLISTE",
                    color = ShieldColors.TextMuted,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(ShieldColors.OpalIndigoSoft)
                        .border(1.dp, ShieldColors.OpalIndigo.copy(alpha = 0.45f), CircleShape)
                        .padding(horizontal = 9.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "${state.customKeywords.size} Wörter",
                        color = ShieldColors.OpalIndigo,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Text(
                text = "Einzeln eingeben oder ganze Liste einfügen (getrennt durch Komma, Semikolon oder Zeilenumbruch). Gesperrte Wörter bleiben dauerhaft aktiv.",
                color = ShieldColors.TextMuted,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                modifier = Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                OutlinedTextField(
                    value = keywordInput,
                    onValueChange = { keywordInput = it },
                    placeholder = {
                        Text(
                            "z. B. wort1, wort2, wort3\noder je eine Zeile...",
                            color = ShieldColors.TextMuted,
                            fontSize = 13.sp
                        )
                    },
                    minLines = 1,
                    maxLines = 4,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ShieldColors.OpalIndigo,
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
                        if (keywordInput.trim().length >= 2) {
                            onAddCustomKeyword(keywordInput)
                            keywordInput = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ShieldColors.OpalIndigo),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(15.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Wörter hinzufügen", tint = Color.White)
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

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun FilterSwitchRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    locked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconTint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(19.dp)
            )
        }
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
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = ShieldColors.Amber,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
            Text(
                text = subtitle,
                color = ShieldColors.TextMuted,
                fontSize = 11.5.sp,
                lineHeight = 15.sp
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = ShieldColors.Emerald,
                uncheckedThumbColor = ShieldColors.TextSecondary,
                uncheckedTrackColor = ShieldColors.SurfaceElevated,
                uncheckedBorderColor = ShieldColors.BorderStrong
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
            .clip(RoundedCornerShape(14.dp))
            .background(ShieldColors.Surface)
            .border(1.dp, ShieldColors.Border, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = text,
            color = ShieldColors.TextPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium
        )
        IconButton(onClick = onRemove) {
            Icon(
                imageVector = if (locked) Icons.Rounded.Lock else Icons.Rounded.Delete,
                contentDescription = "Entfernen",
                tint = if (locked) ShieldColors.Amber else ShieldColors.Crimson,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}
