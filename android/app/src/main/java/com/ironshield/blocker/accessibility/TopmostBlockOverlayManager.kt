package com.ironshield.blocker.accessibility

import android.accessibilityservice.AccessibilityService
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.ironshield.blocker.MainActivity
import com.ironshield.blocker.ui.QuoteRepository

/**
 * True topmost TYPE_ACCESSIBILITY_OVERLAY block screen that renders directly above
 * ALL apps, browsers (Chrome, Opera GX, Brave, Firefox, Samsung Internet), Recents,
 * and system dialogs with ZERO Background Activity Launch restrictions.
 *
 * Designed in Opal Focus frosted-glass style with ambient aurora blur, deep quotes,
 * smooth entrance animations, and a mandatory 10-second reflection lock.
 */
object TopmostBlockOverlayManager {

    private const val TAG = "TopmostBlockOverlay"
    private const val MANDATORY_PAUSE_MS = 10_000L

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var overlayView: View? = null

    @Volatile
    private var lockUntilElapsedMs: Long = 0L

    @Volatile
    private var tickerRunnable: Runnable? = null

    @Volatile
    private var currentAnimator: AnimatorSet? = null

    @Volatile
    private var breathAnimator: ValueAnimator? = null

    fun isShowing(): Boolean = overlayView != null

    fun isLockActive(): Boolean = SystemClock.elapsedRealtime() < lockUntilElapsedMs

