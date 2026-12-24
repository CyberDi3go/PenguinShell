/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.system

import androidx.core.net.toUri
import android.app.SearchManager
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import org.nivoshell.penguinshell.core.AppKey
import org.nivoshell.penguinshell.core.AppMatcher
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast

/**
 * Puente seguro hacia el sistema Android.
 * Solo Intents públicos y APIs documentadas; nunca root ni hacks.
 * Todas las acciones fallan en silencio controlado (resultado booleano / mensaje).
 */
class AndroidController(private val context: Context) {

 /** Abre el selector de launcher del sistema (salida de emergencia). */
    fun openHomeChooser(): Result {
 // 1) Preferido: pantalla de ajustes del launcher por defecto (API 24+).
        val settings = Intent(Settings.ACTION_HOME_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (tryStart(settings)) {
            return Result.Ok("Launcher chooser opened (settings).")
        }
 // 2) Fallback: chooser de HOME para que el usuario elija otro launcher.
        val home = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(home, "Choose Android launcher").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStart(chooser)) {
            Result.Ok("Launcher chooser opened.")
        } else {
            Result.Err("Could not open launcher chooser.")
        }
    }

 /** Abre la pantalla de apps por defecto / rol HOME (Android 10+). */
    fun openDefaultHomeRole(): Result {
        val rm = context.getSystemService(RoleManager::class.java)
            ?: return openHomeChooser()
        if (!rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
            return openHomeChooser()
        }
        return try {
            val intent = rm.createRequestRoleIntent(RoleManager.ROLE_HOME)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            Result.Ok("HOME role request sent.")
        } catch (_: ActivityNotFoundException) {
            openHomeChooser()
        } catch (_: SecurityException) {
            openHomeChooser()
        }
    }

    fun openAppByPackage(pkg: String): Result {
        if (pkg.isBlank()) return Result.Err("App not found: $pkg")
        val origin = LaunchOrigin.take(pkg)
        val parts = AppKey.parse(pkg) ?: return Result.Err("App not found: $pkg")
 // 1.2.13: perfil de trabajo; también un icono concreto de un paquete con varios.
        if (parts.serial != null || parts.activity != null) return openInProfile(parts.pkg, parts.serial, parts.activity, origin)
 // como un launcher: la actividad LAUNCHER real por LauncherApps; si falla, el intent del paquete.
        if (openInProfile(parts.pkg, null, null, origin) is Result.Ok) return Result.Ok("")
        val launch = try {
            context.packageManager.getLaunchIntentForPackage(parts.pkg)
        } catch (_: Exception) {
            null
        } ?: return Result.Err("App not found: ${parts.pkg}")
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return if (tryStart(launch)) Result.Ok("")
        else Result.Err("Could not open ${parts.pkg}")
    }

