package com.lightkrusher.armoury.overlay

import android.animation.ObjectAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.lightkrusher.armoury.ui.theme.ArmouryPrefs
import com.lightkrusher.armoury.utils.SystemEngine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class GameOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private var edgeHandleView: View? = null
    private var gameGeniePanel: View? = null
    private var introBannerView: View? = null
    private var miniInfoView: TextView? = null
    private var crosshairView: CrosshairCanvasView? = null

    private var isPanelOpen = false
    private var isMiniInfoOn = false
    private var isDndOn = false
    private var crosshairMode = 0 // 0=OFF, 1=DOT, 2=CROSS, 3=CIRCLE
    private var glowColorInt = Color.parseColor("#FF003C")
    private var accentColorInt = Color.parseColor("#FF5E00")

    private var telemetryText: TextView? = null
    private var modeTitleText: TextView? = null

    private val handler = Handler(Looper.getMainLooper())
    private val updateRunnable = object : Runnable {
        override fun run() {
            val stats = SystemEngine.getHardwareStats(this@GameOverlayService)
            val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            val batIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val batPct = batIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) ?: 100

            telemetryText?.text = "$timeStr  |  🔋 $batPct%  |  🌡️ ${stats.batteryTempCelsius}°C  |  RAM ${stats.ramUsedPercent}%"
            if (isMiniInfoOn) {
                miniInfoView?.text = "⚡ ${stats.batteryTempCelsius}°C | RAM ${stats.ramUsedPercent}%"
            }
            handler.postDelayed(this, 1500L)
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
        accentColorInt = Color.argb(
            255,
            (preset.accentGlow.red * 255).toInt(),
            (preset.accentGlow.green * 255).toInt(),
            (preset.accentGlow.blue * 255).toInt()
        )

        showInGameIntroBanner()
        setupEdgeHandle()
        handler.post(updateRunnable)
    }

    private fun startForegroundNotification() {
        val channelId = "light_armoury_genie"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "LIGHT Game Genie", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
                .setContentTitle("LIGHT ARMOURY")
                .setContentText("Game Genie Active")
                .setSmallIcon(android.R.drawable.ic_media_play)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this).setContentTitle("LIGHT ARMOURY").setSmallIcon(android.R.drawable.ic_media_play).build()
        }
        startForeground(101, notif)
    }

    // 1. INTRO BANNER TRANSPARAN DI ATAS GAME (3 DETIK LALU HILANG)
    private fun showInGameIntroBanner() {
        val banner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = SpaceshipDrawable(glowColorInt, Color.parseColor("#E60D0D12"), isTopBanner = true)
            setPadding(54, 18, 54, 22)
            alpha = 0f
            translationY = -120f
        }

        val title = TextView(this).apply {
            text = "⚡ LIGHT GAME GENIE // X-MODE ENGAGED"
            setTextColor(glowColorInt)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        val sub = TextView(this).apply {
            text = "GPU & Memory Optimized • Swipe left edge for tools"
            setTextColor(Color.LTGRAY)
            textSize = 10f
            gravity = Gravity.CENTER
        }
        banner.addView(title)
        banner.addView(sub)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 24
        }

        introBannerView = banner
        windowManager.addView(banner, params)

        // Animasi Slide-Down + Fade-In
        ObjectAnimator.ofFloat(banner, "translationY", -120f, 0f).setDuration(400).start()
        ObjectAnimator.ofFloat(banner, "alpha", 0f, 1f).setDuration(400).start()

        // Hilang otomatis setelah 3.2 detik
        handler.postDelayed({
            introBannerView?.let { v ->
                ObjectAnimator.ofFloat(v, "alpha", 1f, 0f).setDuration(350).start()
                handler.postDelayed({
                    try { windowManager.removeView(v) } catch (_: Exception) {}
                    introBannerView = null
                }, 360)
            }
        }, 3200L)
    }

    // 2. HANDLE CAHAYA TIPIS DI PINGGIR KIRI LAYAR (EDGE SWIPE / TAP)
    private fun setupEdgeHandle() {
        val handle = View(this).apply {
            background = GradientDrawable().apply {
                setColor(glowColorInt)
                cornerRadii = floatArrayOf(0f, 0f, 16f, 16f, 16f, 16f, 0f, 0f)
                setStroke(2, Color.WHITE)
            }
            alpha = 0.85f
        }

        val params = WindowManager.LayoutParams(
            18,
            150,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            x = 0
            y = 0
        }

        var startY = 0
        var touchY = 0f
        var touchX = 0f

        handle.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startY = params.y
                    touchY = event.rawY
                    touchX = event.rawX
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.y = startY + (event.rawY - touchY).toInt()
                    windowManager.updateViewLayout(handle, params)
                    // Jika digeser ke kanan > 35px, langsung buka Game Genie
                    if (event.rawX - touchX > 35f && !isPanelOpen) {
                        toggleGameGeniePanel(true)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (abs(event.rawY - touchY) < 15 && abs(event.rawX - touchX) < 15) {
                        toggleGameGeniePanel(!isPanelOpen)
                    }
                    true
                }
                else -> false
            }
        }

        edgeHandleView = handle
        windowManager.addView(handle, params)
    }

    // 3. KONSOL SPACESHIP GAME GENIE ROG
    private fun toggleGameGeniePanel(open: Boolean) {
        isPanelOpen = open
        if (!open) {
            gameGeniePanel?.let {
                try { windowManager.removeView(it) } catch (_: Exception) {}
                gameGeniePanel = null
            }
            return
        }
        if (gameGeniePanel != null) return

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = SpaceshipDrawable(glowColorInt, Color.parseColor("#EB0B0B10"), isTopBanner = false)
            setPadding(36, 20, 36, 24)
        }

        // Baris Header: X-MODE & Tombol Tutup
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val modeTv = TextView(this).apply {
            text = "⚡ X-MODE  •  GAME GENIE"
            setTextColor(glowColorInt)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(16, 4, 16, 4)
        }
        modeTitleText = modeTv
        topBar.addView(modeTv)
        root.addView(topBar)

        // Baris Telemetri (Jam, Baterai, Suhu, RAM)
        val infoTv = TextView(this).apply {
            text = "Loading telemetry..."
            setTextColor(Color.WHITE)
textSize = 11f
gravity = Gravity.CENTER
setPadding(0, 6, 0, 14)
}
telemetryText = infoTv
root.addView(infoTv)
// Grid 6 Tombol Fitur Cepat ala ROG Game Genie
val grid = GridLayout(this).apply {
columnCount = 3
rowCount = 2
}
grid.addView(createGenieTile("🚀", "Speed Up") {
val freed = SystemEngine.boostMemoryAndSystem(this, ArmouryPrefs.isRootBoostEnabled(this))
Toast.makeText(this, "Speed Up! +$freed MB Freed", Toast.LENGTH_SHORT).show()
})
grid.addView(createGenieTile("🎯", "Crosshair") {
crosshairMode = (crosshairMode + 1) % 4
val name = listOf("OFF", "DOT", "CROSS", "CIRCLE")[crosshairMode]
updateCrosshair(crosshairMode)
Toast.makeText(this, "Crosshair: $name", Toast.LENGTH_SHORT).show()
})
grid.addView(createGenieTile("📊", "Real-time") {
isMiniInfoOn = !isMiniInfoOn
toggleMiniInfo(isMiniInfoOn)
})
grid.addView(createGenieTile("🔕", "No Alerts") {
toggleDndMode()
})
grid.addView(createGenieTile("▼", "Minimize") {
toggleGameGeniePanel(false)
})
grid.addView(createGenieTile("✖", "Exit HUD") {
stopSelf()
})
root.addView(grid)
val params = WindowManager.LayoutParams(
WindowManager.LayoutParams.WRAP_CONTENT,
WindowManager.LayoutParams.WRAP_CONTENT,
overlayWindowType(),
WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
PixelFormat.TRANSLUCENT
).apply {
gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
y = 28
}
gameGeniePanel = root
windowManager.addView(root, params)
handler.post(updateRunnable)
}
private fun createGenieTile(iconEmoji: String, label: String, onClick: () -> Unit): LinearLayout {
return LinearLayout(this).apply {
orientation = LinearLayout.VERTICAL
gravity = Gravity.CENTER
background = GradientDrawable().apply {
setColor(Color.parseColor("#26FFFFFF"))
cornerRadius = 18f
setStroke(2, glowColorInt)
}
val lp = GridLayout.LayoutParams().apply {
width = 185
height = 125
setMargins(10, 8, 10, 8)
}
layoutParams = lp
setOnClickListener { onClick() }
addView(TextView(context).apply {
text = iconEmoji
textSize = 18f
gravity = Gravity.CENTER
})
addView(TextView(context).apply {
text = label
setTextColor(Color.WHITE)
textSize = 11f
typeface = Typeface.DEFAULT_BOLD
gravity = Gravity.CENTER
setPadding(0, 6, 0, 0)
})
}
}
private fun toggleMiniInfo(show: Boolean) {
if (!show) {
miniInfoView?.let {
try { windowManager.removeView(it) } catch (_: Exception) {}
miniInfoView = null
}
return
}
if (miniInfoView != null) return
val tv = TextView(this).apply {
text = "⚡ 36°C | RAM 45%"
setTextColor(glowColorInt)
textSize = 11f
typeface = Typeface.DEFAULT_BOLD
background = GradientDrawable().apply {
setColor(Color.parseColor("#CC0A0A0E"))
cornerRadius = 14f
setStroke(2, glowColorInt)
}
setPadding(18, 8, 18, 8)
}
val params = WindowManager.LayoutParams(
WindowManager.LayoutParams.WRAP_CONTENT,
WindowManager.LayoutParams.WRAP_CONTENT,
overlayWindowType(),
WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
PixelFormat.TRANSLUCENT
).apply {
gravity = Gravity.TOP or Gravity.START
x = 24
y = 24
}
miniInfoView = tv
windowManager.addView(tv, params)
}
private fun toggleDndMode() {
val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && nm.isNotificationPolicyAccessGranted) {
isDndOn = !isDndOn
nm.setInterruptionFilter(
if (isDndOn) NotificationManager.INTERRUPTION_FILTER_PRIORITY
else NotificationManager.INTERRUPTION_FILTER_ALL
)
Toast.makeText(this, if (isDndOn) "No Alerts: ON" else "No Alerts: OFF", Toast.LENGTH_SHORT).show()
} else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
startActivity(intent)
}
}
private fun updateCrosshair(mode: Int) {
if (mode == 0) {
crosshairView?.let {
try { windowManager.removeView(it) } catch (_: Exception) {}
crosshairView = null
}
return
}
if (crosshairView == null) {
val view = CrosshairCanvasView(this, glowColorInt)
val params = WindowManager.LayoutParams(
WindowManager.LayoutParams.MATCH_PARENT,
WindowManager.LayoutParams.MATCH_PARENT,
overlayWindowType(),
WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
PixelFormat.TRANSLUCENT
).apply {
if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
}
}
crosshairView = view
windowManager.addView(view, params)
}
crosshairView?.setMode(mode)
}
private fun overlayWindowType(): Int {
return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
else
@Suppress("DEPRECATION")
WindowManager.LayoutParams.TYPE_PHONE
}
    override fun onDestroy() {
        handler.removeCallbacks(updateRunnable)
        edgeHandleView?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        gameGeniePanel?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        introBannerView?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        miniInfoView?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        crosshairView?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        super.onDestroy()
    }