    fun show(
        service: AccessibilityService,
        title: String,
        subtitle: String,
        detail: String
    ) {
        mainHandler.post {
            try {
                // If already showing an active lock overlay, do NOT reset the timer or duplicate it
                if (overlayView != null) {
                    if (isLockActive()) return@post
                    dismissInternal(service)
                }

                val wm = service.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@post
                val quote = QuoteRepository.nextQuote()
                lockUntilElapsedMs = SystemClock.elapsedRealtime() + MANDATORY_PAUSE_MS

                val root = buildOverlayView(
                    context = service,
                    title = title,
                    subtitle = subtitle,
                    detail = detail,
                    quote = quote,
                    onGoHome = {
                        if (!isLockActive()) {
                            dismissInternal(service)
                            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                        }
                    },
                    onOpenIronShield = {
                        if (!isLockActive()) {
                            dismissInternal(service)
                            try {
                                service.startActivity(
                                    Intent(service, MainActivity::class.java).apply {
                                        addFlags(
                                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                                Intent.FLAG_ACTIVITY_CLEAR_TOP
                                        )
                                    }
                                )
                            } catch (e: Exception) {
                                Log.w(TAG, "Failed to open MainActivity: ${e.message}")
                            }
                        }
                    }
                )

                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                        WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.CENTER
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }

                wm.addView(root, params)
                overlayView = root
                root.requestFocus()
            } catch (e: Exception) {
                Log.e(TAG, "Could not show TYPE_ACCESSIBILITY_OVERLAY: ${e.message}")
                lockUntilElapsedMs = 0L
            }
        }
    }

    fun dismissIfSafe(context: Context) {
        mainHandler.post { dismissInternal(context) }
    }

    private fun dismissInternal(context: Context) {
        tickerRunnable?.let { mainHandler.removeCallbacks(it) }
        tickerRunnable = null
        currentAnimator?.cancel()
        currentAnimator = null
        breathAnimator?.cancel()
        breathAnimator = null

        val view = overlayView ?: return
        overlayView = null
        lockUntilElapsedMs = 0L
        try {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            wm?.removeViewImmediate(view)
        } catch (_: Exception) {
        }
    }

    private fun dp(context: Context, value: Float): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            context.resources.displayMetrics
        ).toInt()

    private fun buildOverlayView(
        context: Context,
        title: String,
        subtitle: String,
        detail: String,
        quote: String,
        onGoHome: () -> Unit,
        onOpenIronShield: () -> Unit
    ): View {
        val root = object : FrameLayout(context) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                // Consume BACK / MENU / APP_SWITCH keys during the 10-second reflection lock
                if (isLockActive() &&
                    (event.keyCode == KeyEvent.KEYCODE_BACK ||
                        event.keyCode == KeyEvent.KEYCODE_APP_SWITCH ||
                        event.keyCode == KeyEvent.KEYCODE_MENU)
                ) {
                    return true
                }
                if (!isLockActive() && event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    onGoHome()
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            setBackgroundColor(Color.parseColor("#FA050507"))
            isFocusable = true
            isFocusableInTouchMode = true
            isClickable = true
            alpha = 0f
        }

        // 1. Ambient Opal Aurora Blur Background Layer
        val auroraView = OpalAuroraView(context).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRenderEffect(
                    RenderEffect.createBlurEffect(
                        90f,
                        90f,
                        Shader.TileMode.CLAMP
                    )
                )
            }
        }
        root.addView(
            auroraView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        val breath = ValueAnimator.ofFloat(0.92f, 1.12f).apply {
            duration = 3200L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                auroraView.pulse = it.animatedValue as Float
                auroraView.invalidate()
            }
            start()
        }
        breathAnimator = breath

        // 2. Centered Content Column
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(context, 24f), dp(context, 36f), dp(context, 24f), dp(context, 36f))
            translationY = dp(context, 28f).toFloat()
            alpha = 0f
        }

        // Countdown Progress Ring + Seconds
        val ringSize = dp(context, 134f)
        val ringContainer = FrameLayout(context)
        val ringView = CountdownRingView(context)
        val countdownText = TextView(context).apply {
            text = "10s"
            setTextColor(Color.parseColor("#F8FAFC"))
            textSize = 26f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        ringContainer.addView(
            ringView,
            FrameLayout.LayoutParams(ringSize, ringSize, Gravity.CENTER)
        )
        ringContainer.addView(
            countdownText,
            FrameLayout.LayoutParams(ringSize, ringSize, Gravity.CENTER)
        )
        content.addView(
            ringContainer,
            LinearLayout.LayoutParams(ringSize, ringSize).apply {
                bottomMargin = dp(context, 22f)
            }
        )

        // Opal Focus Pill Badge
        val badgeView = TextView(context).apply {
            text = "MOMENT DURCHATMEN"
            setTextColor(Color.parseColor("#A59BFF"))
            textSize = 11f
            letterSpacing = 0.14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(dp(context, 14f), dp(context, 6f), dp(context, 14f), dp(context, 6f))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 50f).toFloat()
                setColor(Color.parseColor("#2B8B7CFF"))
                setStroke(dp(context, 1f), Color.parseColor("#668B7CFF"))
            }
        }
        content.addView(
            badgeView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(context, 14f)
            }
        )

        // Title
        val titleView = TextView(context).apply {
            text = title
            setTextColor(Color.parseColor("#F8FAFC"))
            textSize = 25f
            letterSpacing = -0.02f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        content.addView(
            titleView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(context, 6f)
            }
        )

        // Subtitle
        val subtitleView = TextView(context).apply {
            text = subtitle
            setTextColor(Color.parseColor("#FB7185"))
            textSize = 14.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        content.addView(
            subtitleView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(context, 22f)
            }
        )

        // Frosted Crystalline Quote Card
        val quoteCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(context, 22f), dp(context, 22f), dp(context, 22f), dp(context, 22f))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.parseColor("#1DFFFFFF"),
                    Color.parseColor("#0DFFFFFF")
                )
            ).apply {
                cornerRadius = dp(context, 24f).toFloat()
                setStroke(dp(context, 1f), Color.parseColor("#38FFFFFF"))
            }
        }

        val quoteLabel = TextView(context).apply {
            text = "✦  FOKUS-GEDANKE"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 10.5f
            letterSpacing = 0.14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        quoteCard.addView(
            quoteLabel,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(context, 12f)
            }
        )

        val quoteView = TextView(context).apply {
            text = "„$quote“"
            setTextColor(Color.parseColor("#F8FAFC"))
            textSize = 17f
            setLineSpacing(dp(context, 5f).toFloat(), 1f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        quoteCard.addView(
            quoteView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(context, 14f)
            }
        )

        val divider = View(context).apply {
            setBackgroundColor(Color.parseColor("#22FFFFFF"))
        }
        quoteCard.addView(
            divider,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 1f)).apply {
                bottomMargin = dp(context, 12f)
            }
        )

        val detailView = TextView(context).apply {
            text = detail
            setTextColor(Color.parseColor("#A6B0C3"))
            textSize = 12.5f
            setLineSpacing(dp(context, 3f).toFloat(), 1f)
            gravity = Gravity.CENTER
        }
        quoteCard.addView(
            detailView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        content.addView(
            quoteCard,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(context, 28f)
            }
        )

        // Primary Locked Action Button
        val homeBtn = TextView(context).apply {
            text = "Bitte lesen (10s)"
            setTextColor(Color.parseColor("#6B7280"))
            textSize = 15.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
            isEnabled = false
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 18f).toFloat()
                setColor(Color.parseColor("#18FFFFFF"))
                setStroke(dp(context, 1f), Color.parseColor("#24FFFFFF"))
            }
            setOnClickListener { onGoHome() }
        }
        content.addView(
            homeBtn,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(context, 54f)
            ).apply {
                bottomMargin = dp(context, 10f)
            }
        )

        // Secondary Locked Button
        val openAppBtn = TextView(context).apply {
            text = "Noch 10s gesperrt"
            setTextColor(Color.parseColor("#6B7280"))
            textSize = 14.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            gravity = Gravity.CENTER
            isEnabled = false
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 18f).toFloat()
                setColor(Color.TRANSPARENT)
                setStroke(dp(context, 1f), Color.parseColor("#22FFFFFF"))
            }
            setOnClickListener { onOpenIronShield() }
        }
        content.addView(
            openAppBtn,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(context, 50f)
            )
        )

        root.addView(
            content,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )

        // Smooth Opal Blend-In Animation
        val rootFade = ObjectAnimator.ofFloat(root, View.ALPHA, 0f, 1f).apply {
            duration = 280L
            interpolator = DecelerateInterpolator()
        }
        val contentFade = ObjectAnimator.ofFloat(content, View.ALPHA, 0f, 1f).apply {
            duration = 460L
            startDelay = 60L
            interpolator = DecelerateInterpolator()
        }
        val contentSlide = ObjectAnimator.ofFloat(content, View.TRANSLATION_Y, dp(context, 28f).toFloat(), 0f).apply {
            duration = 480L
            startDelay = 60L
            interpolator = DecelerateInterpolator()
        }
        currentAnimator = AnimatorSet().apply {
            playTogether(rootFade, contentFade, contentSlide)
            start()
        }

        // Smooth 10-second countdown updater
        val tick = object : Runnable {
            override fun run() {
                if (overlayView == null) return
                val remMs = (lockUntilElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                val progress = ((MANDATORY_PAUSE_MS - remMs).toFloat() / MANDATORY_PAUSE_MS.toFloat()).coerceIn(0f, 1f)
                ringView.progress = progress
                ringView.invalidate()

                val remSec = ((remMs + 999L) / 1000L).toInt().coerceAtLeast(0)
                if (remMs > 0L) {
                    countdownText.text = "${remSec}s"
                    homeBtn.text = "Bitte lesen (${remSec}s)"
                    openAppBtn.text = "Noch ${remSec}s gesperrt"
                    mainHandler.postDelayed(this, 45L)
                } else {
                    countdownText.text = "✓"
                    countdownText.setTextColor(Color.parseColor("#34D399"))
                    badgeView.text = "FOKUS BEWAHRT"
                    badgeView.setTextColor(Color.parseColor("#34D399"))
                    badgeView.background = GradientDrawable().apply {
                        cornerRadius = dp(context, 50f).toFloat()
                        setColor(Color.parseColor("#2B34D399"))
                        setStroke(dp(context, 1f), Color.parseColor("#6634D399"))
                    }
                    homeBtn.isEnabled = true
                    homeBtn.text = "Zurück zum Startbildschirm"
                    homeBtn.setTextColor(Color.WHITE)
                    homeBtn.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    homeBtn.background = GradientDrawable(
                        GradientDrawable.Orientation.LEFT_RIGHT,
                        intArrayOf(
                            Color.parseColor("#8B7CFF"),
                            Color.parseColor("#6D5EF5")
                        )
                    ).apply {
                        cornerRadius = dp(context, 18f).toFloat()
                    }
                    openAppBtn.isEnabled = true
                    openAppBtn.text = "Iron Shield öffnen"
                    openAppBtn.setTextColor(Color.parseColor("#F8FAFC"))
                    openAppBtn.background = GradientDrawable().apply {
                        cornerRadius = dp(context, 18f).toFloat()
                        setColor(Color.parseColor("#12FFFFFF"))
                        setStroke(dp(context, 1f), Color.parseColor("#36FFFFFF"))
                    }
                }
            }
        }
        tickerRunnable = tick
        mainHandler.post(tick)

        return root
    }

    private class OpalAuroraView(context: Context) : View(context) {
        var pulse: Float = 1f
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            // Top Indigo Opal Orb
            val r1 = w * 0.62f * pulse
            paint.shader = RadialGradient(
                w * 0.48f,
                h * 0.22f,
                r1,
                intArrayOf(
                    Color.parseColor("#778B7CFF"),
                    Color.parseColor("#2238BDF8"),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(w * 0.48f, h * 0.22f, r1, paint)

            // Bottom Rose/Crimson Accent Orb
            val r2 = w * 0.52f * (2f - pulse * 0.85f)
            paint.shader = RadialGradient(
                w * 0.82f,
                h * 0.78f,
                r2,
                intArrayOf(
                    Color.parseColor("#44FB7185"),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(w * 0.82f, h * 0.78f, r2, paint)

            // Subtle Left Cyan Aurora Orb
            val r3 = w * 0.44f * pulse
            paint.shader = RadialGradient(
                w * 0.14f,
                h * 0.62f,
                r3,
                intArrayOf(
                    Color.parseColor("#3338BDF8"),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(w * 0.14f, h * 0.62f, r3, paint)
        }
    }

    private class CountdownRingView(context: Context) : View(context) {
        var progress: Float = 0f
        private val rect = RectF()
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            color = Color.parseColor("#22FFFFFF")
        }
        private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            val stroke = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                7f,
                resources.displayMetrics
            )
            trackPaint.strokeWidth = stroke
            arcPaint.strokeWidth = stroke
            val half = stroke / 2f + 4f
            rect.set(half, half, w - half, h - half)
            arcPaint.shader = SweepGradient(
                w / 2f,
                h / 2f,
                intArrayOf(
                    Color.parseColor("#8B7CFF"),
                    Color.parseColor("#38BDF8"),
                    Color.parseColor("#34D399"),
                    Color.parseColor("#8B7CFF")
                ),
                null
            )
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.drawArc(rect, -90f, 360f, false, trackPaint)
            canvas.drawArc(rect, -90f, 360f * progress, false, arcPaint)
        }
    }
}
