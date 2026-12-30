package com.ironshield.blocker.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ironshield.blocker.MainActivity
import com.ironshield.blocker.ui.theme.IronShieldTheme
import com.ironshield.blocker.ui.theme.ShieldColors
import kotlinx.coroutines.delay

/**
 * Opal Focus full-screen block intercept overlay with smooth fade-in animations,
 * motivational quotes, and a mandatory 10-second reflection lock before it can be closed.
 */
class BlockedOverlayActivity : ComponentActivity() {

    companion object {
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_SUBTITLE = "extra_subtitle"
        const val EXTRA_DETAIL = "extra_detail"
        private const val MANDATORY_PAUSE_MS = 10_000L
        private const val MANDATORY_PAUSE_SECONDS = 10

        @Volatile
        private var lockUntilElapsedMs: Long = 0L

        @Volatile
        private var activeSessionKey: Long = 0L

        @Volatile
        private var activeTitle: String = "Zugriff blockiert"

        @Volatile
        private var activeSubtitle: String = "Dieser Inhalt ist durch Iron Shield gesperrt."

        @Volatile
        private var activeDetail: String = "Bleib stark und fokussiert."

        @Volatile
        private var activeQuote: String = "Sei ein Mann – beherrsche deine Triebe, nicht andersherum."

        fun isLockActive(): Boolean {
            return android.os.SystemClock.elapsedRealtime() < lockUntilElapsedMs
        }

        fun getRemainingLockMs(): Long {
            return (lockUntilElapsedMs - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        }

        fun buildBringToFrontIntent(context: android.content.Context): Intent {
            return Intent(context, BlockedOverlayActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
                putExtra(EXTRA_TITLE, activeTitle)
                putExtra(EXTRA_SUBTITLE, activeSubtitle)
                putExtra(EXTRA_DETAIL, activeDetail)
            }
        }

        private val MOTIVATIONAL_QUOTES = listOf(
            "Sei ein Mann – beherrsche deine Triebe, nicht andersherum.",
            "Echte Stärke zeigt sich genau dann, wenn niemand zuschaut.",
            "Ein Mann mit Kontrolle über seinen Geist ist nicht aufzuhalten.",
            "Männlichkeit heißt Verantwortung. Übernimm sie jetzt.",
            "Steh für dich selbst ein. Kein kurzer Kick ist deine Selbstachtung wert.",
            "Werde der Mann, auf den du in 5 Jahren stolz sein kannst.",
            "Harte Entscheidungen heute bauen einen starken Mann morgen.",
            "Schwache geben dem Impuls nach. Starke ziehen durch.",
            "Schütze deinen Fokus, deine Energie und deine Disziplin.",
            "Kurz durchatmen. Du bist ein Mann mit Zielen – bleib auf Kurs.",
            "Jedes Nein zu Ablenkung ist ein Ja zu deiner Zukunft.",
            "In 10 Minuten wirst du stolz sein, dass du hier gestoppt hast."
        )
    }

    private var canDismissNow = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (canDismissNow && !isLockActive()) {
                        navigateToHome()
                    }
                    // Ignore Back press during the mandatory 10-second reflection pause
                }
            }
        )

        renderFromIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        renderFromIntent(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isLockActive()) {
            try {
                startActivity(buildBringToFrontIntent(this))
            } catch (_: Exception) {
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (isLockActive()) {
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                if (isLockActive()) {
                    try {
                        startActivity(buildBringToFrontIntent(this))
                    } catch (_: Exception) {
                    }
                }
            }, 90L)
        }
    }

    private fun navigateToHome() {
        lockUntilElapsedMs = 0L
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
        finish()
    }

    private fun renderFromIntent(intent: Intent?) {
        val nowElapsed = android.os.SystemClock.elapsedRealtime()
        val reusingExistingLock = nowElapsed < lockUntilElapsedMs

        if (!reusingExistingLock) {
            activeTitle = intent?.getStringExtra(EXTRA_TITLE) ?: "Zugriff blockiert"
            activeSubtitle = intent?.getStringExtra(EXTRA_SUBTITLE) ?: "Dieser Inhalt ist durch Iron Shield gesperrt."
            activeDetail = intent?.getStringExtra(EXTRA_DETAIL) ?: "Bleib stark und fokussiert."
            activeQuote = MOTIVATIONAL_QUOTES.random()
            activeSessionKey = System.nanoTime()
            lockUntilElapsedMs = nowElapsed + MANDATORY_PAUSE_MS
        }

        canDismissNow = !isLockActive()

        setContent {
            IronShieldTheme {
                OpalBlockedScreenContent(
                    sessionKey = activeSessionKey,
                    title = activeTitle,
                    subtitle = activeSubtitle,
                    detail = activeDetail,
                    quote = activeQuote,
                    pauseSeconds = MANDATORY_PAUSE_SECONDS,
                    onCanDismissChanged = { allowed -> canDismissNow = allowed },
                    onGoHome = {
                        if (canDismissNow && !isLockActive()) navigateToHome()
                    },
                    onOpenIronShield = {
                        if (canDismissNow && !isLockActive()) {
                            lockUntilElapsedMs = 0L
                            startActivity(
                                Intent(this, MainActivity::class.java).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                }
                            )
                            finish()
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun OpalBlockedScreenContent(
    sessionKey: Long,
    title: String,
    subtitle: String,
    detail: String,
    quote: String,
    pauseSeconds: Int,
    onCanDismissChanged: (Boolean) -> Unit,
    onGoHome: () -> Unit,
    onOpenIronShield: () -> Unit
) {
    var visible by remember(sessionKey) { mutableStateOf(false) }
    var remainingSeconds by remember(sessionKey) { mutableIntStateOf(pauseSeconds) }
    var elapsedMs by remember(sessionKey) { mutableLongStateOf(0L) }
    val totalMs = pauseSeconds * 1000L

    LaunchedEffect(sessionKey) {
        visible = true
        while (true) {
            val remMs = BlockedOverlayActivity.getRemainingLockMs()
            val nowElapsed = (totalMs - remMs).coerceIn(0L, totalMs)
            elapsedMs = nowElapsed
            val remSec = ((remMs + 999L) / 1000L).toInt().coerceAtLeast(0)
            remainingSeconds = remSec
            if (remMs <= 0L) {
                onCanDismissChanged(true)
                break
            } else {
                onCanDismissChanged(false)
            }
            delay(50L)
        }
    }

    val isUnlockedToClose = remainingSeconds == 0
    val ringProgress by animateFloatAsState(
        targetValue = (elapsedMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 120, easing = LinearEasing),
        label = "ringProgress"
    )

    val breathe = rememberInfiniteTransition(label = "opalBreathe")
    val orbScale by breathe.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orbScale"
    )
    val orbAlpha by breathe.animateFloat(
        initialValue = 0.22f,
        targetValue = 0.42f,
        animationSpec = infiniteRepeatable(
            animation = tween(3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orbAlpha"
    )

    val entryAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(550, easing = FastOutSlowInEasing),
        label = "entryAlpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ShieldColors.Background)
    ) {
        // Opal Aurora Ambient Background Glow
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .alpha(entryAlpha)
        ) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ShieldColors.OpalIndigo.copy(alpha = orbAlpha),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.24f),
                    radius = size.width * 0.72f * orbScale
                ),
                center = Offset(size.width * 0.5f, size.height * 0.24f),
                radius = size.width * 0.72f * orbScale
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ShieldColors.Crimson.copy(alpha = orbAlpha * 0.45f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.85f, size.height * 0.78f),
                    radius = size.width * 0.6f
                ),
                center = Offset(size.width * 0.85f, size.height * 0.78f),
                radius = size.width * 0.6f
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Focus Shield Ring + Countdown
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(500)) + slideInVertically(tween(550, easing = FastOutSlowInEasing)) { -28 }
            ) {
                Box(
                    modifier = Modifier.size(136.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokePx = 6.dp.toPx()
                        // Track
                        drawArc(
                            color = Color.White.copy(alpha = 0.09f),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                        // Progress arc
                        drawArc(
                            brush = Brush.sweepGradient(
                                listOf(
                                    ShieldColors.OpalIndigo,
                                    ShieldColors.OpalAurora,
                                    ShieldColors.Emerald,
                                    ShieldColors.OpalIndigo
                                )
                            ),
                            startAngle = -90f,
                            sweepAngle = 360f * ringProgress,
                            useCenter = false,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .scale(if (isUnlockedToClose) 1f else (0.97f + 0.03f * orbScale))
                            .clip(CircleShape)
                            .background(ShieldColors.Surface.copy(alpha = 0.85f))
                            .border(1.dp, ShieldColors.BorderStrong, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = isUnlockedToClose,
                            transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(200)) },
                            label = "centerIcon"
                        ) { done ->
                            if (done) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Bereit",
                                    tint = ShieldColors.Emerald,
                                    modifier = Modifier.size(44.dp)
                                )
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shield,
                                        contentDescription = "Blockiert",
                                        tint = ShieldColors.OpalIndigo,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Text(
                                        text = "${remainingSeconds}s",
                                        color = ShieldColors.TextPrimary,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(26.dp))

            // Title & Subtitle
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(650, delayMillis = 120)) + slideInVertically(tween(600, delayMillis = 120)) { 24 }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(ShieldColors.OpalIndigoSoft)
                            .border(1.dp, ShieldColors.OpalIndigo.copy(alpha = 0.4f), CircleShape)
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = if (isUnlockedToClose) "FOKUS BEWAHRT" else "MOMENT DURCHATMEN",
                            color = if (isUnlockedToClose) ShieldColors.Emerald else ShieldColors.OpalIndigo,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = title,
                        color = ShieldColors.TextPrimary,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = subtitle,
                        color = ShieldColors.Crimson,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Crystalline Motivation Card
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(750, delayMillis = 240)) + slideInVertically(tween(650, delayMillis = 240)) { 30 }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(ShieldColors.Surface.copy(alpha = 0.9f))
                        .border(1.dp, ShieldColors.BorderStrong, RoundedCornerShape(24.dp))
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = ShieldColors.OpalAurora,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "FOKUS-GEDANKE",
                            color = ShieldColors.OpalAurora,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp
                        )
                    }

                    Text(
                        text = "„$quote“",
                        color = ShieldColors.TextPrimary,
                        fontSize = 16.5.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(ShieldColors.Border)
                    )

                    Text(
                        text = detail,
                        color = ShieldColors.TextSecondary,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.height(30.dp))

            // Mandatory 10s Locked Action Buttons
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(800, delayMillis = 360)) + slideInVertically(tween(650, delayMillis = 360)) { 34 }
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onGoHome,
                        enabled = isUnlockedToClose,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ShieldColors.OpalIndigo,
                            contentColor = Color.White,
                            disabledContainerColor = ShieldColors.SurfaceElevated,
                            disabledContentColor = ShieldColors.TextMuted
                        ),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        if (!isUnlockedToClose) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Bitte lesen (${remainingSeconds}s)",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.Monospace
                            )
                        } else {
                            Text(
                                text = "Zurück zum Startbildschirm",
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenIronShield,
                        enabled = isUnlockedToClose,
                        shape = RoundedCornerShape(18.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (isUnlockedToClose) ShieldColors.BorderStrong else ShieldColors.Border
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Text(
                            text = if (isUnlockedToClose) "Iron Shield öffnen" else "Noch ${remainingSeconds}s gesperrt",
                            color = if (isUnlockedToClose) ShieldColors.TextPrimary else ShieldColors.TextMuted,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}
