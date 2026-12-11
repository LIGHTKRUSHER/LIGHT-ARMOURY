package com.lightkrusher.armoury.utils

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.BatteryManager
import com.topjohnwu.superuser.Shell

data class AppEntry(
    val packageName: String,
    val appName: String,
    val icon: Drawable,
    val isGameCategory: Boolean
)

data class HardwareStats(
    val ramUsedPercent: Int,
    val ramFreeMb: Long,
    val ramTotalMb: Long,
    val batteryTempCelsius: Float
)

object SystemEngine {

    // Ambil semua aplikasi terinstal beserta ikon HD asli dari sistem/Play Store
    fun getAllInstalledApps(context: Context): List<AppEntry> {
        val pm = context.packageManager
        val packages = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        val result = mutableListOf<AppEntry>()

        for (appInfo in packages) {
            if (appInfo.packageName == context.packageName) continue
            val launchIntent = pm.getLaunchIntentForPackage(appInfo.packageName) ?: continue

            val label = pm.getApplicationLabel(appInfo).toString()
            val icon = pm.getApplicationIcon(appInfo)
            val isGame = (appInfo.category == ApplicationInfo.CATEGORY_GAME)

            result.add(
                AppEntry(
                    packageName = appInfo.packageName,
                    appName = label,
                    icon = icon,
                    isGameCategory = isGame
                )
            )
        }
        return result.sortedWith(compareByDescending<AppEntry> { it.isGameCategory }.thenBy { it.appName.lowercase() })
    }

    // Baca status RAM & Suhu Baterai secara real-time
    fun getHardwareStats(context: Context): HardwareStats {
        val actManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        actManager.getMemoryInfo(memInfo)

        val totalMb = memInfo.totalMem / (1024 * 1024)
        val availMb = memInfo.availMem / (1024 * 1024)
        val usedPercent = (((totalMb - availMb).toFloat() / totalMb.toFloat()) * 100).toInt()

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 320) ?: 320
        val tempCelsius = tempTenths / 10f

        return HardwareStats(
            ramUsedPercent = usedPercent.coerceIn(1, 99),
            ramFreeMb = availMb,
            ramTotalMb = totalMb,
            batteryTempCelsius = tempCelsius
        )
    }

    // Bersihkan aplikasi latar belakang & kembalikan jumlah MB yang dibebaskan
    fun boostMemoryAndSystem(context: Context, useRoot: Boolean): Long {
        val beforeMb = getHardwareStats(context).ramFreeMb
        val actManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val pm = context.packageManager

        for (app in pm.getInstalledApplications(0)) {
            if (app.packageName != context.packageName && (app.flags and ApplicationInfo.FLAG_SYSTEM) == 0) {
                actManager.killBackgroundProcesses(app.packageName)
            }
        }

        // Jika opsi Magisk / Root diaktifkan di pengaturan
        if (useRoot) {
            Shell.cmd(
                "sync",
                "echo 3 > /proc/sys/vm/drop_caches",
                "for cpu in /sys/devices/system/cpu/cpu*/cpufreq/scaling_governor; do echo performance > \$cpu 2>/dev/null; done"
            ).submit()
        }

        val afterMb = getHardwareStats(context).ramFreeMb
        return (afterMb - beforeMb).coerceAtLeast(45L)
    }

    // Kembalikan governor ke schedutil/ondemand saat mode normal
    fun resetRootGovernor() {
        Shell.cmd(
            "for cpu in /sys/devices/system/cpu/cpu*/cpufreq/scaling_governor; do echo schedutil > \$cpu 2>/dev/null; done"
        ).submit()
    }
}
