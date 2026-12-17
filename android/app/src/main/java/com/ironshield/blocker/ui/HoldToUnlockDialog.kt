package com.ironshield.blocker.ui

import android.app.Activity
import android.os.SystemClock
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.ironshield.blocker.blocker.HoldTimerController
import com.ironshield.blocker.ui.theme.ShieldColors
import kotlinx.coroutines.delay
import kotlin.math.hypot

/**
 * Full-screen strict 5+ Minute Continuous Hold-to-Unlock experience.
 * - Minimum 5 minutes (300s), configurable up to 30 minutes in Hardcore mode.
 * - Lifting finger, dragging outside the circle, switching apps, or locking screen
 *   IMMEDIATELY resets the timer to 00:00.
 * - Keeps screen awake while pressed so Android does not dim/sleep mid-hold.
 */
@Composable
fun HoldToUnlockDialog(
    requiredDurationSeconds: Int,
    actionDescription: String,
    onUnlockSuccess: () -> Unit,
    onDismiss: () -> Unit
) {
    val controller = remember(requiredDurationSeconds) {
        HoldTimerController(requiredDurationSeconds)
    }
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isHolding by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var remainingText by remember { mutableStateOf(controller.formattedRemaining()) }
    var promptText by remember { mutableStateOf(controller.motivationalPrompt()) }
    var resetReason by remember { mutableStateOf<String?>(null) }
    var resetCount by remember { mutableIntStateOf(0) }
    var lastHapticBucket by remember { mutableIntStateOf(0) }

    // Keep screen awake while this dialog is open
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Reset immediately if app loses focus / user switches apps / turns off screen
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                if (controller.isHolding) {
                    controller.onCancel("App verlassen oder Bildschirm gesperrt – Timer auf 00:00 zurückgesetzt!")
                    isHolding = false
                    progress = 0f
                    remainingText = controller.formattedRemaining()
                    promptText = controller.motivationalPrompt()
                    resetReason = controller.lastResetReason
                    resetCount = controller.resetCount
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // High-precision monotonic ticker while holding
    LaunchedEffect(isHolding) {
        while (isHolding && !controller.isCompleted) {
            val done = controller.onTick(SystemClock.elapsedRealtime())
            progress = controller.progress
            remainingText = controller.formattedRemaining()
            promptText = controller.motivationalPrompt()

            val bucket = (controller.currentElapsedMs / 30_000L).toInt()
            if (bucket > lastHapticBucket) {
                lastHapticBucket = bucket
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }

            if (done) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onUnlockSuccess()
                break
            }
            delay(50L)
        }
    }

    Dialog(
        onDismissRequest = {
            if (!isHolding) onDismiss()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !isHolding,
            dismissOnClickOutside = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF150912), ShieldColors.Background, ShieldColors.Background)
                    )
                )
                .padding(20.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "SCHUTZ ENTSPERREN",
                        color = ShieldColors.Crimson,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp
                    )
                    Text(
                        text = actionDescription,
                        color = ShieldColors.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(onClick = {
                    controller.onCancel("Abgebrochen")
                    onDismiss()
                }) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Abbrechen",
                        tint = ShieldColors.TextSecondary
                    )
                }
            }

            // Center Hold Circle & Timer
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = remainingText,
                    color = if (isHolding) ShieldColors.Crimson else ShieldColors.TextPrimary,
                    fontSize = 54.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = if (isHolding) {
                        "NICHT LOSLASSEN • ${(progress * 100).toInt()}%"
                    } else {
                        "Mindest-Haltezeit: ${requiredDurationSeconds / 60} Minuten am Stück"
                    },
                    color = if (isHolding) ShieldColors.Amber else ShieldColors.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Spacer(modifier = Modifier.height(34.dp))

                // Interactive Hold Button with Circular Progress Ring
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(240.dp)
                        .pointerInput(requiredDurationSeconds) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val center = Offset(size.width / 2f, size.height / 2f)
                                val maxRadius = (minOf(size.width, size.height) / 2f) * 1.05f

                                controller.onPressStart(SystemClock.elapsedRealtime())
                                isHolding = true
                                resetReason = null
                                lastHapticBucket = 0
                                progress = 0f
                                remainingText = controller.formattedRemaining()
                                promptText = controller.motivationalPrompt()
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)

                                var releasedReason: String? = null
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null || !change.pressed) {
                                        releasedReason =
                                            "Finger zu früh losgelassen – Timer sofort auf 00:00 zurückgesetzt!"
                                        break
                                    }
                                    val dist = hypot(
                                        change.position.x - center.x,
                                        change.position.y - center.y
                                    )
                                    if (dist > maxRadius) {
                                        releasedReason =
                                            "Finger hat den Knopf verlassen – Timer auf 00:00 zurückgesetzt!"
                                        break
                                    }
                                    if (controller.isCompleted) {
                                        break
                                    }
                                }

                                if (!controller.isCompleted) {
                                    controller.onCancel(
                                        releasedReason ?: "Halten unterbrochen – Timer zurückgesetzt!"
                                    )
                                    isHolding = false
                                    progress = 0f
                                    remainingText = controller.formattedRemaining()
                                    promptText = controller.motivationalPrompt()
                                    resetReason = controller.lastResetReason
                                    resetCount = controller.resetCount
                                }
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokePx = 14.dp.toPx()
                        val inset = strokePx / 2f
                        val arcSize = Size(size.width - strokePx, size.height - strokePx)

                        // Background track
                        drawArc(
                            color = ShieldColors.SurfaceElevated,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )

                        // Active sweep arc
                        drawArc(
                            color = if (progress > 0.85f) ShieldColors.Emerald else ShieldColors.Crimson,
                            startAngle = -90f,
                            sweepAngle = 360f * progress,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(184.dp)
                            .clip(CircleShape)
                            .background(
                                if (isHolding) ShieldColors.Crimson.copy(alpha = 0.25f)
                                else ShieldColors.Surface
                            )
                            .border(
                                width = 2.dp,
                                color = if (isHolding) ShieldColors.Crimson else ShieldColors.Border,
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.Fingerprint,
                                contentDescription = "Gedrückt halten",
                                tint = if (isHolding) ShieldColors.Crimson else ShieldColors.TextPrimary,
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (isHolding) "WEITER\nHALTEN" else "GEDRÜCKT\nHALTEN",
                                color = ShieldColors.TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))

                // Motivational reflection box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ShieldColors.Surface)
                        .border(1.dp, ShieldColors.Border, RoundedCornerShape(16.dp))
                        .padding(16.dp)
                ) {
                    Text(
                        text = promptText,
                        color = ShieldColors.TextSecondary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Instant reset feedback banner
                if (resetReason != null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ShieldColors.CrimsonDark.copy(alpha = 0.55f))
                            .border(1.dp, ShieldColors.Crimson, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = ShieldColors.Crimson,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "$resetReason (Versuch #$resetCount)",
                            color = ShieldColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Bottom safety hint
            Text(
                text = "Nach erfolgreichem Halten hast du 3 Minuten Zeit für Änderungen – danach sperrt sich Iron Shield automatisch wieder.",
                color = ShieldColors.TextMuted,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
            )
        }
    }
}
