/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import org.nivoshell.penguinshell.api.BackupService
import org.nivoshell.penguinshell.api.SettingsStore
import org.nivoshell.penguinshell.core.AliasRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Copia de seguridad de la configuración (ajustes, alias, notas, tareas, favoritas).
 * Nunca incluye el historial. Export a Descargas por MediaStore (sin permisos, Android 10+);
 * import desde un documento del selector del sistema (SAF), validado y con tamaño máximo.
 */
class BackupServiceImpl(
    context: Context,
    private val settings: SettingsStore,
    private val store: LocalStore = LocalStore.get(context),
) : BackupService {
    private val app = context.applicationContext
    private val builtins by lazy { org.nivoshell.penguinshell.core.CommandsBootstrap.appRegistry() }

    override suspend fun export(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val s = settings.settings.value
            val o = JSONObject()
                .put("format", FORMAT).put("version", 1)
                .put("settings", JSONObject()
                    .put("user", s.user).put("host", s.host).put("themeId", s.themeId)
                    .put("fontSizeSp", s.fontSizeSp.toDouble())
                    .put("showClock", s.showClock).put("showBattery", s.showBattery)
                    .put("showNotifications", s.showNotifications)
                    .put("showHeader", s.showHeader).put("showHint", s.showHint)
                    .put("promptStyle", s.promptStyle)
                    .put("promptColor", s.promptColor)
                    .put("hideNavBar", s.hideNavBar)
                    .put("haptic", s.haptic)
                    .put("scrollback", s.scrollback)
                    .put("gestureDoubleTap", s.gestureDoubleTap)
                    .put("gestureLongPress", s.gestureLongPress)
                    .put("appSort", s.appSort)
                    .put("extraKeys", s.extraKeys)
                    .put("keyboardAuto", s.keyboardAuto)
                    .put("mobileIconSize", s.mobileIconSize)
                    .put("mobileIntensity", s.mobileIntensity)
                    .put("mobileShakeSensitivity", s.mobileShakeSensitivity)
                    .put("mobileGravity", s.mobileGravity)
                    .put("mobileLayout", s.mobileLayout)
                    .put("mobileElasticity", s.mobileElasticity)
                    .put("mobileSmooth", s.mobileSmooth)
                    .put("mobileFieldGestures", s.mobileFieldGestures)
                    .put("mobileLively", s.mobileLively)
                    .put("mobileLinks", s.mobileLinks)
                    .put("mobileLinkStyle", s.mobileLinkStyle)
                    .put("mobileCollisionHaptics", s.mobileCollisionHaptics)
                    .put("mobileDrawerButton", s.mobileDrawerButton)
                    .put("mobileSearchButton", s.mobileSearchButton)
                    .put("mobileReduceFps", s.mobileReduceFps)
                    .put("mobileMotionLight", s.mobileMotionLight)
                    .put("mobileAutoRotate", s.mobileAutoRotate)
                    .put("mobileStatusBar", s.mobileStatusBar)
                    .put("mobilePauseOnSaver", s.mobilePauseOnSaver)
                    .put("mobileMinimalIcons", s.mobileMinimalIcons)
                    .put("mobileSwipeUp", s.mobileSwipeUp)
                    .put("mobileSwipeDown", s.mobileSwipeDown)
                    .put("mobileSwipeLeft", s.mobileSwipeLeft)
                    .put("mobileSwipeRight", s.mobileSwipeRight)
                    .put("mobileDoubleTap", s.mobileDoubleTap)
                    .put("mobileHold", s.mobileHold)
                    .put("mobileTintIcons", s.mobileTintIcons)
                    .put("mobileIconPack", s.mobileIconPack)
                    .put("mobileDrawerStyle", s.mobileDrawerStyle)
                    .put("mobileLetterRail", s.mobileLetterRail)
                    .put("mobileFrequent", s.mobileFrequent)
                    .put("mobileShadow", s.mobileShadow)
                    .put("mobileGroups", s.mobileGroups)
                    .put("mobilePhysics", s.mobilePhysics)
                    .put("mobileOrder", s.mobileOrder)
                    .put("favorites", JSONArray(s.favorites)))
                .put("aliases", JSONObject(store.aliases() as Map<*, *>))
                .put("notes", JSONArray(store.notes()))
                .put("tags", JSONObject().also { j -> store.tags().forEach { (k, v) -> j.put(k, JSONArray(v)) } })
                .put("hidden", JSONArray(store.hidden().toList()))
                .put("todos", JSONArray(store.todos().map { JSONObject().put("t", it.text).put("d", it.done) }))
            val name = "penguinshell-backup-" +
                LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".json"
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val cr = app.contentResolver
            val uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("no se pudo crear el fichero")
            try {
                cr.openOutputStream(uri)?.use { it.write(o.toString(2).toByteArray(Charsets.UTF_8)) }
                    ?: error("no se pudo escribir el fichero")
                cr.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            } catch (e: Exception) {
                cr.delete(uri, null, null)
                throw e
            }
            "Copia guardada en Descargas/$name"
        }
    }

    override suspend fun import(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = app.contentResolver.openInputStream(uri)?.use { input ->
                val buf = input.readNBytesCompat(MAX_BYTES + 1)
                buf
            } ?: error("no se pudo leer el fichero")
            when (val v = BackupValidator.validate(bytes)) {
                is BackupValidator.Result.Fail -> error(v.message)
                is BackupValidator.Result.Ok -> Unit
            }
            val o = JSONObject(String(bytes, Charsets.UTF_8))
            o.optJSONObject("settings")?.let { js ->
                val favs = js.optJSONArray("favorites")?.let { a -> (0 until a.length()).map { a.optString(it) } }
                settings.update { cur ->
                    cur.copy(
                        user = js.optString("user", cur.user),
                        host = js.optString("host", cur.host),
                        themeId = SettingsStoreImpl.normalizeTheme(js.optString("themeId", cur.themeId)) ?: cur.themeId,
                        fontSizeSp = js.optDouble("fontSizeSp", cur.fontSizeSp.toDouble()).toFloat(),
                        showClock = js.optBoolean("showClock", cur.showClock),
                        showBattery = js.optBoolean("showBattery", cur.showBattery),
                        showNotifications = js.optBoolean("showNotifications", cur.showNotifications),
                        showHeader = js.optBoolean("showHeader", cur.showHeader),
                        showHint = js.optBoolean("showHint", cur.showHint),
                        promptStyle = js.optString("promptStyle", cur.promptStyle),
                        promptColor = js.optString("promptColor", cur.promptColor),
                        hideNavBar = js.optBoolean("hideNavBar", cur.hideNavBar),
                        haptic = js.optBoolean("haptic", cur.haptic),
                        scrollback = js.optInt("scrollback", cur.scrollback),
                        gestureDoubleTap = js.optString("gestureDoubleTap", cur.gestureDoubleTap),
                        gestureLongPress = js.optString("gestureLongPress", cur.gestureLongPress),
                        appSort = js.optString("appSort", cur.appSort),
                        extraKeys = js.optBoolean("extraKeys", cur.extraKeys),
                        keyboardAuto = js.optBoolean("keyboardAuto", cur.keyboardAuto),
                        mobileIconSize = js.optInt("mobileIconSize", cur.mobileIconSize),
                        mobileIntensity = js.optInt("mobileIntensity", cur.mobileIntensity),
                        mobileShakeSensitivity = js.optInt("mobileShakeSensitivity", cur.mobileShakeSensitivity),
                        mobileGravity = js.optBoolean("mobileGravity", cur.mobileGravity),
                        mobileLayout = js.optString("mobileLayout", cur.mobileLayout),
                        mobileElasticity = js.optInt("mobileElasticity", cur.mobileElasticity),
                        mobileSmooth = js.optBoolean("mobileSmooth", cur.mobileSmooth),
                        mobileFieldGestures = js.optBoolean("mobileFieldGestures", cur.mobileFieldGestures),
                        mobileLively = js.optBoolean("mobileLively", cur.mobileLively),
                        mobileLinks = js.optBoolean("mobileLinks", cur.mobileLinks),
                        mobileLinkStyle = js.optString("mobileLinkStyle", cur.mobileLinkStyle).takeIf { it in ConfigSchema.MOBILE_LINK_STYLES } ?: cur.mobileLinkStyle,
                        mobileCollisionHaptics = js.optBoolean("mobileCollisionHaptics", cur.mobileCollisionHaptics),
                        mobileDrawerButton = js.optBoolean("mobileDrawerButton", cur.mobileDrawerButton),
                        mobileSearchButton = js.optBoolean("mobileSearchButton", cur.mobileSearchButton),
                        mobileReduceFps = js.optBoolean("mobileReduceFps", cur.mobileReduceFps),
                        mobileMotionLight = js.optBoolean("mobileMotionLight", cur.mobileMotionLight),
                        mobileAutoRotate = js.optBoolean("mobileAutoRotate", cur.mobileAutoRotate),
                        mobileStatusBar = js.optBoolean("mobileStatusBar", cur.mobileStatusBar),
                        mobilePauseOnSaver = js.optBoolean("mobilePauseOnSaver", cur.mobilePauseOnSaver),
                        mobileMinimalIcons = js.optBoolean("mobileMinimalIcons", cur.mobileMinimalIcons),
                        mobileSwipeUp = js.optString("mobileSwipeUp", cur.mobileSwipeUp),
                        mobileSwipeDown = js.optString("mobileSwipeDown", cur.mobileSwipeDown),
                        mobileSwipeLeft = js.optString("mobileSwipeLeft", cur.mobileSwipeLeft),
                        mobileSwipeRight = js.optString("mobileSwipeRight", cur.mobileSwipeRight),
                        mobileDoubleTap = js.optString("mobileDoubleTap", cur.mobileDoubleTap),
                        mobileHold = js.optString("mobileHold", cur.mobileHold),
                        mobileTintIcons = js.optBoolean("mobileTintIcons", cur.mobileTintIcons),
                        mobileIconPack = js.optString("mobileIconPack", cur.mobileIconPack),
                        mobileDrawerStyle = js.optString("mobileDrawerStyle", cur.mobileDrawerStyle),
                        mobileLetterRail = js.optBoolean("mobileLetterRail", cur.mobileLetterRail),
                        mobileFrequent = js.optBoolean("mobileFrequent", cur.mobileFrequent),
                        mobileShadow = js.optBoolean("mobileShadow", cur.mobileShadow),
                        mobileGroups = js.optString("mobileGroups", cur.mobileGroups),
                        mobilePhysics = js.optBoolean("mobilePhysics", cur.mobilePhysics),
                        mobileOrder = js.optString("mobileOrder", cur.mobileOrder),
                        favorites = favs ?: cur.favorites,
                    )
                }
            }
            o.optJSONArray("hidden")?.let { a -> store.importHidden((0 until minOf(a.length(), 1000)).map { a.optString(it) }) }
            o.optJSONObject("tags")?.let { m ->
                store.importTags(
                    m.keys().asSequence().take(100).associateWith { k ->
                        m.optJSONArray(k)?.let { a -> (0 until minOf(a.length(), 500)).map { a.optString(it) } }.orEmpty()
                    },
                )
            }
            store.importData(
                aliases = o.optJSONObject("aliases")?.let { m ->
                    val all = m.keys().asSequence().take(ConfigParser.MAX_ALIASES).associateWith { m.optString(it) }
                    // Mismas reglas que «alias»: fuera los que tapan salidas/comandos o forman ciclos.
                    all.filter { (k, v) -> AliasRules.reject(k, v, isBuiltin = { builtins.find(it) != null }, existing = all) == null }
                },
                notes = o.optJSONArray("notes")?.let { a -> (0 until a.length()).map { a.optString(it) } },
                todos = o.optJSONArray("todos")?.let { a ->
                    (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { LocalStore.Todo(it.optString("t"), it.optBoolean("d")) }
                },
            )
        }
    }

    private fun java.io.InputStream.readNBytesCompat(n: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (out.size() < n) {
            val r = read(buf, 0, minOf(buf.size, n - out.size()))
            if (r < 0) break
            out.write(buf, 0, r)
        }
        return out.toByteArray()
    }

    companion object {
        const val FORMAT = BackupValidator.FORMAT
        const val MAX_BYTES = BackupValidator.MAX_BYTES
        val THEMES = SettingsStoreImpl.THEMES
    }
}