// Bentuk Trapesium Spaceship Khas ROG Game Genie
private class SpaceshipDrawable(
private val borderColor: Int,
private val bgColor: Int,
private val isTopBanner: Boolean
) : android.graphics.drawable.Drawable() {
private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor; style = Paint.Style.FILL }
private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
color = borderColor
style = Paint.Style.STROKE
strokeWidth = 4f
}
override fun draw(canvas: Canvas) {
val w = bounds.width().toFloat()
val h = bounds.height().toFloat()
val bevel = 36f
val path = Path().apply {
if (isTopBanner) {
moveTo(0f, 0f)
lineTo(w, 0f)
lineTo(w - bevel, h)
lineTo(bevel, h)
close()
} else {
moveTo(bevel, 0f)
lineTo(w - bevel, 0f)
lineTo(w, bevel)
lineTo(w, h)
lineTo(0f, h)
lineTo(0f, bevel)
close()
}
}
canvas.drawPath(path, fillPaint)
canvas.drawPath(path, strokePaint)
}
override fun setAlpha(alpha: Int) { fillPaint.alpha = alpha; strokePaint.alpha = alpha }
override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}
@Deprecated("Deprecated in Java")
override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
private class CrosshairCanvasView(context: Context, primaryColor: Int) : View(context) {
private var currentMode = 1
private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.STROKE; strokeWidth = 6f }
private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primaryColor; style = Paint.Style.STROKE; strokeWidth = 3.2f }
private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primaryColor; style = Paint.Style.FILL }
fun setMode(mode: Int) { currentMode = mode; invalidate() }
override fun onDraw(canvas: Canvas) {
super.onDraw(canvas)
val cx = width / 2f
val cy = height / 2f
when (currentMode) {
1 -> {
canvas.drawCircle(cx, cy, 7f, outlinePaint)
canvas.drawCircle(cx, cy, 5f, fillPaint)
}
2 -> {
val gap = 8f; val len = 22f
canvas.drawLine(cx - len, cy, cx - gap, cy, outlinePaint)
canvas.drawLine(cx + gap, cy, cx + len, cy, outlinePaint)
canvas.drawLine(cx, cy - len, cx, cy - gap, outlinePaint)
canvas.drawLine(cx, cy + gap, cx, cy + len, outlinePaint)
canvas.drawLine(cx - len, cy, cx - gap, cy, corePaint)
canvas.drawLine(cx + gap, cy, cx + len, cy, corePaint)
canvas.drawLine(cx, cy - len, cx, cy - gap, corePaint)
canvas.drawLine(cx, cy + gap, cx, cy + len, corePaint)
canvas.drawCircle(cx, cy, 2.5f, fillPaint)
}
3 -> {
canvas.drawCircle(cx, cy, 20f, outlinePaint)
canvas.drawCircle(cx, cy, 20f, corePaint)
canvas.drawCircle(cx, cy, 4f, fillPaint)
}
}
}
}
}