 /** avisa (LauncherApps, sin permisos) cuando se instala, quita o cambia una app. */
    fun watchPackages(onChange: () -> Unit) {
        val la = launcherApps ?: return
        val cb = object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String?, user: UserHandle?) = onChange()
            override fun onPackageAdded(packageName: String?, user: UserHandle?) = onChange()
            override fun onPackageChanged(packageName: String?, user: UserHandle?) = onChange()
            override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = onChange()
            override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = onChange()
        }
        try {
            la.registerCallback(cb, android.os.Handler(android.os.Looper.getMainLooper()))
        } catch (_: Exception) {
        }
    }

    private fun List<AppEntry>.matching(query: String): List<AppEntry> {
        val matches = AppMatcher.labelFilter(query)
        return filter { matches(AppMatcher.App(it.label, it.packageName)) }
    }

    fun openAppByLabel(query: String): Result {
        val matches = installedLaunchable().matching(query)
        return when {
            matches.isEmpty() -> Result.Err("No app matches '$query'.")
            matches.size == 1 -> openAppByPackage(matches[0].packageName)
            else -> {
                val list = matches.take(20).joinToString("\n") {
                    "  ${it.label}  (${it.packageName})"
                }
                val more = if (matches.size > 20) "\n  ... and ${matches.size - 20} more" else ""
                Result.Err("Multiple matches; be more specific:\n$list$more")
            }
        }
    }

    fun listApps(): List<AppEntry> = installedLaunchable().sortedBy { it.sortName }

    fun openSettings(panel: String? = null): Result {
        val action = when (panel?.lowercase()) {
            null, "", "main" -> Settings.ACTION_SETTINGS
            "wifi", "wlan" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth", "bt" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "apps" -> Settings.ACTION_APPLICATION_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "home", "launcher" -> Settings.ACTION_HOME_SETTINGS
            "about" -> Settings.ACTION_DEVICE_INFO_SETTINGS
            "date" -> Settings.ACTION_DATE_SETTINGS
            "security" -> Settings.ACTION_SECURITY_SETTINGS
            "storage" -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            "locale" -> Settings.ACTION_LOCALE_SETTINGS
            "nfc" -> Settings.ACTION_NFC_SETTINGS
            "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            "appinfo" -> {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                return if (tryStart(intent)) Result.Ok("App info opened.")
                else Result.Err("Could not open app info.")
            }
            else -> return Result.Err(
                "Unknown panel: $panel. Try: wifi, bluetooth, display, sound, apps, battery, home, about...",
            )
        }
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (tryStart(intent)) Result.Ok("Opening settings...")
        else Result.Err("Could not open that settings panel.")
    }

    fun batteryInfo(): String = try {
        val bm = context.getSystemService(BatteryManager::class.java)
        val level = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val charging = bm?.isCharging == true
        val status = if (charging) "charging" else "on battery"
        if (level in 0..100) "Battery: $level% ($status)" else "Battery: unknown"
    } catch (_: Exception) {
        "Battery: unknown"
    }

    fun deviceInfo(): List<String> = try {
        listOf(
            "Manufacturer: ${Build.MANUFACTURER ?: "?"}",
            "Model: ${Build.MODEL ?: "?"}",
            "Device: ${Build.DEVICE ?: "?"}",
            "Android: ${Build.VERSION.RELEASE ?: "?"} (API ${Build.VERSION.SDK_INT})",
            "ABI: ${Build.SUPPORTED_ABIS?.firstOrNull() ?: "?"}",
            "Package: ${context.packageName}",
        )
    } catch (_: Exception) {
        listOf("Could not read device information.")
    }

    fun clipboardGet(): String {
        return try {
            val cm = context.getSystemService(ClipboardManager::class.java) ?: return ""
            val clip = cm.primaryClip ?: return ""
            if (clip.itemCount == 0) return ""
            clip.getItemAt(0).coerceToText(context).toString()
        } catch (_: Exception) {
            ""
        }
    }

    fun clipboardSet(text: String): Result {
        return try {
            val cm = context.getSystemService(ClipboardManager::class.java)
                ?: return Result.Err("Clipboard unavailable.")
            cm.setPrimaryClip(ClipData.newPlainText("terminal", text))
            Result.Ok("Copied to clipboard.")
        } catch (_: Exception) {
            Result.Err("Could not write to clipboard.")
        }
    }

    fun toast(msg: String) {
        try { Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() } catch (_: Exception) { }
    }

    fun shareText(text: String): Result {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Share").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStart(chooser)) Result.Ok("Share sheet opened.")
        else Result.Err("Could not share.")
    }

    fun openUrl(url: String): Result {
 // solo http/https (nada de intent:, file:, content:, javascript:…).
        val web = org.nivoshell.penguinshell.core.UrlSpans.webUrl(url) ?: return Result.Err("Only http and https links can be opened.")
        val uri = try {
            web.toUri()
        } catch (_: Exception) {
            return Result.Err("Invalid URL.")
        }
        if (uri.scheme?.lowercase() !in setOf("http", "https")) return Result.Err("Only http and https links can be opened.")
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (tryStart(intent)) Result.Ok("Opening $uri...")
        else Result.Err("No app available to open that URL.")
    }

    fun isDefaultHome(): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val res = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                ?: return false
            res.activityInfo?.packageName == context.packageName
        } catch (_: Exception) {
            false
        }
    }

 // ---------------- Fase 2 ----------------

    @Volatile private var torchOn = false
    @Volatile private var torchCallbackRegistered = false

    private fun torchCameraId(cm: CameraManager): String? = try {
        cm.cameraIdList.firstOrNull { id ->
            cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    } catch (_: Exception) {
        null
    }

 /** Linterna. setTorchMode no necesita permiso de cámara. [on] null = alternar. */
    fun setTorch(on: Boolean?): Result {
        val cm = context.getSystemService(CameraManager::class.java)
            ?: return Result.Err("Camera unavailable.")
        val id = torchCameraId(cm) ?: return Result.Err("This device has no flash.")
        if (!torchCallbackRegistered) {
            try {
                cm.registerTorchCallback(object : CameraManager.TorchCallback() {
                    override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                        if (cameraId == id) torchOn = enabled
                    }
                }, android.os.Handler(android.os.Looper.getMainLooper()))
                torchCallbackRegistered = true
            } catch (_: Exception) { }
        }
        val target = on ?: !torchOn
        return try {
            cm.setTorchMode(id, target)
            torchOn = target
            Result.Ok(if (target) "Torch on." else "Torch off.")
        } catch (_: Exception) {
            Result.Err("Could not toggle torch (camera in use?).")
        }
    }

 /** Volumen multimedia: "up", "down", "mute" o 0-100. Sin permisos. */
    fun volume(arg: String?): Result {
        val am = context.getSystemService(AudioManager::class.java)
            ?: return Result.Err("Audio unavailable.")
        val stream = AudioManager.STREAM_MUSIC
        val max = am.getStreamMaxVolume(stream).coerceAtLeast(1)
        return try {
            when (arg?.lowercase()) {
                null, "" -> {}
                "up", "+" -> am.adjustStreamVolume(stream, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                "down", "-" -> am.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                "mute" -> am.adjustStreamVolume(stream, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI)
                else -> {
                    val pct = arg.trimEnd('%').toIntOrNull()?.takeIf { it in 0..100 }
                        ?: return Result.Err("Usage: volume [up|down|mute|0-100]")
                    am.setStreamVolume(stream, (pct * max + 50) / 100, AudioManager.FLAG_SHOW_UI)
                }
            }
            val cur = am.getStreamVolume(stream)
            Result.Ok("Media volume: ${cur * 100 / max}%")
        } catch (_: SecurityException) {
            Result.Err("System blocked volume change (Do Not Disturb active?).")
        } catch (_: Exception) {
            Result.Err("Could not change volume.")
        }
    }

 /** Panel rápido del sistema (Android 10+): wifi, internet, nfc, volume. */
    fun openPanel(panel: String): Result {
        val action = when (panel) {
            "wifi" -> Settings.Panel.ACTION_WIFI
            "internet" -> Settings.Panel.ACTION_INTERNET_CONNECTIVITY
            "nfc" -> Settings.Panel.ACTION_NFC
            "volume" -> Settings.Panel.ACTION_VOLUME
            else -> return Result.Err("Unknown panel: $panel")
        }
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (tryStart(intent)) Result.Ok("Opened $panel panel.")
        else openSettings(if (panel == "internet") "wifi" else panel)
    }

 /** Abre el marcador con el número escrito. ACTION_DIAL: sin permiso CALL_PHONE. */
    fun dial(number: String): Result {
        val clean = number.filter { it.isDigit() || it in "+*#" }
        if (clean.isEmpty() || clean.length > 32) return Result.Err("Invalid phone number.")
        val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", clean, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (tryStart(intent)) Result.Ok("Dialer opened with $clean (tap Call to dial).")
        else Result.Err("No phone app installed.")
    }

 /** Búsqueda web con la app que elija el sistema. */
    fun webSearch(query: String): Result {
        val intent = Intent(Intent.ACTION_WEB_SEARCH).apply {
            putExtra(SearchManager.QUERY, query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStart(intent)) Result.Ok("Searching '$query'...")
        else Result.Err("No search app installed.")
    }

 /** Abre la ficha de la app en Ajustes para desinstalarla (sin REQUEST_DELETE_PACKAGES). */
    fun openAppDetails(query: String): Result {
        val apps = installedLaunchable()
        val m = apps.filter { it.packageName == query }.ifEmpty {
            apps.matching(query)
        }
        if (m.isEmpty()) return Result.Err("No app matches '$query'.")
        if (m.size > 1) return Result.Err("Multiple matches:\n" + m.take(20).joinToString("\n") { "  ${it.label}  (${it.packageName})" })
        if (m[0].packageName == context.packageName) return Result.Err("To uninstall this launcher, run 'home' first and pick another one.")
 // 1.2.13: app del perfil de trabajo: su ficha la abre LauncherApps en ese perfil.
        AppKey.parse(m[0].packageName)?.takeIf { it.serial != null }?.let { p ->
            return try {
                val user = userFor(p.serial) ?: return Result.Err("Work profile not available.")
                val act = launcherApps?.getActivityList(p.pkg, user)?.firstOrNull() ?: return Result.Err("App not found: ${p.pkg}")
                launcherApps?.startAppDetailsActivity(act.componentName, user, null, null)
                Result.Ok("Opened ${m[0].label} app info: tap Uninstall.")
            } catch (_: Exception) {
                Result.Err("Could not open app info.")
            }
        }
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", AppKey.parse(m[0].packageName)?.pkg ?: m[0].packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (tryStart(intent)) Result.Ok("Opened ${m[0].label} app info: tap Uninstall.")
        else Result.Err("Could not open app info.")
    }

    fun openFav(query: String): Result =
        if (installedLaunchable().any { it.packageName == query }) openAppByPackage(query)
        else openAppByLabel(query)

 // ------------------------------------------------------------ 1.2.13: LauncherApps

    private val launcherApps: LauncherApps? get() = context.getSystemService(LauncherApps::class.java)
    private val userManager: UserManager? get() = context.getSystemService(UserManager::class.java)

    private fun userFor(serial: Long?): UserHandle? =
        if (serial == null) Process.myUserHandle() else userManager?.getUserForSerialNumber(serial)

 /** Apps de todos los perfiles visibles (principal + trabajo). null si LauncherApps no responde. */
    private fun launcherAppsList(): List<AppEntry>? = try {
        val la = launcherApps ?: return null
        val um = userManager
        val me = Process.myUserHandle()
        la.profiles.flatMap { user ->
            val work = user != me
            val serial = if (work) um?.getSerialNumberForUser(user)?.takeIf { it >= 0 } else null
            if (work && serial == null) return@flatMap emptyList()
 // todos los iconos; el primero de cada paquete conserva la clave del paquete
 // (ocultas, favoritas y uso de antes siguen valiendo) y los demás llevan su actividad.
            val seen = HashSet<String>()
            la.getActivityList(null, user).map { info ->
                val pkg = info.componentName.packageName
                val label = info.label?.toString().orEmpty().ifEmpty { pkg }
                val first = seen.add(pkg)
                AppEntry(
                    label = if (work) label + AppKey.WORK_SUFFIX else label,
                    packageName = AppKey.of(pkg, serial, if (first) null else info.componentName.className),
                )
            }
        }.distinctBy { it.packageName }.takeIf { it.isNotEmpty() }
    } catch (_: Exception) {
        null
    }

    private fun openInProfile(pkg: String, serial: Long?, activity: String?, origin: LaunchOrigin?): Result {
        val la = launcherApps ?: return Result.Err("App not found: $pkg")
        val user = userFor(serial) ?: return Result.Err("Work profile not available.")
        return try {
            if (serial != null && userManager?.isQuietModeEnabled(user) == true) return Result.Err("Work profile is paused. Turn it on first.")
            val list = la.getActivityList(pkg, user)
            val act = (if (activity != null) list.firstOrNull { it.componentName.className == activity } else null)
                ?: list.firstOrNull() ?: return Result.Err("App not found: $pkg")
            la.startMainActivity(act.componentName, user, origin?.bounds, origin?.options)
            Result.Ok("")
        } catch (_: Exception) {
            Result.Err("Could not open $pkg")
        }
    }

    data class Shortcut(val id: String, val label: String)

 /** Atajos (estáticos, dinámicos y fijados) de una app. Solo si somos el launcher por defecto. */
    fun shortcuts(key: String): Pair<List<Shortcut>?, String?> {
        val parts = AppKey.parse(key) ?: return null to "App not found."
        val la = launcherApps ?: return null to "Shortcuts are not available."
        return try {
            if (!la.hasShortcutHostPermission()) return null to "Shortcuts need Penguin Shell as the default launcher (type 'setdefault')."
            val user = userFor(parts.serial) ?: return null to "Work profile not available."
            val q = LauncherApps.ShortcutQuery()
                .setPackage(parts.pkg)
                .setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED,
                )
            val list = la.getShortcuts(q, user).orEmpty()
                .filter { it.isEnabled }
                .sortedWith(compareBy<ShortcutInfo>({ !it.isDeclaredInManifest }, { it.rank }))
                .distinctBy { it.id }
                .take(MAX_SHORTCUTS)
                .map { Shortcut(it.id, (it.shortLabel ?: it.longLabel ?: it.id).toString().replace('\n', ' ').take(80)) }
            list to null
        } catch (_: SecurityException) {
            null to "Shortcuts need Penguin Shell as the default launcher (type 'setdefault')."
        } catch (_: Exception) {
            null to "Could not read shortcuts."
        }
    }

    fun startShortcut(key: String, id: String): Result {
        val parts = AppKey.parse(key) ?: return Result.Err("App not found.")
        val la = launcherApps ?: return Result.Err("Shortcuts are not available.")
        return try {
            val user = userFor(parts.serial) ?: return Result.Err("Work profile not available.")
            la.startShortcut(parts.pkg, id, null, null, user)
            Result.Ok("")
        } catch (_: Exception) {
            Result.Err("Could not open that shortcut.")
        }
    }

    private fun installedLaunchable(): List<AppEntry> = launcherAppsList() ?: pmLaunchable()

    private fun pmLaunchable(): List<AppEntry> = try {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(
                intent,
                PackageManager.ResolveInfoFlags.of(0),
            )
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        resolved.mapNotNull { ri ->
            val ai = ri.activityInfo ?: return@mapNotNull null
            val label = ri.loadLabel(pm).toString().ifEmpty { ai.packageName }
            AppEntry(label = label, packageName = ai.packageName)
        }.distinctBy { it.packageName }
    } catch (_: Exception) {
        emptyList()
    }

    private fun tryStart(intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        false
    }

    data class AppEntry(val label: String, val packageName: String) {
        // El comparador puede visitar una etiqueta muchas veces durante una sola carga.
        internal val sortName = label.lowercase()
    }

    companion object {
        const val MAX_SHORTCUTS = 20
    }

    sealed class Result {
        data class Ok(val message: String) : Result()
        data class Err(val message: String) : Result()
    }
}
