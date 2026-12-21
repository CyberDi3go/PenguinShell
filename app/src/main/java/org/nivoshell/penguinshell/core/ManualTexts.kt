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
            lines += "Penguin Shell ${BuildConfig.VERSION_NAME} Manual"
            lines += "=".repeat(lines.first().length)
            lines += ""
            lines += "Type 'man <command>' or pick a topic."
            lines += "Exit: exit | home | android, 3-finger hold, or top-right corner."
            lines += "Gestures: man gestures · Pipes: man pipe"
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
            ?: return "man: no manual entry for '$topic'"
        return CommandDocs.page(cmd)
    }

    /** 1.2.7: tuberías de texto. */
    val PIPE = """
        |pipe — filter a command's output with |
        |
        |  apps | grep cam          lines that contain 'cam'
        |  apps | grep -i -v game   case-insensitive, lines without 'game'
        |  history | grep -c open   count matching lines
        |  history | tail 5         last 5 lines (head N: first N, default 10)
        |  apps | wc -l             count lines (-w words, -c characters)
        |  df | sort -rn            sort (-r reverse, -n by first number)
        |  history | sort | uniq -c  collapse repeats and count them
        |  echo hello | rev         reverse each line
        |  apps | tr a-z A-Z        replace characters (tr -d SET deletes them)
        |
        |Only these filters can follow |: grep, head, tail, wc, sort, uniq, rev, tr.
        |Nothing else runs on the right side. Up to 8 stages.
        |Errors are never filtered. Quote or escape a literal |: "a|b" or a\|b
        |
        |Several commands in one line:
        |  date; battery            run both
        |  open maps && vol 40      the second only if the first worked
        |  open foo || apps foo     the second only if the first failed
        |Up to 10 commands. Quote or escape a literal ; & |
    """.trimMargin()

    /** Para AppDependencies sin Context: registro fresco (solo lectura). */
    fun render(topic: String?): String = render(CommandsBootstrap.buildRegistry(), topic)
}
