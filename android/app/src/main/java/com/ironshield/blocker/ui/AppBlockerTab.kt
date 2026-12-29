package com.ironshield.blocker.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ironshield.blocker.data.ShieldState
import com.ironshield.blocker.ui.theme.ShieldColors
import com.ironshield.blocker.util.AppCategory
import com.ironshield.blocker.util.InstalledAppInfo
import com.ironshield.blocker.util.SystemGuardUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class AppFilterChip(val label: String) {
    ALL("Alle"),
    BLOCKED("Gesperrt"),
    SOCIAL("Social"),
    BROWSER("Browser")
}

@Composable
fun AppBlockerTab(
    state: ShieldState,
    onBlockApp: (String) -> Unit,
    onUnblockAppAttempt: (String) -> Unit,
    onStartAppPass: (String) -> Unit
) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(AppFilterChip.ALL) }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            SystemGuardUtils.loadLaunchableApps(context)
        }
        loading = false
    }

    val filteredApps = remember(apps, searchQuery, selectedFilter, state.blockedPackages) {
        apps.filter { app ->
            val matchesQuery = searchQuery.isBlank() ||
                app.label.contains(searchQuery, ignoreCase = true) ||
                app.packageName.contains(searchQuery, ignoreCase = true)

            val matchesChip = when (selectedFilter) {
                AppFilterChip.ALL -> true
                AppFilterChip.BLOCKED -> app.packageName in state.blockedPackages
                AppFilterChip.SOCIAL -> app.category == AppCategory.SOCIAL
                AppFilterChip.BROWSER -> app.category == AppCategory.BROWSER
            }
            matchesQuery && matchesChip
        }.sortedByDescending { it.packageName in state.blockedPackages }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ShieldColors.Background)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "App-Blocker",
                    color = ShieldColors.TextPrimary,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.4).sp
                )
                Text(
                    text = "Jeweils 3 Min. freigeben · danach 1 Min. Pause (18+-Schutz bleibt immer an)",
                    color = ShieldColors.TextMuted,
                    fontSize = 11.5.sp
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(ShieldColors.CrimsonSoft)
                    .border(1.dp, ShieldColors.Crimson.copy(alpha = 0.4f), CircleShape)
                    .padding(horizontal = 11.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "${state.blockedPackages.size} gesperrt",
                    color = ShieldColors.Crimson,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("App suchen...", color = ShieldColors.TextMuted, fontSize = 13.5.sp) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = ShieldColors.TextMuted) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Löschen", tint = ShieldColors.TextMuted)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ShieldColors.Crimson,
                unfocusedBorderColor = ShieldColors.Border,
                focusedContainerColor = ShieldColors.Surface,
                unfocusedContainerColor = ShieldColors.Surface,
                focusedTextColor = ShieldColors.TextPrimary,
                unfocusedTextColor = ShieldColors.TextPrimary
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AppFilterChip.entries) { chip ->
                val countSuffix = if (chip == AppFilterChip.BLOCKED) " (${state.blockedPackages.size})" else ""
                FilterChip(
                    selected = selectedFilter == chip,
                    onClick = { selectedFilter = chip },
                    label = {
                        Text(
                            chip.label + countSuffix,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    shape = CircleShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ShieldColors.Crimson,
                        selectedLabelColor = Color.White,
                        containerColor = ShieldColors.Surface,
                        labelColor = ShieldColors.TextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selectedFilter == chip,
                        borderColor = ShieldColors.Border,
                        selectedBorderColor = ShieldColors.Crimson
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (loading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ShieldColors.Crimson, strokeWidth = 3.dp)
            }
        } else if (filteredApps.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Keine passenden Apps gefunden",
                    color = ShieldColors.TextMuted,
                    fontSize = 14.sp
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredApps, key = { it.packageName }) { app ->
                    val isBlocked = app.packageName in state.blockedPackages
                    val lockedForUnblock = isBlocked && state.isLockedForModifications
                    val passRemMs = state.appPassRemainingMs[app.packageName] ?: 0L
                    val cooldownRemMs = state.appCooldownRemainingMs[app.packageName] ?: 0L
                    AppItemRow(
                        app = app,
                        isBlocked = isBlocked,
                        lockedForUnblock = lockedForUnblock,
                        passRemainingMs = passRemMs,
                        cooldownRemainingMs = cooldownRemMs,
                        onStartPass = { onStartAppPass(app.packageName) },
                        onToggle = { wantBlock ->
                            if (wantBlock) onBlockApp(app.packageName)
                            else onUnblockAppAttempt(app.packageName)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AppItemRow(
    app: InstalledAppInfo,
    isBlocked: Boolean,
    lockedForUnblock: Boolean,
    passRemainingMs: Long,
    cooldownRemainingMs: Long,
    onStartPass: () -> Unit,
    onToggle: (Boolean) -> Unit
) {
    val iconBitmap = remember(app.packageName) {
        app.icon?.let { drawableToBitmap(it, 96) }?.asImageBitmap()
    }
    val hasActivePass = passRemainingMs > 0L
    val hasCooldown = !hasActivePass && cooldownRemainingMs > 0L

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                when {
                    hasActivePass -> ShieldColors.EmeraldSoft.copy(alpha = 0.55f)
                    isBlocked -> ShieldColors.CrimsonSoft.copy(alpha = 0.55f)
                    else -> ShieldColors.Surface
                }
            )
            .border(
                width = 1.dp,
                color = when {
                    hasActivePass -> ShieldColors.Emerald.copy(alpha = 0.55f)
                    isBlocked -> ShieldColors.Crimson.copy(alpha = 0.5f)
                    else -> ShieldColors.Border
                },
                shape = RoundedCornerShape(18.dp)
            )
            .clickable { onToggle(!isBlocked) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap,
                    contentDescription = app.label,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ShieldColors.SurfaceElevated),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Apps, contentDescription = null, tint = ShieldColors.TextSecondary)
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = app.label,
                        color = ShieldColors.TextPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (lockedForUnblock && !hasActivePass) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Gesperrt",
                            tint = ShieldColors.Amber,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                Text(
                    text = when {
                        hasActivePass -> "Frei · noch ${SystemGuardUtils.formatDurationHuman(passRemainingMs)}"
                        hasCooldown -> "Pause · noch ${SystemGuardUtils.formatDurationHuman(cooldownRemainingMs)}"
                        isBlocked -> "Gesperrt · ${app.packageName}"
                        else -> app.packageName
                    },
                    color = when {
                        hasActivePass -> ShieldColors.Emerald
                        hasCooldown -> ShieldColors.Amber
                        isBlocked -> ShieldColors.Crimson
                        else -> ShieldColors.TextMuted
                    },
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Switch(
                checked = isBlocked,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = ShieldColors.Crimson,
                    uncheckedThumbColor = ShieldColors.TextSecondary,
                    uncheckedTrackColor = ShieldColors.SurfaceElevated,
                    uncheckedBorderColor = ShieldColors.BorderStrong
                )
            )
        }

        if (isBlocked) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                when {
                    hasActivePass -> {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(ShieldColors.Emerald.copy(alpha = 0.2f))
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "Frei: ${SystemGuardUtils.formatDurationHuman(passRemainingMs)}",
                                color = ShieldColors.Emerald,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    hasCooldown -> {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(ShieldColors.AmberSoft)
                                .border(1.dp, ShieldColors.Amber.copy(alpha = 0.45f), CircleShape)
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "Pause: ${SystemGuardUtils.formatDurationHuman(cooldownRemainingMs)}",
                                color = ShieldColors.Amber,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    else -> {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(ShieldColors.EmeraldSoft)
                                .border(1.dp, ShieldColors.Emerald.copy(alpha = 0.55f), CircleShape)
                                .clickable { onStartPass() }
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "3 Min. freigeben",
                                color = ShieldColors.Emerald,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    drawable.setBounds(0, 0, sizePx, sizePx)
    drawable.draw(canvas)
    return bmp
}
