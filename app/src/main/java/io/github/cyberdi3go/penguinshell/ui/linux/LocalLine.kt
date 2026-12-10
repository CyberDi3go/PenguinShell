/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import io.github.cyberdi3go.penguinshell.api.LinuxPhase

/**
 * con bash libre (marca válida) o arrancando, la línea de órdenes es SOLO la
 * local: nada llega a readline hasta el Intro (que manda la línea entera). Si una flecha, un `\t`,
 * Ctrl+W/Ctrl+R o un retroceso llegaran al pty, readline se quedaría con texto que la UI no ve:
 * restos pegados en pantalla, órdenes mezcladas («ls» + «grok» = «lsgrok») y ecos sin quitar.
 */
object LocalLine {
 /** ¿La edición es local? Con una orden en marcha, pantalla completa o contraseña, no: va al pty. */
    fun owns(sessionOpen: Boolean, phase: LinuxPhase, fullScreen: Boolean, password: Boolean): Boolean =
        sessionOpen && !fullScreen && !password && (phase == LinuxPhase.FREE || phase == LinuxPhase.STARTING)

 /** Ctrl+letra con la línea local: solo Ctrl+D con la línea vacía va al pty (salir, como en bash). */
    fun ctrlGoesToPty(c: Char, owns: Boolean, inputEmpty: Boolean): Boolean =
        !owns || (c.lowercaseChar() == 'd' && inputEmpty)
}
