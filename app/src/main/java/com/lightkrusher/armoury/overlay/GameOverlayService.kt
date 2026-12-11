package com.lightkrusher.armoury.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.lightkrusher.armoury.ui.theme.ArmouryPrefs
import com.lightkrusher.armoury.utils.SystemEngine
import kotlin.math.abs

class GameOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private var floatingRoot: LinearLayout? = null
    private var crosshairView: CrosshairCanvasView? = null
    private var statusTextView: TextView? = null

    private var isExpanded = false
    private var crosshairMode = 0 // 0=OFF, 1=DOT, 2=CROSS, 3=CIRCLE
    private var glowColorInt = Color.RED

    private val handler = Handler(Looper.getMainLooper())
    private val telemetryRunnable = object : Runnable {
        override fun run() {
            // Ringan (1x per detik), tidak membebani GPU saat main game
            val stats = SystemEngine.getHardwareStats(this@GameOverlayService)
            statusTextView?.text = "⚡ ${stats.batteryTempCelsius}°C | RAM ${stats.ramUsedPercent}%"
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val preset = ArmouryPrefs.getTheme(this)
        glowColorInt = Color.argb(
            255,
            (preset.primaryGlow.red * 255).toInt(),
            (preset.primaryGlow.green * 255).toInt(),
            (preset.primaryGlow.blue * 255).toInt()
        )

        setupFloatingHud()
        handler.post(telemetryRunnable)
    }

    private fun startForegroundNotification() {
        val channelId = "light_armoury_hud"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "LIGHT ARMOURY HUD",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
                .setContentTitle("LIGHT ARMOURY")
                .setContentText("Tactical HUD Ready")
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
        val bgDrawable = GradientDrawable().apply {
            setColor(Color.parseColor("#E60B0B10"))
            cornerRadius = 20f
            setStroke(3, glowColorInt)
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bgDrawable
            setPadding(22, 14, 22, 14)
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val statusTv = TextView(this).apply {
            text = "⚡ ROG HUD"
            setTextColor(glowColorInt)
            textSize = 12f
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        statusTextView = statusTv
        headerRow.addView(statusTv)

        val menuLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, 14, 0, 4)
        }

        val btnBoost = TextView(this).apply {
            text = "🚀 BOOST RAM"
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding(6, 10, 6, 10)
            setOnClickListener {
                val freed = SystemEngine.boostMemoryAndSystem(
                    this@GameOverlayService,
                    ArmouryPrefs.isRootBoostEnabled(this@GameOverlayService)
                )
                Toast.makeText(this@GameOverlayService, "Boosted! +$freed MB", Toast.LENGTH_SHORT).show()
            }
        }

        val btnCrosshair = TextView(this).apply {
            text = "🎯 AIM: OFF"
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding(6, 10, 6, 10)
            setOnClickListener {
                crosshairMode = (crosshairMode + 1) % 4
                val label = when (crosshairMode) {
                    1 -> "DOT"
                    2 -> "CROSS"
                    3 -> "CIRCLE"
                    else -> "OFF"
                }
                text = "🎯 AIM: $label"
                updateCrosshair(crosshairMode)
            }
        }

        val btnClose = TextView(this).apply {
            text = "❌ CLOSE HUD"
            setTextColor(Color.parseColor("#FF5252"))
            textSize = 12f
            setPadding(6, 10, 6, 10)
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
            y = 120
        }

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
                    if (abs(event.rawX - initialTouchX) < 12 && abs(event.rawY - initialTouchY) < 12) {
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

    private fun updateCrosshair(mode: Int) {
        if (mode == 0) {
            crosshairView?.let {
                windowManager.removeView(it)
                crosshairView = null
            }
            return
        }

        if (crosshairView == null) {
            val view = CrosshairCanvasView(this, glowColorInt)
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            crosshairView = view
            windowManager.addView(view, params)
        }
        crosshairView?.setMode(mode)
    }

    override fun onDestroy() {
        handler.removeCallbacks(telemetryRunnable)
        floatingRoot?.let { windowManager.removeView(it) }
        crosshairView?.let { windowManager.removeView(it) }
        super.onDestroy()
    }

    private class CrosshairCanvasView(context: Context, private val primaryColor: Int) : View(context) {
        private var currentMode = 1

        private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
color = primaryColor
style = Paint.Style.STROKE
strokeWidth = 3.2f
}
private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
color = primaryColor
style = Paint.Style.FILL
}
fun setMode(mode: Int) {
currentMode = mode
invalidate()
}
override fun onDraw(canvas: Canvas) {
super.onDraw(canvas)
// Titik tengah absolut layar penuh (landscape & portrait)
val cx = width / 2f
val cy = height / 2f
when (currentMode) {
1 -> {
// DOT PRESISI
canvas.drawCircle(cx, cy, 7f, outlinePaint)
canvas.drawCircle(cx, cy, 5f, fillPaint)
}
2 -> {
// CROSS SNIPER (+)
val gap = 8f
val len = 22f
// Garis tepi hitam biar jelas di latar terang/gelap
canvas.drawLine(cx - len, cy, cx - gap, cy, outlinePaint)
canvas.drawLine(cx + gap, cy, cx + len, cy, outlinePaint)
canvas.drawLine(cx, cy - len, cx, cy - gap, outlinePaint)
canvas.drawLine(cx, cy + gap, cx, cy + len, outlinePaint)
// Garis inti warna neon
canvas.drawLine(cx - len, cy, cx - gap, cy, corePaint)
canvas.drawLine(cx + gap, cy, cx + len, cy, corePaint)
canvas.drawLine(cx, cy - len, cx, cy - gap, corePaint)
canvas.drawLine(cx, cy + gap, cx, cy + len, corePaint)
canvas.drawCircle(cx, cy, 2.5f, fillPaint)
}
3 -> {
// CIRCLE TAKTIS
canvas.drawCircle(cx, cy, 20f, outlinePaint)
canvas.drawCircle(cx, cy, 20f, corePaint)
canvas.drawCircle(cx, cy, 4f, fillPaint)
}
}
}
}
}
