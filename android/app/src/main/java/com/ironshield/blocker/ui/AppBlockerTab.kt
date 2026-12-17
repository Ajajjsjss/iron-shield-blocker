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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
    SOCIAL("Social Media"),
    BROWSER("Browser")
}

@Composable
fun AppBlockerTab(
    state: ShieldState,
    onBlockApp: (String) -> Unit,
    onUnblockAppAttempt: (String) -> Unit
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

        Text(
            text = "Extra App-Blocker",
            color = ShieldColors.TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = "Hinzufügen geht sofort. Entsperren einer App erfordert bei aktivem Schutz den ${state.holdDurationSeconds / 60}-Minuten-Halteknopf.",
            color = ShieldColors.TextSecondary,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("App suchen (z. B. Instagram, Reddit, Chrome)...", fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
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
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AppFilterChip.entries) { chip ->
                val countSuffix = if (chip == AppFilterChip.BLOCKED) {
                    " (${state.blockedPackages.size})"
                } else ""
                FilterChip(
                    selected = selectedFilter == chip,
                    onClick = { selectedFilter = chip },
                    label = { Text(chip.label + countSuffix, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ShieldColors.Crimson,
                        selectedLabelColor = ShieldColors.TextPrimary,
                        containerColor = ShieldColors.Surface,
                        labelColor = ShieldColors.TextSecondary
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (loading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ShieldColors.Crimson)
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
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredApps, key = { it.packageName }) { app ->
                    val isBlocked = app.packageName in state.blockedPackages
                    val lockedForUnblock = isBlocked && state.isLockedForModifications
                    AppItemRow(
                        app = app,
                        isBlocked = isBlocked,
                        lockedForUnblock = lockedForUnblock,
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
    onToggle: (Boolean) -> Unit
) {
    val iconBitmap = remember(app.packageName) {
        app.icon?.let { drawableToBitmap(it, 96) }?.asImageBitmap()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ShieldColors.Surface)
            .border(
                width = 1.dp,
                color = if (isBlocked) ShieldColors.Crimson.copy(alpha = 0.55f) else ShieldColors.Border,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable { onToggle(!isBlocked) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (iconBitmap != null) {
            Image(
                bitmap = iconBitmap,
                contentDescription = app.label,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
        } else {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ShieldColors.SurfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Apps, contentDescription = null, tint = ShieldColors.TextSecondary)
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
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (lockedForUnblock) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Gesperrt",
                        tint = ShieldColors.Amber,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Text(
                text = if (isBlocked) "GESPERRT • ${app.packageName}" else app.packageName,
                color = if (isBlocked) ShieldColors.Crimson else ShieldColors.TextMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Switch(
            checked = isBlocked,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ShieldColors.TextPrimary,
                checkedTrackColor = ShieldColors.Crimson,
                uncheckedTrackColor = ShieldColors.SurfaceElevated
            )
        )
    }
}

private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    drawable.setBounds(0, 0, sizePx, sizePx)
    drawable.draw(canvas)
    return bmp
}
