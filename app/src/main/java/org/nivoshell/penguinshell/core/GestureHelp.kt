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
        out += "Gestos (cada uno tiene una orden o tecla equivalente)"
        out += ""
        for (g in GestureMap.Gesture.values()) {
            val eq = listOfNotNull(
                g.command?.let { if (g.action == GestureMap.Action.FONT_ZOOM) "set font <n>" else it },
                g.key,
            ).joinToString(", ")
            out += "  ${g.label.padEnd(54)}${if (eq.isEmpty()) "" else eq}"
        }
        out += ""
        out += "Los deslizamientos valen en toda la pantalla (salida o línea de órdenes, con teclado o sin él):"
        out += "  derecha = completar (Tab), izquierda = borrar la línea, arriba/abajo = historial."
        out += "  Sobre una app sugerida, deslizar a la derecha o Tab escribe su nombre exacto; Intro la abre."
        out += "  Un dedo quieto unos 3 s en cualquier sitio limpia la pantalla (como clear)."
        out += "  Si lo sueltas antes, hace lo de siempre (copiar una línea o pegar en la línea de órdenes)."
        out += "  Toca el texto para mover el cursor. Ctrl fijo: la tecla Ctrl sobre el teclado."
        out += "  En programas a pantalla completa (nano, vim) deslizar no hace nada; Atrás manda Ctrl+C,"
        out += "  dos veces en 2 s = SIGTERM, tres veces = SIGKILL (solo al programa en marcha)."
        out += ""
        out += "Salir (siempre disponible): ${GestureMap.PANIC_COMMANDS.joinToString(" | ")},"
        out += "  tres dedos quietos 0,8 s o la esquina superior derecha 1,5 s."
        out += "Ajustes: settings · Paleta: palette · Ayuda: help, man <orden>"
        out += "Limpiar la pantalla: escribe clear."
        return out
    }

 /** primeros pasos; las dos primeras líneas son las del primer arranque. */
    fun start(): List<String> = listOf(
        "Te damos la bienvenida a Penguin Shell ${BuildConfig.VERSION_NAME}",
        "Una pantalla negra y una línea de órdenes. Todo empieza con unas palabras:",
        "",
        "  desliza → completa · ← borra la línea · ↑↓ historial (en toda la pantalla)",
        "  mantén una línea de la salida: copiarla · mantén el prompt: pegar · dos dedos: paleta",
        "  un dedo quieto unos 3 s: limpia la pantalla (como clear)",
        "  doble toque en la salida: ir al final · pellizco: tamaño de letra",
        "  lsapps: las apps del móvil · escribe el nombre de una para abrirla",
        if (RealLinux.ACTIVE) "  todo lo demás es Debian de verdad: ls, htop, git, ssh, apt…; si falta un programa, te propone instalarlo"
        else "  linux: instala un Debian dentro de la app (nano, vim, git, python3, apt…)",
        "  buscar <texto>: busca en la salida · copiar: copia la salida de la última orden",
        "  nano/vim: Atrás manda Ctrl+C; dos veces en 2 s para el programa; tres veces lo mata",
        "  vibración: un toque breve en el historial y al ejecutar (set haptic off la quita)",
        "  salir: escribe exit, mantén tres dedos o mantén la esquina superior derecha",
        "",
        "Más: help gestures · help · man <orden>",
    )

    fun text(): String = lines().joinToString("\n")
}
