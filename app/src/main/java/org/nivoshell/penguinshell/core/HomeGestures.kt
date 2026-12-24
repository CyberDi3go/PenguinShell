// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.core

import org.nivoshell.penguinshell.api.TerminalSettings

/** Closed list. A saved gesture can open a surface, never run a command or an arbitrary app. */
enum class HomeAction(val token: String, val title: String) {
    Drawer("drawer", "Cajón de apps"),
    Search("search", "Buscar apps"),
    Notifications("notifications", "Notificaciones"),
    Terminal("terminal", "Terminal"),
    Desktop("desktop", "Escritorio Debian"),
    Settings("settings", "Ajustes"),
    Monitor("monitor", "Monitor de rendimiento"),
    Profile("profile", "Siguiente perfil"),
    /** Gather the icons under the finger. It needs a finger that stays down. */
    Magnet("magnet", "Imán de iconos"),
    None("none", "Nada");

    companion object {
        fun parse(value: String): String? {
            val token = value.trim().lowercase()
            return entries.firstOrNull { it.token == token }?.token
        }

        fun of(token: String): HomeAction = entries.firstOrNull { it.token == token } ?: None
    }
}

/** Gestures that begin on the empty background of the touch home. */
enum class HomeGesture(
    val key: String, val title: String, val summary: String,
    val read: (TerminalSettings) -> String, val write: (TerminalSettings, String) -> TerminalSettings
) {
    Up("swipe-up", "Deslizar arriba", "swipe up on the mobile background",
        { it.mobileSwipeUp }, { s, v -> s.copy(mobileSwipeUp = v) }),
    Down("swipe-down", "Deslizar abajo", "swipe down on the mobile background",
        { it.mobileSwipeDown }, { s, v -> s.copy(mobileSwipeDown = v) }),
    Left("swipe-left", "Deslizar a la izquierda", "swipe left on the mobile background",
        { it.mobileSwipeLeft }, { s, v -> s.copy(mobileSwipeLeft = v) }),
    Right("swipe-right", "Deslizar a la derecha", "swipe right on the mobile background",
        { it.mobileSwipeRight }, { s, v -> s.copy(mobileSwipeRight = v) }),
    DoubleTap("double-tap", "Tocar dos veces", "double tap on the mobile background",
        { it.mobileDoubleTap }, { s, v -> s.copy(mobileDoubleTap = v) }),
    Hold("background-hold", "Mantener pulsado", "long press on the mobile background",
        { it.mobileHold }, { s, v -> s.copy(mobileHold = v) });

    val actions get() = HomeAction.entries.filter { it != HomeAction.Magnet || this == Hold }

    fun action(settings: TerminalSettings) = HomeAction.of(read(settings))

    fun parse(value: String): String? = HomeAction.parse(value)?.takeIf { token -> actions.any { it.token == token } }

    companion object {
        /** The drawer is the only touch route to apps that are not favorites. */
        fun reachesDrawer(s: TerminalSettings) =
            s.mobileDrawerButton || entries.any { it.action(s) == HomeAction.Drawer }

        fun sanitize(s: TerminalSettings): TerminalSettings {
            val defaults = TerminalSettings()
            return entries.fold(s) { current, gesture ->
                gesture.write(current, gesture.parse(gesture.read(current)) ?: gesture.read(defaults))
            }
        }
    }
}

object IconPackKey {
    private val name = Regex("[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z0-9_]+)+")

    /** An empty string means the icons that each app publishes. */
    fun parse(value: String): String? {
        val key = value.trim()
        if (key.isEmpty() || key.equals("none", ignoreCase = true)) return ""
        return key.takeIf { it.length <= 200 && name.matches(it) }
    }
}
