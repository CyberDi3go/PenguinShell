/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.data

import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.core.AppPrefs
import org.nivoshell.penguinshell.core.HomeAction
import org.nivoshell.penguinshell.core.HomeGesture
import org.nivoshell.penguinshell.core.IconPackKey
import org.nivoshell.penguinshell.core.NameRules

/**
 * Claves de configuración visibles (`set`, archivo `config`). Lógica pura.
 * Cada clave sabe validar un valor, leerlo y aplicarlo sobre [TerminalSettings].
 */
object ConfigSchema {

    class Key(
        val name: String,
 /** Valores permitidos, para los mensajes de error y `set`. */
        val allowed: String,
        val summary: String,
        val get: (TerminalSettings) -> String,
 /** Valor normalizado, o null si no es válido. */
        val parse: (String) -> String?,
        val set: (TerminalSettings, String) -> TerminalSettings,
    ) {
        fun default(): String = get(TerminalSettings())
    }

    private fun onOff(v: String): String? = when (v.trim().lowercase()) {
        "on", "true", "1" -> "on"
        "off", "false", "0" -> "off"
        else -> null
    }
    private fun b(v: Boolean) = if (v) "on" else "off"

    private fun font(v: String): String? {
        val f = v.trim().replace(',', '.').toFloatOrNull() ?: return null
        if (!f.isFinite() || f < MIN_FONT || f > MAX_FONT) return null
        val r = Math.round(f * 2f) / 2f // pasos de 0,5
        return if (r % 1f == 0f) r.toInt().toString() else r.toString()
    }

    const val MIN_SCROLLBACK = 500
    const val MAX_SCROLLBACK = 20000
    val MOBILE_ICON_SIZES = 28..80
    val MOBILE_INTENSITIES = 60..140
    val SHAKE_SENSITIVITY = 0..150
    val MOBILE_ELASTICITY = 0..100
    val MOBILE_LAYOUTS = listOf("free", "order", "orbit")

    private fun scrollback(v: String): String? =
        v.trim().toIntOrNull()?.takeIf { it in MIN_SCROLLBACK..MAX_SCROLLBACK }?.toString()

 /** 1.2.10: acciones posibles de los gestos de fondo (ninguna cambia nada; el pánico no se toca). */
    val GESTURE_ACTIONS = listOf("clear", "copy", "none")

 // `palette` (valor antiguo) pasa a `copy`: la paleta ahora va con 2 dedos mantenidos y `palette`.
    private fun gesture(v: String): String? = v.trim().lowercase().let { if (it == "palette") "copy" else it }.takeIf { it in GESTURE_ACTIONS }

    const val MIN_FONT = 10f
    const val MAX_FONT = 28f
    val PROMPTS = listOf("largo", "corto")
    val PROMPT_COLORS = SettingsStoreImpl.PROMPT_COLORS

