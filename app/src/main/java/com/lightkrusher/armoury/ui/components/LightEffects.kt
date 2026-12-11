package com.lightkrusher.armoury.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.sin
import kotlin.random.Random

private data class EnergyParticle(
    val xRatio: Float,
    val speed: Float,
    val radius: Float,
    val phase: Float
)

@Composable
fun CyberLightParticles(
    primaryColor: Color,
    accentColor: Color,
    isBoosted: Boolean,
    modifier: Modifier = Modifier
) {
    val particles = remember {
        List(28) {
            EnergyParticle(
                xRatio = Random.nextFloat(),
                speed = 0.4f + Random.nextFloat() * 0.9f,
                radius = 2f + Random.nextFloat() * 4.5f,
                phase = Random.nextFloat() * 6.28f
            )
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "particles")
    val progress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isBoosted) 2600 else 5500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "particleProgress"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Garis grid tipis futuristik
        val gridStep = 90f
        var gx = 0f
        while (gx < w) {
            drawLine(
                color = primaryColor.copy(alpha = 0.06f),
                start = Offset(gx, 0f),
                end = Offset(gx, h),
                strokeWidth = 1f
            )
            gx += gridStep
        }

        // Partikel energi melayang ke atas
        particles.forEachIndexed { index, p ->
            val rawY = (1f - ((progress * p.speed + p.phase) % 1f)) * h
            val swayX = sin((progress * 6.28f + p.phase).toDouble()).toFloat() * 18f
            val px = (p.xRatio * w + swayX).coerceIn(0f, w)
            val particleColor = if (index % 3 == 0) accentColor else primaryColor

            // Cahaya halo luar
            drawCircle(
                color = particleColor.copy(alpha = if (isBoosted) 0.28f else 0.16f),
                radius = p.radius * 3.2f,
                center = Offset(px, rawY)
            )
            // Inti partikel terang
            drawCircle(
                color = particleColor.copy(alpha = 0.85f),
                radius = p.radius,
                center = Offset(px, rawY)
            )
        }
    }
}

@Composable
fun RogCyberContainer(
    primaryColor: Color,
    accentColor: Color,
    surfaceColor: Color,
    isBoosted: Boolean,
    cutSize: Dp = 14.dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "neonPulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isBoosted) 550 else 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    val shape = CutCornerShape(topStart = cutSize, bottomEnd = cutSize)

    Box(
        modifier = modifier
            .drawBehind {
                val strokePx = if (isBoosted) 6.dp.toPx() else 4.dp.toPx()
                val cutPx = cutSize.toPx()
                val path = Path().apply {
                    moveTo(cutPx, 0f)
                    lineTo(size.width, 0f)
                    lineTo(size.width, size.height - cutPx)
                    lineTo(size.width - cutPx, size.height)
                    lineTo(0f, size.height)
                    lineTo(0f, cutPx)
                    close()
                }
                drawPath(
                    path = path,
                    brush = Brush.linearGradient(
                        listOf(
                            primaryColor.copy(alpha = pulse * 0.55f),
                            accentColor.copy(alpha = pulse * 0.45f)
                        )
                    ),
                    style = Stroke(width = strokePx)
                )
            }
            .background(surfaceColor.copy(alpha = 0.92f), shape)
            .border(
                width = 1.5.dp,
                brush = Brush.linearGradient(
                    listOf(
                        primaryColor.copy(alpha = pulse),
                        accentColor.copy(alpha = pulse * 0.8f)
                    )
                ),
                shape = shape
            )
    ) {
        content()
    }
}

@Composable
fun rememberGyroParallax(): Pair<Float, Float> {
    val context = LocalContext.current
    var tiltX by remember { mutableFloatStateOf(0f) }
    var tiltY by remember { mutableFloatStateOf(0f) }

    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                event?.let {
                    tiltX = (it.values[0] * -1.8f).coerceIn(-16f, 16f)
                    tiltY = ((it.values[1] - 5f) * 1.5f).coerceIn(-16f, 16f)
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        accelerometer?.let {
            sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }
    return Pair(tiltX, tiltY)
}

fun Modifier.applyParallax25D(tiltX: Float, tiltY: Float): Modifier = this.graphicsLayer {
    translationX = tiltX
    translationY = tiltY
    rotationY = (tiltX * 0.35f).coerceIn(-8f, 8f)
    rotationX = (-tiltY * 0.35f).coerceIn(-8f, 8f)
    cameraDistance = 12f * density
}
