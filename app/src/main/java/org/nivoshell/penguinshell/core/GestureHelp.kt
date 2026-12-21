/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

import org.nivoshell.penguinshell.BuildConfig

/** Texto de `help gestos` / `man gestos`, generado desde [GestureMap]. Corto, estilo Arch Wiki. */
object GestureHelp {
    fun lines(): List<String> {
        val out = ArrayList<String>()
        out += "Gestures (each has an equivalent command or key)"
        out += ""
        for (g in GestureMap.Gesture.values()) {
            val eq = listOfNotNull(
                g.command?.let { if (g.action == GestureMap.Action.FONT_ZOOM) "set font <n>" else it },
                g.key,
            ).joinToString(", ")
            out += "  ${g.label.padEnd(54)}${if (eq.isEmpty()) "" else eq}"
        }
        out += ""
        out += "Swipes work anywhere on the screen (output or command line, keyboard open or closed):"
        out += "  right = complete (Tab), left = clear the command line, up/down = history."
        out += "  On an app prediction, swipe right or Tab fills the exact app name; Enter opens it."
        out += "  Hold one finger still for about 3 s anywhere: clears the screen (like clear)."
        out += "  Release earlier and the usual hold works (copy an output line, paste on the command line)."
        out += "  Tap the text to move the cursor. Sticky Ctrl: the Ctrl key above the keyboard."
        out += "  In full-screen programs (nano, vim) swipes do nothing; Android Back sends Ctrl+C,"
        out += "  twice within 2 s = SIGTERM, three times = SIGKILL (foreground program only)."
        out += ""
        out += "Exit (always available): ${GestureMap.PANIC_COMMANDS.joinToString(" | ")},"
        out += "  hold 3 fingers for 0.8s or hold the top-right corner for 1.5s."
        out += "Settings: settings · Palette: palette · Help: help, man <command>"
        out += "Clear the screen: type clear."
        return out
    }

 /** primeros pasos; las dos primeras líneas son las del primer arranque. */
    fun start(): List<String> = listOf(
        "Welcome to Penguin Shell ${BuildConfig.VERSION_NAME}",
        "A black screen, one command line. Everything starts with a few words:",
        "",
        "  swipe → completes · ← clears the command line · ↑↓ history (anywhere on the screen)",
        "  hold an output line: copy it · hold the prompt: paste · hold 2 fingers: palette",
        "  hold one finger still for about 3 s: clears the screen (like clear)",
        "  double-tap the output: jump to the end · pinch: font size",
        "  linux: install a Debian system inside the app (nano, vim, git, python3, apt…)",
        "  nano/vim: Back sends Ctrl+C; twice in 2 s stops the program; three times kills it",
        "  haptics: a short tick on history and when a command runs (set haptic off to silence)",
        "  exit: type exit, hold 3 fingers, or hold the top-right corner",
        "",
        "More: help gestures · help · man <command>",
    )

    fun text(): String = lines().joinToString("\n")
}
