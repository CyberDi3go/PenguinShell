/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.fastfetch

import android.app.ActivityManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.StatFs
import android.os.SystemClock
import android.content.Context

/**
 * Recoge [DeviceInfo] solo con APIs públicas y sin permisos nuevos
 * (Build, ActivityManager.MemoryInfo, StatFs del almacenamiento privado, batería
 * «sticky», consulta MAIN/LAUNCHER ya declarada en el manifiesto).
 * Cada dato que falle queda en null y no se pinta.
 *
 * Packages no usa la caché del motor: cuenta las actividades lanzables que el
 * sistema ya nos deja ver, excluyendo este launcher.
 */
object DeviceInfoCollector {

    const val SHELL_NAME = "PenguinShell"

    fun collect(context: Context, user: String, host: String, themeName: String?): DeviceInfo {
        val app = context.applicationContext
        val mem = runCatching {
            val am = app.getSystemService(ActivityManager::class.java) ?: return@runCatching null
            ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        }.getOrNull()
        val stat = runCatching { StatFs(app.filesDir.absolutePath) }.getOrNull()
        val dm = app.resources.displayMetrics
        val bm = runCatching { app.getSystemService(android.os.BatteryManager::class.java) }.getOrNull()
        val bat = bm?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
        return DeviceInfo(
            user = user,
            host = host,
            androidVersion = Build.VERSION.RELEASE ?: "?",
            sdkInt = Build.VERSION.SDK_INT,
            model = Build.MODEL ?: "",
            manufacturer = Build.MANUFACTURER ?: "",
            device = Build.DEVICE,
            kernel = runCatching { System.getProperty("os.version") }.getOrNull(),
            uptimeMillis = SystemClock.elapsedRealtime(),
            batteryPercent = bat,
            charging = bm?.isCharging == true,
            ramUsedBytes = mem?.let { it.totalMem - it.availMem },
            ramTotalBytes = mem?.totalMem,
            storageUsedBytes = stat?.let { it.totalBytes - it.availableBytes },
            storageTotalBytes = stat?.totalBytes,
            resolution = "${dm.widthPixels}x${dm.heightPixels}",
            launcherVersion = runCatching {
                app.packageManager.getPackageInfo(app.packageName, 0).versionName
            }.getOrNull(),
            themeName = themeName,
            packages = launchableAppCount(app),
            shell = SHELL_NAME,
            cpu = cpuName(),
        )
    }

    fun cpuName(): String? {
        val soc = if (Build.VERSION.SDK_INT >= 31) {
            Build.SOC_MODEL.takeIf { it.isNotBlank() && it != Build.UNKNOWN }
        } else {
            null
        }
        return soc
            ?: Build.HARDWARE?.takeIf { it.isNotBlank() && it != Build.UNKNOWN }
            ?: Build.BOARD?.takeIf { it.isNotBlank() && it != Build.UNKNOWN }
    }

    fun launchableAppCount(context: Context): Int? = runCatching {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val pm = context.packageManager
        val list = if (Build.VERSION.SDK_INT >= 33) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        list.count { it.activityInfo?.packageName != context.packageName }
    }.getOrNull()
}
