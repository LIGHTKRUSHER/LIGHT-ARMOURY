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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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

    var allInstalledApps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    var savedPackages by remember { mutableStateOf(ArmouryPrefs.getSavedGames(context)) }
    var stats by remember { mutableStateOf(SystemEngine.getHardwareStats(context)) }

    val primaryGlow by animateColorAsState(
        targetValue = currentPreset.primaryGlow,
        animationSpec = tween(600),
        label = "primaryColor"
    )
    val accentGlow by animateColorAsState(
        targetValue = currentPreset.accentGlow,
        animationSpec = tween(600),
        label = "accentColor"
    )
    val bgColor by animateColorAsState(
        targetValue = currentPreset.background,
        animationSpec = tween(600),
        label = "bgColor"
    )

    // Muat daftar aplikasi & ikon Play Store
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

    // Update monitor RAM & Suhu setiap 2 detik
    LaunchedEffect(Unit) {
        while (true) {
            stats = SystemEngine.getHardwareStats(context)
            delay(2000L)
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
        // Latar animasi cahaya & partikel energi
        CyberLightParticles(
            primaryColor = primaryGlow,
            accentColor = accentGlow,
            isBoosted = isBoosted
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(16.dp)
        ) {
            // HEADER BAR
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.sp
                    )
                    Text(
                        text = stringResource(R.string.subtitle),
                        color = primaryGlow,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    IconButton(
                        onClick = { showAppPicker = true },
                        modifier = Modifier
                            .background(currentPreset.surface, CutCornerShape(8.dp))
                            .border(1.dp, primaryGlow, CutCornerShape(8.dp))
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add App", tint = primaryGlow)
                    }
                    IconButton(
                        onClick = { showSettings = true },
                        modifier = Modifier
                            .background(currentPreset.surface, CutCornerShape(8.dp))
                            .border(1.dp, accentGlow, CutCornerShape(8.dp))
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings", tint = accentGlow)
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // HARDWARE TELEMETRY MONITOR (RAM, SUHU, MODE)
            RogCyberContainer(
                primaryColor = primaryGlow,
                accentColor = accentGlow,
                surfaceColor = currentPreset.surface,
                isBoosted = isBoosted,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TelemetryItem(
                        label = "RAM LOAD",
                        value = "${stats.ramUsedPercent}%",
                        sub = "${stats.ramFreeMb} MB FREE",
                        glowColor = primaryGlow
                    )
                    TelemetryItem(
                        label = "THERMAL",
                        value = "${stats.batteryTempCelsius}°C",
                        sub = if (stats.batteryTempCelsius > 40f) "HIGH" else "OPTIMAL",
                        glowColor = accentGlow
                    )
                    TelemetryItem(
                        label = "SYSTEM",
                        value = if (isBoosted) "X-BOOST" else "NORMAL",
                        sub = if (rootEnabled) "ROOT ON" else "STANDARD",
                        glowColor = if (isBoosted) accentGlow else Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // TOMBOL X-MODE BOOST BESAR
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
                shape = CutCornerShape(topStart = 14.dp, bottomEnd = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .border(
                        width = 1.5.dp,
                      brush = Brush.horizontalGradient(listOf(primaryGlow, accentGlow)),
shape = CutCornerShape(topStart = 14.dp, bottomEnd = 14.dp)
)
) {
Icon(
imageVector = Icons.Default.Bolt,
contentDescription = null,
tint = if (isBoosted) Color.Black else primaryGlow
)
Spacer(modifier = Modifier.width(8.dp))
Text(
text = if (isBoosted) stringResource(R.string.boost_active) else stringResource(R.string.activate_boost),
color = if (isBoosted) Color.Black else Color.White,
fontWeight = FontWeight.ExtraBold,
letterSpacing = 1.5.sp
)
}
Spacer(modifier = Modifier.height(20.dp))
// HEADER DAFTAR GAME / APLIKASI
Row(
modifier = Modifier.fillMaxWidth(),
horizontalArrangement = Arrangement.SpaceBetween,
verticalAlignment = Alignment.CenterVertically
) {
Text(
text = "ARMOURY LIBRARY (${addedApps.size})",
color = Color.White,
fontSize = 14.sp,
fontWeight = FontWeight.Bold,
letterSpacing = 1.2.sp
)
TextButton(onClick = { showAppPicker = true }) {
Text(
text = "+ ${stringResource(R.string.add_game)}",
color = accentGlow,
fontWeight = FontWeight.Bold
)
}
}
// CAROUSEL KARTU GAME 2.5D DENGAN IKON ASLI PLAY STORE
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
fontSize = 13.sp
)
}
} else {
LazyRow(
horizontalArrangement = Arrangement.spacedBy(16.dp),
modifier = Modifier
.fillMaxWidth()
.weight(1f)
.padding(vertical = 8.dp)
) {
items(addedApps, key = { it.packageName }) { app ->
GameArmouryCard(
app = app,
primaryColor = primaryGlow,
accentColor = accentGlow,
surfaceColor = currentPreset.surface,
isBoosted = isBoosted,
tiltX = tiltX,
tiltY = tiltY,
onLaunch = {
if (Settings.canDrawOverlays(context)) {
val serviceIntent = Intent(context, GameOverlayService::class.java)
if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
context.startForegroundService(serviceIntent)
} else {
context.startService(serviceIntent)
}
}
val launchIntent = context.packageManager.getLaunchIntentForPackage(app.packageName)
if (launchIntent != null) {
context.startActivity(launchIntent)
}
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
// DIALOG PENGATURAN (4 WARNA CAHAYA, BAHASA ID/EN, OVERLAY, ROOT)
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
fun TelemetryItem(label: String, value: String, sub: String, glowColor: Color) {
Column(horizontalAlignment = Alignment.CenterHorizontally) {
Text(text = label, color = Color.Gray, fontSize = 10.sp, fontWeight = FontWeight.Bold)
Text(text = value, color = glowColor, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
Text(text = sub, color = Color.LightGray, fontSize = 9.sp)
}
}
@Composable
fun GameArmouryCard(
app: AppEntry,
primaryColor: Color,
accentColor: Color,
surfaceColor: Color,
isBoosted: Boolean,
tiltX: Float,
tiltY: Float,
onLaunch: () -> Unit,
onRemove: () -> Unit
) {
val iconBitmap = remember(app.packageName) {
app.icon.toBitmap(180, 180).asImageBitmap()
}
RogCyberContainer(
primaryColor = primaryColor,
accentColor = accentColor,
surfaceColor = surfaceColor,
isBoosted = isBoosted,
cutSize = 18.dp,
modifier = Modifier
.width(210.dp)
.fillMaxHeight()
.applyParallax25D(tiltX, tiltY)
) {
Column(
modifier = Modifier
.fillMaxSize()
.padding(16.dp),
horizontalAlignment = Alignment.CenterHorizontally,
verticalArrangement = Arrangement.SpaceBetween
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
.size(20.dp)
.clickable { onRemove() }
)
}
// Ikon Asli Play Store dengan Bingkai Cahaya
Box(
modifier = Modifier
.size(104.dp)
.clip(RoundedCornerShape(22.dp))
.border(2.dp, primaryColor, RoundedCornerShape(22.dp))
.background(Color.Black),
contentAlignment = Alignment.Center
) {
Image(
bitmap = iconBitmap,
contentDescription = app.appName,
modifier = Modifier.fillMaxSize()
)
}
Text(
text = app.appName,
color = Color.White,
fontSize = 16.sp,
fontWeight = FontWeight.Bold,
maxLines = 1,
overflow = TextOverflow.Ellipsis
)
Button(
onClick = onLaunch,
colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
shape = CutCornerShape(topStart = 10.dp, bottomEnd = 10.dp),
modifier = Modifier.fillMaxWidth()
) {
Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.Black)
Spacer(modifier = Modifier.width(4.dp))
Text(
text = stringResource(R.string.launch_game),
color = Color.Black,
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
Column(modifier = Modifier.height(380.dp)) {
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
.size(38.dp)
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
Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
// PILIHAN 4 WARNA CAHAYA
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
.size(38.dp)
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
// PILIHAN BAHASA (INDONESIA / ENGLISH)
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
// IZIN FLOATING OVERLAY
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
// OPSI TWEAK MAGISK / ROOT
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
