/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.data

import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.core.AppPrefs
import org.nivoshell.penguinshell.core.HomeGesture
import org.nivoshell.penguinshell.core.HomeGroups
import org.nivoshell.penguinshell.core.HomeOrder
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
    val MOBILE_LINK_STYLES = listOf("line", "elastic", "energy", "dots", "stars")
    val DRAWER_STYLES = listOf("balls", "names")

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
        Key("user", "1-32 de [A-Za-z0-9._-]", "usuario del prompt", { it.user },
            { v -> v.trim().takeIf { NameRules.isValid(it) } }, { s, v -> s.copy(user = v) }),
        Key("host", "1-63 de [a-z0-9-] (RFC 1123)", "nombre de equipo del prompt y de Linux", { it.host },
            { v -> org.nivoshell.penguinshell.core.HostnameRule.normalize(v) }, { s, v -> s.copy(host = v) }),
        Key("prompt", "long|short", "long = usuario@equipo:~$, short = ~ ›", { it.promptStyle },
            { v -> when (v.trim().lowercase()) { "largo", "long" -> "largo"; "corto", "short" -> "corto"; else -> null } },
            { s, v -> s.copy(promptStyle = v) }),
        Key("prompt-color", PROMPT_COLORS.joinToString("|"), "color del usuario@equipo (default = verde en minimal)",
            { it.promptColor }, { v -> v.trim().lowercase().takeIf { it in PROMPT_COLORS } },
            { s, v -> s.copy(promptColor = v) }),
        Key("theme", SettingsStoreImpl.THEMES.sorted().joinToString("|"), "tema de color", { it.themeId },
            { v -> SettingsStoreImpl.normalizeTheme(v) }, { s, v -> s.copy(themeId = v) }),
        Key("font", "10-28", "tamaño de letra (sp)", { font(it.fontSizeSp.toString()) ?: "15" },
            ::font, { s, v -> s.copy(fontSizeSp = v.toFloat()) }),
        Key("header", "on|off", "barra superior (reloj y batería)", { b(it.showHeader) },
            ::onOff, { s, v -> s.copy(showHeader = v == "on") }),
        Key("clock", "on|off", "reloj en la barra superior", { b(it.showClock) },
            ::onOff, { s, v -> s.copy(showClock = v == "on") }),
        Key("battery", "on|off", "batería en la barra superior", { b(it.showBattery) },
            ::onOff, { s, v -> s.copy(showBattery = v == "on") }),
 // 1.1.0: sin lector de notificaciones (Play Protect bloqueó la 1.0.0). Solo admite «off».
        Key("notifications", "off", "el launcher no lee las notificaciones de Android", { "off" },
            { v -> onOff(v)?.takeIf { it == "off" } }, { s, _ -> s.copy(showNotifications = false) }),
        Key("wrap", "on|off", "ajusta las líneas largas (off = desplazamiento horizontal)", { b(it.wrap) },
            ::onOff, { s, v -> s.copy(wrap = v == "on") }),
        Key("anim", "on|off", "animaciones breves (el ajuste del sistema también las quita)", { b(it.anim) },
            ::onOff, { s, v -> s.copy(anim = v == "on") }),
        Key("hint", "on|off", "sugerencias mientras escribes", { b(it.showHint) },
            ::onOff, { s, v -> s.copy(showHint = v == "on") }),
        Key("hide-nav", "on|off", "oculta la barra de navegación o de gestos", { b(it.hideNavBar) },
            ::onOff, { s, v -> s.copy(hideNavBar = v == "on") }),
        Key("haptic", "on|off", "vibración breve en historial, ejecutar, copiar, pegar y paleta", { b(it.haptic) },
            ::onOff, { s, v -> s.copy(haptic = v == "on") }),
        Key("scrollback", "$MIN_SCROLLBACK-$MAX_SCROLLBACK", "líneas que se conservan en pantalla (menos = menos memoria)",
            { it.scrollback.toString() }, ::scrollback, { s, v -> s.copy(scrollback = v.toInt()) }),
        Key("gesture-tap2", "none", "doble toque en el fondo (reservado)", { it.gestureDoubleTap },
            { v -> v.trim().lowercase().takeIf { it in GESTURE_ACTIONS || it == "none" || it == "palette" }?.let { "none" } },
            { s, _ -> s.copy(gestureDoubleTap = "none") }),
        Key("gesture-hold", "copy|clear|none", "mantener una línea de la salida (copiar)", { it.gestureLongPress },
            ::gesture, { s, v -> s.copy(gestureLongPress = v) }),
        Key("app-sort", "name|recent|frequent", "orden de las apps y de sus sugerencias", { it.appSort },
            { v -> v.trim().lowercase().takeIf { it in AppPrefs.SORT_MODES } }, { s, v -> s.copy(appSort = v) }),
 // antes `extra-keys` (fila de teclas); sigue valiendo como alias.
        Key("ctrl-hint", "on|off", "enseña una marca pequeña con Ctrl activado", { b(it.extraKeys) },
            ::onOff, { s, v -> s.copy(extraKeys = v == "on") }),
 // `set keyboard auto on|off` (SetCommand lo traduce a esta clave).
        Key("keyboard-auto", "on|off", "abre el teclado al entrar en la app o volver a ella", { b(it.keyboardAuto) },
            ::onOff, { s, v -> s.copy(keyboardAuto = v == "on") }),
        Key("cursor", "block|bar|underline", "forma del cursor (bloque, barra o subrayado)", { it.cursorStyle },
            { v -> when (v.trim().lowercase()) { "block", "bloque" -> "block"; "bar", "barra" -> "bar"; "underline", "subrayado" -> "underline"; else -> null } },
            { s, v -> s.copy(cursorStyle = v) }),
        Key("duration", "on|off", "dice cuánto ha tardado una orden larga y vibra al terminar", { b(it.showDuration) },
            ::onOff, { s, v -> s.copy(showDuration = v == "on") }),
        Key("icon-size", "${MOBILE_ICON_SIZES.first}-${MOBILE_ICON_SIZES.last}", "tamaño preferido de los iconos del modo móvil (dp)",
            { it.mobileIconSize.toString() },
            { v -> v.trim().toIntOrNull()?.takeIf { it in MOBILE_ICON_SIZES }?.toString() },
            { s, v -> s.copy(mobileIconSize = v.toInt()) }),
        Key("icon-intensity", "60-140", "intensidad del movimiento en el modo móvil (%)", { it.mobileIntensity.toString() },
            { v -> v.trim().toIntOrNull()?.takeIf { it in MOBILE_INTENSITIES }?.toString() },
            { s, v -> s.copy(mobileIntensity = v.toInt()) }),
        Key("shake-sensitivity", "0-150", "sensibilidad a sacudidas y golpes en el móvil (0 los desactiva)",
            { it.mobileShakeSensitivity.toString() },
            { v -> v.trim().toIntOrNull()?.takeIf { it in SHAKE_SENSITIVITY }?.toString() },
            { s, v -> s.copy(mobileShakeSensitivity = v.toInt()) }),
        Key("icon-gravity", "on|off", "deja que los iconos caigan y rueden", { b(it.mobileGravity) },
            ::onOff, { s, v -> s.copy(mobileGravity = v == "on") }),
        Key("icon-layout", MOBILE_LAYOUTS.joinToString("|"), "cómo se colocan los iconos sin gravedad",
            { it.mobileLayout }, { v -> v.trim().lowercase().takeIf { it in MOBILE_LAYOUTS } },
            { s, v -> s.copy(mobileLayout = v) }),
        Key("icon-elasticity", "0-100", "cuánto se deforman y tiemblan los iconos (0 es rígido)",
            { it.mobileElasticity.toString() },
            { v -> v.trim().toIntOrNull()?.takeIf { it in MOBILE_ELASTICITY }?.toString() },
            { s, v -> s.copy(mobileElasticity = v.toInt()) }),
        Key("icon-smooth", "on|off", "hasta 120 imágenes por segundo cuando los iconos van rápido", { b(it.mobileSmooth) },
            ::onOff, { s, v -> s.copy(mobileSmooth = v == "on") }),
        Key("icon-lively", "on|off", "rebotes largos, giro y aperturas vistosas en los iconos", { b(it.mobileLively) },
            ::onOff, { s, v -> s.copy(mobileLively = v == "on") }),
        Key("icon-field", "on|off", "tocar el fondo aparta los iconos cercanos y enciende una luz suave", { b(it.mobileFieldGestures) },
            ::onOff, { s, v -> s.copy(mobileFieldGestures = v == "on") }),
        Key("icon-links", "on|off", "une los iconos cercanos con una conexión", { b(it.mobileLinks) },
            ::onOff, { s, v -> s.copy(mobileLinks = v == "on") }),
        Key("link-style", MOBILE_LINK_STYLES.joinToString("|"), "aspecto de las conexiones entre los iconos",
            { it.mobileLinkStyle }, { v -> v.trim().lowercase().takeIf { it in MOBILE_LINK_STYLES } },
            { s, v -> s.copy(mobileLinkStyle = v) }),
        Key("icon-haptics", "on|off", "vibración cuando los iconos chocan entre sí o con los bordes", { b(it.mobileCollisionHaptics) },
            ::onOff, { s, v -> s.copy(mobileCollisionHaptics = v == "on") }),
        Key("drawer-button", "on|off", "enseña un acceso al cajón de apps en el modo móvil", { b(it.mobileDrawerButton) },
            ::onOff, { s, v -> s.copy(mobileDrawerButton = v == "on") }),
        Key("search-button", "on|off", "enseña un acceso a la búsqueda en el modo móvil", { b(it.mobileSearchButton) },
            ::onOff, { s, v -> s.copy(mobileSearchButton = v == "on") }),
        Key("saver-fps", "on|off", "menos imágenes por segundo con el ahorro de batería de Android", { b(it.mobileReduceFps) },
            ::onOff, { s, v -> s.copy(mobileReduceFps = v == "on") }),
        Key("icon-light", "on|off", "estela de luz suave al lanzar un icono", { b(it.mobileMotionLight) },
            ::onOff, { s, v -> s.copy(mobileMotionLight = v == "on") }),
        Key("mobile-rotate", "on|off", "permite girar la pantalla en el modo móvil", { b(it.mobileAutoRotate) },
            ::onOff, { s, v -> s.copy(mobileAutoRotate = v == "on") }),
        Key("mobile-status", "on|off", "enseña la barra de estado de Android en el modo móvil", { b(it.mobileStatusBar) },
            ::onOff, { s, v -> s.copy(mobileStatusBar = v == "on") }),
        Key("pause-saver", "on|off", "para los iconos con el ahorro de batería", { b(it.mobilePauseOnSaver) },
            ::onOff, { s, v -> s.copy(mobilePauseOnSaver = v == "on") }),
        Key("simple-icons", "on|off", "prefiere dibujos sencillos en los iconos circulares", { b(it.mobileMinimalIcons) },
            ::onOff, { s, v -> s.copy(mobileMinimalIcons = v == "on") }),
        Key("tint-icons", "on|off", "dibuja los iconos con el color de acento", { b(it.mobileTintIcons) },
            ::onOff, { s, v -> s.copy(mobileTintIcons = v == "on") }),
        Key("icon-pack", "none|paquete", "paquete de iconos instalado para el modo móvil",
            { it.mobileIconPack.ifEmpty { "none" } }, { v -> IconPackKey.parse(v)?.ifEmpty { "none" } },
            { s, v -> s.copy(mobileIconPack = IconPackKey.parse(v).orEmpty()) }),
        Key("drawer-style", DRAWER_STYLES.joinToString("|"), "cajón de apps con bolitas o con nombres",
            { it.mobileDrawerStyle }, { v -> v.trim().lowercase().takeIf { it in DRAWER_STYLES } },
            { s, v -> s.copy(mobileDrawerStyle = v) }),
        Key("letter-rail", "on|off", "letras al borde del cajón para saltar a una app", { b(it.mobileLetterRail) },
            ::onOff, { s, v -> s.copy(mobileLetterRail = v == "on") }),
        Key("drawer-frequent", "on|off", "las apps que más abres, junto a la barra de búsqueda del cajón", { b(it.mobileFrequent) },
            ::onOff, { s, v -> s.copy(mobileFrequent = v == "on") }),
        Key("icon-shadow", "on|off", "sombra suave bajo los iconos", { b(it.mobileShadow) },
            ::onOff, { s, v -> s.copy(mobileShadow = v == "on") }),
        Key("home-groups", "none|grupo,grupo", "grupos de apps (tag) con bolita propia en el inicio",
            { it.mobileGroups.ifEmpty { "none" } }, { v -> HomeGroups.parse(v)?.ifEmpty { "none" } },
            { s, v -> s.copy(mobileGroups = HomeGroups.parse(v).orEmpty()) }),
        Key("icon-physics", "on|off", "física de los iconos: movimiento, choques, inercia y sacudidas (off = quietos y en orden)", { b(it.mobilePhysics) },
            ::onOff, { s, v -> s.copy(mobilePhysics = v == "on") }),
        Key("icon-order", "none|id,id", "orden de los iconos del inicio cuando los colocas a mano",
            { it.mobileOrder.ifEmpty { "none" } }, { v -> HomeOrder.parse(v)?.ifEmpty { "none" } },
            { s, v -> s.copy(mobileOrder = HomeOrder.parse(v).orEmpty()) }),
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

    /**
     * Keys that existed once. A file or a profile saved by an older version may still have them:
     * they are skipped without a word. Add a key here when it leaves [KEYS].
     */
    private val RETIRED = setOf("collision-sound")

    fun retired(name: String): Boolean = name.trim().lowercase().let { it in RETIRED && it !in byName }

    private val byName = KEYS.associateBy { it.name }.let { m -> m + ALIASES.mapValues { m.getValue(it.value) } }

    fun find(name: String): Key? = byName[name.trim().lowercase()]

 /** Clave de lista para las favoritas en el archivo (`fav = Maps`, una por línea). */
    const val FAV_KEY = "fav"
 /** Prefijo de los alias en el archivo (`alias.yt = open youtube`). */
    const val ALIAS_PREFIX = "alias."
 /** 1.2.10: grupos de apps (`tag.games = com.a, com.b`). */
    const val TAG_PREFIX = "tag."
}
