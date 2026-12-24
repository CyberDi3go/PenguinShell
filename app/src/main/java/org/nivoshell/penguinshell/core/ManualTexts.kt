/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

import org.nivoshell.penguinshell.BuildConfig

object ManualTexts {
    /** Temas de manual que no son una orden. */
    val TOPICS = setOf("gestures", "pipe")

    fun render(registry: CommandRegistry, topic: String?): String {
        if (topic.isNullOrBlank()) {
            val lines = ArrayList<String>()
            lines += "Manual de Penguin Shell ${BuildConfig.VERSION_NAME}"
            lines += "=".repeat(lines.first().length)
            lines += ""
            lines += "Escribe 'man <orden>' o elige un tema."
            lines += "Salir: exit | home | android, 3 dedos quietos o la esquina superior derecha."
            lines += "Gestos: man gestures · Filtros: man pipe"
            lines += ""
            // 1.2.14: índice por categorías, igual que `help`.
            for ((title, cmds) in CommandDocs.grouped(registry.all())) {
                lines += "$title:"
                for (cmd in cmds) lines += "  ${cmd.name.padEnd(14)}${cmd.summary}"
                lines += ""
            }
            return lines.joinToString("\n").trimEnd()
        }
        if (topic.lowercase() == "pipe") return PIPE
        if (topic.lowercase() in TOPICS) return GestureHelp.text()
        val cmd = registry.find(topic)
            ?: return "man: no hay manual para '$topic'"
        return CommandDocs.page(cmd, registry.aliasesOf(cmd))
    }

    /** 1.2.7: tuberías de texto. */
    val PIPE = """
        |pipe — filtra la salida de una orden con |
        |
        |  apps | grep cam          líneas que contienen 'cam'
        |  apps | grep -i -v game   sin mirar mayúsculas, líneas sin 'game'
        |  history | grep -c open   cuenta las líneas que coinciden
        |  history | tail 5         las 5 últimas (head N: las N primeras; por defecto, 10)
        |  apps | wc -l             cuenta líneas (-w palabras, -c caracteres)
        |  df | sort -rn            ordena (-r al revés, -n por el primer número)
        |  history | sort | uniq -c  junta las repetidas y las cuenta
        |  echo hola | rev          da la vuelta a cada línea
        |  apps | tr a-z A-Z        cambia caracteres (tr -d GRUPO los borra)
        |
        |Detrás de | solo valen estos filtros: grep, head, tail, wc, sort, uniq, rev y tr.
        |No se ejecuta nada más a la derecha. Hasta 8 etapas.
        |Los errores nunca se filtran. Para un | literal usa comillas o barra: "a|b" o a\|b
        |
        |Varias órdenes en una línea:
        |  date; battery            ejecuta las dos
        |  open maps && vol 40      la segunda solo si la primera fue bien
        |  open foo || apps foo     la segunda solo si la primera falló
        |Hasta 10 órdenes. Para un ; & | literal usa comillas o barra
    """.trimMargin()

    /** Para AppDependencies sin Context: registro fresco (solo lectura). */
    fun render(topic: String?): String = render(CommandsBootstrap.appRegistry(), topic)
}
