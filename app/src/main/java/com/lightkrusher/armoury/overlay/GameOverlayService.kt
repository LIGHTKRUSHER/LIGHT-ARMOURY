package com.lightkrusher.armoury.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Choreographer
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.lightkrusher.armoury.ui.theme.ArmouryPrefs
import com.lightkrusher.armoury.utils.SystemEngine

class GameOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private var floatingRoot: LinearLayout? = null
    private var crosshairView: View? = null
    private var fpsTextView: TextView? = null
    private var isExpanded = false
    private var isCrosshairOn = false
    private var isRunning = false

    private var frameCount = 0
    private var lastFpsTime = System.nanoTime()

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isRunning) return
            frameCount++
            val elapsedNs = frameTimeNanos - lastFpsTime
            if (elapsedNs >= 1_000_000_000L) {
                val fps = ((frameCount * 1_000_000_000L) / elapsedNs).toInt().coerceAtMost(144)
                fpsTextView?.text = "⚡ $fps FPS"
                frameCount = 0
                lastFpsTime = frameTimeNanos
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        setupFloatingHud()
        isRunning = true
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    private fun startForegroundNotification() {
        val channelId = "light_armoury_hud"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "LIGHT ARMOURY HUD",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
                .setContentTitle("LIGHT ARMOURY")
                .setContentText("Tactical HUD Active")
                .setSmallIcon(android.R.drawable.ic_media_play)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("LIGHT ARMOURY")
                .setSmallIcon(android.R.drawable.ic_media_play)
                .build()
        }
        startForeground(101, notification)
    }

    private fun setupFloatingHud() {
        val preset = ArmouryPrefs.getTheme(this)
        val glowColorInt = android.graphics.Color.argb(
            255,
            (preset.primaryGlow.red * 255).toInt(),
            (preset.primaryGlow.green * 255).toInt(),
            (preset.primaryGlow.blue * 255).toInt()
        )

        val bgDrawable = GradientDrawable().apply {
            setColor(Color.parseColor("#E60B0B10"))
            cornerRadius = 24f
            setStroke(3, glowColorInt)
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bgDrawable
            setPadding(24, 16, 24, 16)
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val fpsTv = TextView(this).apply {
            text = "⚡ 60 FPS"
            setTextColor(glowColorInt)
            textSize = 13f
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        fpsTextView = fpsTv
        headerRow.addView(fpsTv)

        val menuLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, 16, 0, 4)
        }

        val btnBoost = TextView(this).apply {
            text = "🚀 BOOST RAM"
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding(8, 12, 8, 12)
            setOnClickListener {
                val freed = SystemEngine.boostMemoryAndSystem(
                    this@GameOverlayService,
                    ArmouryPrefs.isRootBoostEnabled(this@GameOverlayService)
                )
                Toast.makeText(this@GameOverlayService, "Boosted! +$freed MB", Toast.LENGTH_SHORT).show()
            }
        }

        val btnCrosshair = TextView(this).apply {
            text = "🎯 CROSSHAIR: OFF"
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding(8, 12, 8, 12)
            setOnClickListener {
                isCrosshairOn = !isCrosshairOn
                text = if (isCrosshairOn) "🎯 CROSSHAIR: ON" else "🎯 CROSSHAIR: OFF"
                toggleCrosshair(isCrosshairOn, glowColorInt)
            }
        }

        val btnClose = TextView(this).apply {
            text = "❌ CLOSE HUD"
            setTextColor(Color.parseColor("#FF5252"))
            textSize = 12f
            setPadding(8, 12, 8, 12)
            setOnClickListener {
                stopSelf()
            }
        }

        menuLayout.addView(btnBoost)
        menuLayout.addView(btnCrosshair)
        menuLayout.addView(btnClose)

        container.addView(headerRow)
        container.addView(menuLayout)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 140
        }

        // Bisa digeser (drag) & diketuk untuk buka/tutup menu
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        headerRow.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager.updateViewLayout(container, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val dx = kotlin.math.abs(event.rawX - initialTouchX)
                    val dy = kotlin.math.abs(event.rawY - initialTouchY)
                    if (dx < 10 && dy < 10) {
                        isExpanded = !isExpanded
                        menuLayout.visibility = if (isExpanded) View.VISIBLE else View.GONE
                    }
                    true
                }
                else -> false
            }
        }

        floatingRoot = container
        windowManager.addView(container, params)
    }

    private fun toggleCrosshair(show: Boolean, colorInt: Int) {
        if (show) {
            if (crosshairView != null) return
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(colorInt)
                    setStroke(2, Color.WHITE)
                }
            }
            val params = WindowManager.LayoutParams(
                22,
                22,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER
            }
            crosshairView = dot
            windowManager.addView(dot, params)
        } else {
            crosshairView?.let {
                windowManager.removeView(it)
                crosshairView = null
            }
        }
    }

    override fun onDestroy() {
        isRunning = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        floatingRoot?.let { windowManager.removeView(it) }
        crosshairView?.let { windowManager.removeView(it) }
        super.onDestroy()
    }
}