    val KEYS: List<Key> = listOf(
        Key("user", "1-32 of [A-Za-z0-9._-]", "prompt username", { it.user },
            { v -> v.trim().takeIf { NameRules.isValid(it) } }, { s, v -> s.copy(user = v) }),
        Key("host", "1-63 of [a-z0-9-] (RFC 1123)", "prompt and Linux hostname", { it.host },
            { v -> org.nivoshell.penguinshell.core.HostnameRule.normalize(v) }, { s, v -> s.copy(host = v) }),
        Key("prompt", "long|short", "long = user@host:~$, short = ~ ›", { it.promptStyle },
            { v -> when (v.trim().lowercase()) { "largo", "long" -> "largo"; "corto", "short" -> "corto"; else -> null } },
            { s, v -> s.copy(promptStyle = v) }),
        Key("prompt-color", PROMPT_COLORS.joinToString("|"), "prompt user@host color (default = green on minimal)",
            { it.promptColor }, { v -> v.trim().lowercase().takeIf { it in PROMPT_COLORS } },
            { s, v -> s.copy(promptColor = v) }),
        Key("theme", SettingsStoreImpl.THEMES.sorted().joinToString("|"), "color theme", { it.themeId },
            { v -> SettingsStoreImpl.normalizeTheme(v) }, { s, v -> s.copy(themeId = v) }),
        Key("font", "10-28", "font size (sp)", { font(it.fontSizeSp.toString()) ?: "15" },
            ::font, { s, v -> s.copy(fontSizeSp = v.toFloat()) }),
        Key("header", "on|off", "header bar (clock and battery)", { b(it.showHeader) },
            ::onOff, { s, v -> s.copy(showHeader = v == "on") }),
        Key("clock", "on|off", "clock in header", { b(it.showClock) },
            ::onOff, { s, v -> s.copy(showClock = v == "on") }),
        Key("battery", "on|off", "battery in header", { b(it.showBattery) },
            ::onOff, { s, v -> s.copy(showBattery = v == "on") }),
 // 1.1.0: sin lector de notificaciones (Play Protect bloqueó la 1.0.0). Solo admite «off».
        Key("notifications", "off", "unavailable in this version (returning in 2.0)", { "off" },
            { v -> onOff(v)?.takeIf { it == "off" } }, { s, _ -> s.copy(showNotifications = false) }),
        Key("wrap", "on|off", "wrap long lines (off = horizontal scroll)", { b(it.wrap) },
            ::onOff, { s, v -> s.copy(wrap = v == "on") }),
        Key("anim", "on|off", "micro-animations (also disabled by system setting)", { b(it.anim) },
            ::onOff, { s, v -> s.copy(anim = v == "on") }),
        Key("hint", "on|off", "inline predictions while typing", { b(it.showHint) },
            ::onOff, { s, v -> s.copy(showHint = v == "on") }),
        Key("hide-nav", "on|off", "hide bottom navigation/gesture bar", { b(it.hideNavBar) },
            ::onOff, { s, v -> s.copy(hideNavBar = v == "on") }),
        Key("haptic", "on|off", "short vibration on history, run, copy, paste and palette", { b(it.haptic) },
            ::onOff, { s, v -> s.copy(haptic = v == "on") }),
        Key("scrollback", "$MIN_SCROLLBACK-$MAX_SCROLLBACK", "lines kept on screen (lower = less memory)",
            { it.scrollback.toString() }, ::scrollback, { s, v -> s.copy(scrollback = v.toInt()) }),
        Key("gesture-tap2", "none", "double-tap background (reserved)", { it.gestureDoubleTap },
            { v -> v.trim().lowercase().takeIf { it in GESTURE_ACTIONS || it == "none" || it == "palette" }?.let { "none" } },
            { s, _ -> s.copy(gestureDoubleTap = "none") }),
        Key("gesture-hold", "copy|clear|none", "long-press output line (copy)", { it.gestureLongPress },
            ::gesture, { s, v -> s.copy(gestureLongPress = v) }),
        Key("app-sort", "name|recent|frequent", "order of apps and app suggestions", { it.appSort },
            { v -> v.trim().lowercase().takeIf { it in AppPrefs.SORT_MODES } }, { s, v -> s.copy(appSort = v) }),
 // antes `extra-keys` (fila de teclas); sigue valiendo como alias.
        Key("ctrl-hint", "on|off", "show a small ctrl mark while long-press Ctrl is armed", { b(it.extraKeys) },
            ::onOff, { s, v -> s.copy(extraKeys = v == "on") }),
 // `set keyboard auto on|off` (SetCommand lo traduce a esta clave).
        Key("keyboard-auto", "on|off", "open the keyboard when the app opens or returns", { b(it.keyboardAuto) },
            ::onOff, { s, v -> s.copy(keyboardAuto = v == "on") }),
        Key("icon-size", "${MOBILE_ICON_SIZES.first}-${MOBILE_ICON_SIZES.last}", "preferred mobile icon size (dp)",
            { it.mobileIconSize.toString() },
            { v -> v.trim().toIntOrNull()?.takeIf { it in MOBILE_ICON_SIZES }?.toString() },
            { s, v -> s.copy(mobileIconSize = v.toInt()) }),
        Key("icon-intensity", "60-140", "mobile motion intensity (%)", { it.mobileIntensity.toString() },
            { v -> v.trim().toIntOrNull()?.takeIf { it in MOBILE_INTENSITIES }?.toString() },
            { s, v -> s.copy(mobileIntensity = v.toInt()) }),
        Key("shake-sensitivity", "0-150", "sensitivity to shakes and taps on the phone (0 disables impulses)",
            { it.mobileShakeSensitivity.toString() },
            { v -> v.trim().toIntOrNull()?.takeIf { it in SHAKE_SENSITIVITY }?.toString() },
            { s, v -> s.copy(mobileShakeSensitivity = v.toInt()) }),
        Key("icon-gravity", "on|off", "let mobile icons fall and roll", { b(it.mobileGravity) },
            ::onOff, { s, v -> s.copy(mobileGravity = v == "on") }),
        Key("icon-layout", MOBILE_LAYOUTS.joinToString("|"), "how mobile icons arrange themselves without gravity",
            { it.mobileLayout }, { v -> v.trim().lowercase().takeIf { it in MOBILE_LAYOUTS } },
            { s, v -> s.copy(mobileLayout = v) }),
        Key("icon-elasticity", "0-100", "how much mobile icons squash and wobble (0 is rigid)",
            { it.mobileElasticity.toString() },
            { v -> v.trim().toIntOrNull()?.takeIf { it in MOBILE_ELASTICITY }?.toString() },
            { s, v -> s.copy(mobileElasticity = v.toInt()) }),
        Key("icon-smooth", "on|off", "use up to 120 fps for mobile icons while they move fast", { b(it.mobileSmooth) },
            ::onOff, { s, v -> s.copy(mobileSmooth = v == "on") }),
        Key("icon-field", "on|off", "tap the mobile background to push nearby icons", { b(it.mobileFieldGestures) },
            ::onOff, { s, v -> s.copy(mobileFieldGestures = v == "on") }),
        Key("icon-links", "on|off", "draw lines between nearby mobile icons", { b(it.mobileLinks) },
            ::onOff, { s, v -> s.copy(mobileLinks = v == "on") }),
        Key("icon-haptics", "on|off", "haptic feedback when icons hit each other or the edges", { b(it.mobileCollisionHaptics) },
            ::onOff, { s, v -> s.copy(mobileCollisionHaptics = v == "on") }),
        Key("drawer-button", "on|off", "show an app drawer shortcut on mobile home", { b(it.mobileDrawerButton) },
            ::onOff, { s, v -> s.copy(mobileDrawerButton = v == "on") }),
        Key("search-button", "on|off", "show a search shortcut on mobile home", { b(it.mobileSearchButton) },
            ::onOff, { s, v -> s.copy(mobileSearchButton = v == "on") }),
        Key("saver-fps", "on|off", "reduce mobile frame rate in Android battery saver", { b(it.mobileReduceFps) },
            ::onOff, { s, v -> s.copy(mobileReduceFps = v == "on") }),
        Key("icon-light", "on|off", "show a short light trail and highlight mobile icon impacts", { b(it.mobileMotionLight) },
            ::onOff, { s, v -> s.copy(mobileMotionLight = v == "on") }),
        Key("mobile-rotate", "on|off", "allow rotation on the mobile screen", { b(it.mobileAutoRotate) },
            ::onOff, { s, v -> s.copy(mobileAutoRotate = v == "on") }),
        Key("mobile-status", "on|off", "show the Android status bar on the mobile screen", { b(it.mobileStatusBar) },
            ::onOff, { s, v -> s.copy(mobileStatusBar = v == "on") }),
        Key("pause-saver", "on|off", "pause mobile icons in battery saver", { b(it.mobilePauseOnSaver) },
            ::onOff, { s, v -> s.copy(mobilePauseOnSaver = v == "on") }),
        Key("simple-icons", "on|off", "prefer simplified artwork on circular icons", { b(it.mobileMinimalIcons) },
            ::onOff, { s, v -> s.copy(mobileMinimalIcons = v == "on") }),
        Key("tint-icons", "on|off", "draw mobile icons with the accent color", { b(it.mobileTintIcons) },
            ::onOff, { s, v -> s.copy(mobileTintIcons = v == "on") }),
        Key("icon-pack", "none|package name", "installed icon pack for mobile icons",
            { it.mobileIconPack.ifEmpty { "none" } }, { v -> IconPackKey.parse(v)?.ifEmpty { "none" } },
            { s, v -> s.copy(mobileIconPack = IconPackKey.parse(v).orEmpty()) }),
    ) + HomeGesture.entries.map { gesture ->
        Key(gesture.key, gesture.actions.joinToString("|") { it.token }, gesture.summary,
            gesture.read, gesture::parse, gesture.write)
    }

 /** Nombres antiguos que siguen funcionando en `set` y en el archivo `config`. */
    private val ALIASES = mapOf("extra-keys" to "ctrl-hint")

 /** `set keyboard auto <v>` = `set keyboard-auto <v>`. */
    fun normalizeSetArgs(args: List<String>): List<String> =
        if (args.size >= 2 && args[0].equals("keyboard", true) && args[1].equals("auto", true)) listOf("keyboard-auto") + args.drop(2)
        else if (args.size == 1 && args[0].equals("keyboard", true)) listOf("keyboard-auto")
        else args

    private val byName = KEYS.associateBy { it.name }.let { m -> m + ALIASES.mapValues { m.getValue(it.value) } }

    fun find(name: String): Key? = byName[name.trim().lowercase()]

 /** Clave de lista para las favoritas en el archivo (`fav = Maps`, una por línea). */
    const val FAV_KEY = "fav"
 /** Prefijo de los alias en el archivo (`alias.yt = open youtube`). */
    const val ALIAS_PREFIX = "alias."
 /** 1.2.10: grupos de apps (`tag.games = com.a, com.b`). */
    const val TAG_PREFIX = "tag."
}
