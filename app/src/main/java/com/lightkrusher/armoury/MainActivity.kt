package com.lightkrusher.armoury

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.lightkrusher.armoury.overlay.GameOverlayService
import com.lightkrusher.armoury.ui.components.*
import com.lightkrusher.armoury.ui.theme.ArmouryPrefs
import com.lightkrusher.armoury.ui.theme.LightAuraPreset
import com.lightkrusher.armoury.utils.AppEntry
import com.lightkrusher.armoury.utils.SystemEngine
import kotlinx.coroutines.delay
import java.util.Locale

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        val lang = ArmouryPrefs.getLanguage(newBase)
        val locale = Locale(lang)
        Locale.setDefault(locale)
        val config = Configuration(newBase.resources.configuration)
        config.setLocale(locale)
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            LightArmouryApp(
                onLanguageChanged = { recreate() }
            )
        }
    }
}

@Composable
fun LightArmouryApp(onLanguageChanged: () -> Unit) {
    val context = LocalContext.current
    var currentPreset by remember { mutableStateOf(ArmouryPrefs.getTheme(context)) }
    var currentLang by remember { mutableStateOf(ArmouryPrefs.getLanguage(context)) }
    var isBoosted by remember { mutableStateOf(false) }
    var rootEnabled by remember { mutableStateOf(ArmouryPrefs.isRootBoostEnabled(context)) }

    var showAppPicker by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var launchingApp by remember { mutableStateOf<AppEntry?>(null) }

    var allInstalledApps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    var savedPackages by remember { mutableStateOf(ArmouryPrefs.getSavedGames(context)) }
    var stats by remember { mutableStateOf(SystemEngine.getHardwareStats(context)) }

    val primaryGlow by animateColorAsState(
        targetValue = currentPreset.primaryGlow,
        animationSpec = tween(500),
        label = "primaryColor"
    )
    val accentGlow by animateColorAsState(
        targetValue = currentPreset.accentGlow,
        animationSpec = tween(500),
        label = "accentColor"
    )
    val bgColor by animateColorAsState(
        targetValue = currentPreset.background,
        animationSpec = tween(500),
        label = "bgColor"
    )

    LaunchedEffect(Unit) {
        val apps = SystemEngine.getAllInstalledApps(context)
        allInstalledApps = apps
        if (savedPackages.isEmpty()) {
            val autoGames = apps.filter { it.isGameCategory }.map { it.packageName }.toSet()
            if (autoGames.isNotEmpty()) {
                savedPackages = autoGames
                ArmouryPrefs.saveGames(context, autoGames)
            }
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            stats = SystemEngine.getHardwareStats(context)
            delay(2000L)
        }
    }

    // Eksekusi Animasi Intro ROG sebelum membuka game
    LaunchedEffect(launchingApp) {
        val target = launchingApp ?: return@LaunchedEffect
        delay(1650L)
        if (Settings.canDrawOverlays(context)) {
            val serviceIntent = Intent(context, GameOverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
        }
        val launchIntent = context.packageManager.getLaunchIntentForPackage(target.packageName)
        launchingApp = null
        if (launchIntent != null) {
            context.startActivity(launchIntent)
        }
    }

    val addedApps = remember(allInstalledApps, savedPackages) {
        allInstalledApps.filter { savedPackages.contains(it.packageName) }
    }

    val (tiltX, tiltY) = rememberGyroParallax()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        // Latar partikel cahaya & garis grid kokpit
        CyberLightParticles(
            primaryColor = primaryGlow,
            accentColor = accentGlow,
            isBoosted = isBoosted
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // 1. TOP HEADER BAR
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.sp
                    )
                    Text(
                        text = stringResource(R.string.subtitle),
                        color = primaryGlow,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        onClick = { showAppPicker = true },
                        modifier = Modifier
                            .size(40.dp)
                            .background(currentPreset.surface, CutCornerShape(8.dp))
                            .border(1.dp, primaryGlow, CutCornerShape(8.dp))
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add App", tint = primaryGlow, modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = { showSettings = true },
                        modifier = Modifier
                            .size(40.dp)
                            .background(currentPreset.surface, CutCornerShape(8.dp))
                            .border(1.dp, accentGlow, CutCornerShape(8.dp))
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings", tint = accentGlow, modifier = Modifier.size(20.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 2. TURBIN REAKTOR INTI ALA ROG / REDMAGIC + TELEMETRI
            RogCyberContainer(
                primaryColor = primaryGlow,
                accentColor = accentGlow,
                surfaceColor = currentPreset.surface,
                isBoosted = isBoosted,
                cutSize = 14.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .applyParallax25D(tiltX * 0.4f, tiltY * 0.4f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TelemetryItem(
                        label = "RAM LOAD",
                        value = "${stats.ramUsedPercent}%",
                        sub = "${stats.ramFreeMb} MB",
                        glowColor = primaryGlow
                    )

                    // Turbin Reaktor Berputar di Tengah
                    RogReactorCore(
                        primaryColor = primaryGlow,
                        accentColor = accentGlow,
isBoosted = isBoosted
)
TelemetryItem(
label = "THERMAL",
value = "${stats.batteryTempCelsius}°C",
sub = if (rootEnabled) "ROOT ON" else "NORMAL",
glowColor = accentGlow
)
}
}
Spacer(modifier = Modifier.height(12.dp))
// 3. TOMBOL X-MODE BOOST
Button(
onClick = {
isBoosted = !isBoosted
if (isBoosted) {
val freed = SystemEngine.boostMemoryAndSystem(context, rootEnabled)
Toast.makeText(
context,
context.getString(R.string.ram_cleaned, freed),
Toast.LENGTH_SHORT
).show()
} else if (rootEnabled) {
SystemEngine.resetRootGovernor()
}
},
colors = ButtonDefaults.buttonColors(
containerColor = if (isBoosted) primaryGlow else currentPreset.surface
),
shape = CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp),
modifier = Modifier
.fillMaxWidth()
.height(46.dp)
.border(
width = 1.5.dp,
brush = Brush.horizontalGradient(listOf(primaryGlow, accentGlow)),
shape = CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp)
)
) {
Icon(
imageVector = Icons.Default.Bolt,
contentDescription = null,
tint = if (isBoosted) Color.Black else primaryGlow
)
Spacer(modifier = Modifier.width(6.dp))
Text(
text = if (isBoosted) stringResource(R.string.boost_active) else stringResource(R.string.activate_boost),
color = if (isBoosted) Color.Black else Color.White,
fontSize = 13.sp,
fontWeight = FontWeight.ExtraBold,
letterSpacing = 1.5.sp
)
}
Spacer(modifier = Modifier.height(14.dp))
// 4. HEADER ARMOURY LIBRARY
Row(
modifier = Modifier.fillMaxWidth(),
horizontalArrangement = Arrangement.SpaceBetween,
verticalAlignment = Alignment.CenterVertically
) {
Text(
text = "ARMOURY LIBRARY (${addedApps.size})",
color = Color.White,
fontSize = 13.sp,
fontWeight = FontWeight.Bold,
letterSpacing = 1.2.sp
)
Text(
text = "+ ${stringResource(R.string.add_game)}",
color = accentGlow,
fontSize = 12.sp,
fontWeight = FontWeight.Bold,
modifier = Modifier.clickable { showAppPicker = true }
)
}
Spacer(modifier = Modifier.height(8.dp))
// 5. GRID KARTU GAME PROPORSIONAL (2 KOLOM RAPI, IKON UKURAN PAS)
if (addedApps.isEmpty()) {
Box(
modifier = Modifier
.fillMaxWidth()
.weight(1f),
contentAlignment = Alignment.Center
) {
Text(
text = stringResource(R.string.no_games),
color = Color.Gray,
fontSize = 13.sp,
textAlign = TextAlign.Center
)
}
} else {
LazyVerticalGrid(
columns = GridCells.Fixed(2),
horizontalArrangement = Arrangement.spacedBy(12.dp),
verticalArrangement = Arrangement.spacedBy(12.dp),
modifier = Modifier
.fillMaxWidth()
.weight(1f)
) {
items(addedApps, key = { it.packageName }) { app ->
CompactGameCard(
app = app,
primaryColor = primaryGlow,
accentColor = accentGlow,
surfaceColor = currentPreset.surface,
isBoosted = isBoosted,
onLaunch = {
launchingApp = app
},
onRemove = {
val updated = savedPackages - app.packageName
savedPackages = updated
ArmouryPrefs.saveGames(context, updated)
}
)
}
}
}
}
// ANIMASI INTRO KOKPIT ROG SAAT LAUNCH GAME
AnimatedVisibility(
visible = launchingApp != null,
enter = fadeIn(tween(200)),
exit = fadeOut(tween(200))
) {
launchingApp?.let { targetApp ->
RogLaunchIntroOverlay(
app = targetApp,
primaryColor = primaryGlow,
accentColor = accentGlow,
bgColor = bgColor
)
}
}
// DIALOG PEMILIH APLIKASI (+ ADD APP)
if (showAppPicker) {
AppPickerDialog(
allApps = allInstalledApps,
selectedPackages = savedPackages,
primaryColor = primaryGlow,
surfaceColor = currentPreset.surface,
onToggleApp = { pkg ->
val updated = if (savedPackages.contains(pkg)) {
savedPackages - pkg
} else {
savedPackages + pkg
}
savedPackages = updated
ArmouryPrefs.saveGames(context, updated)
},
onDismiss = { showAppPicker = false }
)
}
// DIALOG PENGATURAN
if (showSettings) {
SettingsDialog(
currentPreset = currentPreset,
currentLang = currentLang,
rootEnabled = rootEnabled,
onSelectPreset = { preset ->
currentPreset = preset
ArmouryPrefs.setTheme(context, preset)
},
onSelectLanguage = { lang ->
currentLang = lang
ArmouryPrefs.setLanguage(context, lang)
showSettings = false
onLanguageChanged()
},
onToggleRoot = { enabled ->
rootEnabled = enabled
ArmouryPrefs.setRootBoostEnabled(context, enabled)
},
onDismiss = { showSettings = false }
)
}
}
}
@Composable
fun RogReactorCore(
primaryColor: Color,
accentColor: Color,
isBoosted: Boolean
) {
val infiniteTransition = rememberInfiniteTransition(label = "reactor")
val angle by infiniteTransition.animateFloat(
initialValue = 0f,
targetValue = 360f,
animationSpec = infiniteRepeatable(
animation = tween(durationMillis = if (isBoosted) 1400 else 4500, easing = LinearEasing),
repeatMode = RepeatMode.Restart
),
label = "spinAngle"
)
Box(
modifier = Modifier.size(74.dp),
contentAlignment = Alignment.Center
) {
Canvas(modifier = Modifier.fillMaxSize().rotate(angle)) {
val r = size.minDimension / 2f
drawCircle(
color = primaryColor.copy(alpha = 0.25f),
radius = r,
style = Stroke(width = 4f)
)
// 3 Bilah Turbin ROG
for (i in 0 until 3) {
drawArc(
color = if (i == 0) accentColor else primaryColor,
startAngle = i * 120f,
sweepAngle = 70f,
useCenter = false,
style = Stroke(width = 6f, cap = StrokeCap.Round)
)
}
}
// Logo Mata Cyber-ROG Mini di Tengah Turbin
Canvas(modifier = Modifier.size(34.dp)) {
val w = size.width
val h = size.height
val eyePath = Path().apply {
moveTo(w * 0.1f, h * 0.6f)
lineTo(w * 0.85f, h * 0.22f)
lineTo(w * 0.95f, h * 0.45f)
lineTo(w * 0.72f, h * 0.75f)
lineTo(w * 0.35f, h * 0.78f)
close()
}
drawPath(path = eyePath, color = primaryColor)
}
}
}
@Composable
fun RogLaunchIntroOverlay(
app: AppEntry,
primaryColor: Color,
accentColor: Color,
bgColor: Color
) {
val animProgress = remember { Animatable(0f) }
LaunchedEffect(Unit) {
animProgress.animateTo(
targetValue = 1f,
animationSpec = tween(durationMillis = 1500, easing = FastOutSlowInEasing)
)
}
val p = animProgress.value
val iconBitmap = remember(app.packageName) {
app.icon.toBitmap(120, 120).asImageBitmap()
}
Box(
modifier = Modifier
.fillMaxSize()
.background(bgColor.copy(alpha = 0.97f)),
contentAlignment = Alignment.Center
) {
// Cincin Gelombang Cahaya Mengembang
Canvas(modifier = Modifier.fillMaxSize()) {
val center = Offset(size.width / 2f, size.height / 2f)
val maxR = size.minDimension * 0.55f
drawCircle(
color = primaryColor.copy(alpha = (1f - p) * 0.5f),
radius = maxR * p,
center = center,
style = Stroke(width = 8f)
)
drawCircle(
color = accentColor.copy(alpha = 0.35f),
radius = maxR * 0.68f,
center = center,
style = Stroke(width = 3f)
)
// Garis Sayap Horizontal Neon
val lineSpan = (size.width * 0.44f) * p
drawLine(
brush = Brush.horizontalGradient(listOf(Color.Transparent, primaryColor, accentColor)),
start = Offset(center.x - lineSpan, center.y),
end = Offset(center.x + lineSpan, center.y),
strokeWidth = 4f
)
}
Column(
horizontalAlignment = Alignment.CenterHorizontally,
verticalArrangement = Arrangement.spacedBy(16.dp),
modifier = Modifier.padding(24.dp)
) {
Text(
text = "REPUBLIC OF LIGHT // ARMOURY",
color = primaryColor,
fontSize = 12.sp,
fontWeight = FontWeight.ExtraBold,
letterSpacing = 2.5.sp
)
// Ikon Game yang Akan Dibuka
Box(
modifier = Modifier
.size(76.dp)
.clip(RoundedCornerShape(18.dp))
.border(2.dp, accentColor, RoundedCornerShape(18.dp))
.background(Color.Black)
) {
Image(
bitmap = iconBitmap,
contentDescription = app.appName,
modifier = Modifier.fillMaxSize()
)
}
Text(
text = app.appName.uppercase(),
color = Color.White,
fontSize = 18.sp,
fontWeight = FontWeight.ExtraBold,
letterSpacing = 1.5.sp
)
// Progress Bar Pembukaan Kokpit
Column(
horizontalAlignment = Alignment.CenterHorizontally,
modifier = Modifier.width(230.dp)
) {
LinearProgressIndicator(
progress = { p },
color = primaryColor,
trackColor = Color.DarkGray,
modifier = Modifier
.fillMaxWidth()
.height(5.dp)
.clip(RoundedCornerShape(4.dp))
)
Spacer(modifier = Modifier.height(6.dp))
Text(
text = "ENGAGING X-MODE... ${(p * 100).toInt()}%",
color = accentColor,
fontSize = 10.sp,
fontWeight = FontWeight.Bold,
letterSpacing = 1.2.sp
)
}
}
}
}
@Composable
fun TelemetryItem(label: String, value: String, sub: String, glowColor: Color) {
Column(horizontalAlignment = Alignment.CenterHorizontally) {
Text(text = label, color = Color.Gray, fontSize = 9.sp, fontWeight = FontWeight.Bold)
Text(text = value, color = glowColor, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
Text(text = sub, color = Color.LightGray, fontSize = 9.sp)
}
}
@Composable
fun CompactGameCard(
app: AppEntry,
primaryColor: Color,
accentColor: Color,
surfaceColor: Color,
isBoosted: Boolean,
onLaunch: () -> Unit,
onRemove: () -> Unit
) {
val iconBitmap = remember(app.packageName) {
app.icon.toBitmap(112, 112).asImageBitmap()
}
RogCyberContainer(
primaryColor = primaryColor,
accentColor = accentColor,
surfaceColor = surfaceColor,
isBoosted = isBoosted,
cutSize = 12.dp,
modifier = Modifier.fillMaxWidth()
) {
    Column(
modifier = Modifier
.fillMaxWidth()
.padding(12.dp),
horizontalAlignment = Alignment.CenterHorizontally
) {
Row(
modifier = Modifier.fillMaxWidth(),
horizontalArrangement = Arrangement.End
) {
Icon(
imageVector = Icons.Default.Close,
contentDescription = "Remove",
tint = Color.Gray,
modifier = Modifier
.size(16.dp)
.clickable { onRemove() }
)
}
// Ukuran Ikon Pas & Proporsional (56dp)
Box(
modifier = Modifier
.size(56.dp)
.clip(RoundedCornerShape(14.dp))
.border(1.5.dp, primaryColor, RoundedCornerShape(14.dp))
.background(Color.Black)
) {
Image(
bitmap = iconBitmap,
contentDescription = app.appName,
modifier = Modifier.fillMaxSize()
)
}
Spacer(modifier = Modifier.height(8.dp))
Text(
text = app.appName,
color = Color.White,
fontSize = 13.sp,
fontWeight = FontWeight.Bold,
maxLines = 1,
overflow = TextOverflow.Ellipsis
)
Spacer(modifier = Modifier.height(10.dp))
Button(
onClick = onLaunch,
colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
contentPadding = PaddingValues(vertical = 4.dp),
shape = CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp),
modifier = Modifier
.fillMaxWidth()
.height(34.dp)
) {
Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
Spacer(modifier = Modifier.width(4.dp))
Text(
text = stringResource(R.string.launch_game),
color = Color.Black,
fontSize = 11.sp,
fontWeight = FontWeight.ExtraBold
)
}
}
}
}
@Composable
fun AppPickerDialog(
    allApps: List<AppEntry>,
    selectedPackages: Set<String>,
    primaryColor: Color,
    surfaceColor: Color,
    onToggleApp: (String) -> Unit,
    onDismiss: () -> Unit
) {
var query by remember { mutableStateOf("") }
val filtered = remember(allApps, query) {
if (query.isBlank()) allApps
else allApps.filter { it.appName.contains(query, ignoreCase = true) }
}
AlertDialog(
onDismissRequest = onDismiss,
containerColor = surfaceColor,
title = {
Text(
text = stringResource(R.string.select_apps),
color = primaryColor,
fontWeight = FontWeight.Bold
)
},
text = {
Column(modifier = Modifier.height(360.dp)) {
OutlinedTextField(
value = query,
onValueChange = { query = it },
placeholder = { Text(stringResource(R.string.search_apps), color = Color.Gray) },
singleLine = true,
colors = OutlinedTextFieldDefaults.colors(
focusedBorderColor = primaryColor,
unfocusedBorderColor = Color.DarkGray,
focusedTextColor = Color.White,
unfocusedTextColor = Color.White
),
modifier = Modifier.fillMaxWidth()
)
Spacer(modifier = Modifier.height(10.dp))
LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
items(filtered, key = { it.packageName }) { app ->
val isChecked = selectedPackages.contains(app.packageName)
val bmp = remember(app.packageName) { app.icon.toBitmap(72, 72).asImageBitmap() }
Row(
modifier = Modifier
.fillMaxWidth()
.clickable { onToggleApp(app.packageName) }
.padding(vertical = 4.dp),
verticalAlignment = Alignment.CenterVertically
) {
Image(
bitmap = bmp,
contentDescription = null,
modifier = Modifier
.size(36.dp)
.clip(RoundedCornerShape(8.dp))
)
Spacer(modifier = Modifier.width(12.dp))
Text(
text = app.appName,
color = Color.White,
maxLines = 1,
overflow = TextOverflow.Ellipsis,
modifier = Modifier.weight(1f)
)
Checkbox(
checked = isChecked,
onCheckedChange = { onToggleApp(app.packageName) },
colors = CheckboxDefaults.colors(checkedColor = primaryColor)
)
}
}
}
}
},
confirmButton = {
TextButton(onClick = onDismiss) {
Text("OK", color = primaryColor, fontWeight = FontWeight.Bold)
}
}
)
}
@Composable
fun SettingsDialog(
currentPreset: LightAuraPreset,
currentLang: String,
rootEnabled: Boolean,
onSelectPreset: (LightAuraPreset) -> Unit,
onSelectLanguage: (String) -> Unit,
onToggleRoot: (Boolean) -> Unit,
onDismiss: () -> Unit
) {
val context = LocalContext.current
AlertDialog(
onDismissRequest = onDismiss,
containerColor = currentPreset.surface,
title = {
Text(
text = stringResource(R.string.settings),
color = currentPreset.primaryGlow,
fontWeight = FontWeight.ExtraBold
)
},
text = {
Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
Text(
text = stringResource(R.string.theme_color),
color = Color.White,
fontSize = 12.sp,
fontWeight = FontWeight.Bold
)
Row(
modifier = Modifier.fillMaxWidth(),
horizontalArrangement = Arrangement.SpaceEvenly
) {
LightAuraPreset.entries.forEach { preset ->
val isSelected = preset == currentPreset
Column(
horizontalAlignment = Alignment.CenterHorizontally,
modifier = Modifier.clickable { onSelectPreset(preset) }
) {
Box(
modifier = Modifier
.size(36.dp)
.clip(CircleShape)
.background(preset.primaryGlow)
.border(
width = if (isSelected) 3.dp else 1.dp,
color = if (isSelected) Color.White else Color.Gray,
shape = CircleShape
)
)
Spacer(modifier = Modifier.height(4.dp))
Text(
text = if (currentLang == "id") preset.titleId.split(" ").first() else preset.titleEn.split(" ").last(),
color = if (isSelected) preset.primaryGlow else Color.LightGray,
fontSize = 10.sp
)
}
}
}
Text(
text = stringResource(R.string.language),
color = Color.White,
fontSize = 12.sp,
fontWeight = FontWeight.Bold
)
Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
FilterChip(
selected = currentLang == "id",
onClick = { onSelectLanguage("id") },
label = { Text("Indonesia") }
)
FilterChip(
selected = currentLang == "en",
onClick = { onSelectLanguage("en") },
label = { Text("English") }
)
}
Row(
modifier = Modifier
.fillMaxWidth()
.clickable {
val intent = Intent(
Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
Uri.parse("package:${context.packageName}")
)
context.startActivity(intent)
},
verticalAlignment = Alignment.CenterVertically,
horizontalArrangement = Arrangement.SpaceBetween
) {
Column(modifier = Modifier.weight(1f)) {
Text(stringResource(R.string.overlay_perm), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
Text(stringResource(R.string.overlay_desc), color = Color.Gray, fontSize = 11.sp)
}
Icon(Icons.Default.OpenInNew, contentDescription = null, tint = currentPreset.accentGlow)
}
Row(
modifier = Modifier.fillMaxWidth(),
verticalAlignment = Alignment.CenterVertically,
horizontalArrangement = Arrangement.SpaceBetween
) {
Column(modifier = Modifier.weight(1f)) {
Text(stringResource(R.string.root_tweaks), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
Text(stringResource(R.string.root_desc), color = Color.Gray, fontSize = 11.sp)
}
Switch(
checked = rootEnabled,
onCheckedChange = onToggleRoot,
colors = SwitchDefaults.colors(checkedThumbColor = currentPreset.primaryGlow)
)
}
}
},
confirmButton = {
TextButton(onClick = onDismiss) {
Text("CLOSE", color = currentPreset.primaryGlow, fontWeight = FontWeight.Bold)
}
}
)
}
