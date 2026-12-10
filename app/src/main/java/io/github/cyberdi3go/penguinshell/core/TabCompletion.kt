/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.api.LinuxPhase

/**
 * TAB en la terminal única. Lógica pura.
 *
 * - Orden de Linux en marcha (o shell sin marca válida): `\t` real al PTY ([Action.RAW_TAB]).
 * - bash libre en su prompt: consulta oculta a la completion de bash ([Action.QUERY_BASH]); la
 * línea va como dato en base64, y si lleva algo que una función de completion pudiera evaluar
 * ([safeForBash] = false) no se consulta: solo completado de Kotlin.
 * - Linux parado: completado de Kotlin (launcher + caché del PATH + apps) sin arrancar nada; solo
 * se arranca bash para completar un argumento de una orden de Linux ([Action.START_AND_QUERY]).
 * TAB sobre una app o una orden del launcher nunca despierta proot.
 *
 * Los candidatos que vienen de bash son datos no confiables: se limitan en número y longitud, la
 * lista se sanea (sin control/ESC) y lo que se inserta va escapado como readline. Nunca se ejecutan.
 */
object TabCompletion {
    enum class Action { RAW_TAB, QUERY_BASH, START_AND_QUERY, OFFLINE, LAUNCHER, NONE }

 /** Caracteres que impiden consultar a bash (expansiones, redirecciones, separadores, comillas). */
    private val UNSAFE = setOf('$', '`', ';', '|', '&', '<', '>', '\n', '\r', '(', ')', '{', '}', '\\', '"', '\'', '!')

    fun safeForBash(line: String): Boolean =
        line.length <= LineParser.MAX_LINE && line.none { it in UNSAFE || it < ' ' || it == '\u007f' || it in '\u0080'..'\u009f' }

 /** Inicio de la palabra que se completa (la última, separada por espacio). */
    fun tokenStart(line: String): Int = line.lastIndexOf(' ') + 1

    fun plan(
        line: String,
        phase: LinuxPhase,
        isLauncherCommand: (String) -> Boolean,
        hasGuestCommand: (String) -> Boolean,
    ): Action {
        if (phase == LinuxPhase.BUSY || phase == LinuxPhase.STARTING || phase == LinuxPhase.STOPPING) return Action.RAW_TAB
        val t = line.trimStart()
        val firstWordOnly = ' ' !in t
        val first = t.substringBefore(' ')
        val explicitLinux = first.startsWith("!")
        val name = first.removePrefix("!")
        if (!firstWordOnly && !explicitLinux && (isLauncherCommand(name) || first.startsWith("@"))) return Action.LAUNCHER
        val linuxCmd = explicitLinux || LineRouter.isLinuxName(name, hasGuestCommand)
        return when (phase) {
            LinuxPhase.FREE -> if (safeForBash(line) && (firstWordOnly || linuxCmd)) Action.QUERY_BASH
                else if (firstWordOnly) Action.OFFLINE else Action.NONE
            LinuxPhase.STOPPED -> when {
                firstWordOnly -> Action.OFFLINE
                linuxCmd && safeForBash(line) -> Action.START_AND_QUERY
                else -> Action.NONE
            }
            else -> if (firstWordOnly) Action.OFFLINE else Action.NONE
        }
    }

 /**
 * Completado sin Linux encendido (primera palabra): órdenes del launcher, caché del PATH y apps.
 * Palabras sin escapar (la UI escapa), sin caracteres de control. `!` delante: solo Linux.
 */
    fun offline(line: String, launcher: Collection<String>, guest: Collection<String>, apps: Collection<String>): List<String> {
        val start = tokenStart(line)
        if (start != 0) return emptyList()
        val token = line
        val bang = token.startsWith("!")
        val word = token.removePrefix("!")
        val cmds = ((if (bang) emptyList() else launcher) + guest).filter { it.startsWith(word) }.toSortedSet()
        val out = cmds.map { (if (bang) "!" else "") + it }.toMutableList()
        if (!bang) apps.filter { it.startsWith(word, ignoreCase = true) && it !in cmds }.sorted().forEach { out += it }
        return out.asSequence().map { sanitize(it) }.filter { it.isNotEmpty() }.distinct().take(MarkFilter.MAX_CANDIDATES).toList()
    }

 /** Candidatos de bash (no confiables) más, en la primera palabra, [extraFirstWord]. */
    fun fromBash(line: String, raw: List<String>, extraFirstWord: Collection<String>): List<String> {
        val start = tokenStart(line)
        val word = line.substring(start)
        val all = raw.asSequence().filter { it.length <= MarkFilter.MAX_CANDIDATE_LEN }.take(MarkFilter.MAX_CANDIDATES).toMutableList()
        if (start == 0) all += extraFirstWord.filter { it.startsWith(word) }
        return all.asSequence().map { sanitize(it) }.filter { it.isNotEmpty() }.distinct().sorted().take(MarkFilter.MAX_CANDIDATES).toList()
    }

    fun commonPrefix(list: List<String>): String {
        if (list.isEmpty()) return ""
        var p = list[0]
        for (s in list) { while (!s.startsWith(p)) p = p.dropLast(1); if (p.isEmpty()) break }
        return p
    }

 /** Sin caracteres de control C0/C1, ESC ni saltos de línea (se quitan). */
    fun sanitize(s: String): String = buildString {
        for (c in s.take(MarkFilter.MAX_CANDIDATE_LEN)) if (!(c < ' ' || c == '\u007f' || c in '\u0080'..'\u009f')) append(c)
    }

    private const val META = " \t!\"#$&'()*,;<=>?[\\]^`{|}"

 /**
 * Escapado como readline: metacaracteres con `\`; si hay caracteres de control (saltos, ESC…)
 * va entero en `$'…'` con `\n`, `\e`, `\xHH`. El resultado nunca lleva caracteres de control.
 */
    fun escape(s: String): String {
        if (s.any { it < ' ' || it == '\u007f' || it in '\u0080'..'\u009f' }) {
            return buildString {
                append("$'")
                for (c in s) when {
                    c == '\n' -> append("\\n")
                    c == '\t' -> append("\\t")
                    c == '\u001b' -> append("\\e")
                    c == '\\' -> append("\\\\")
                    c == '\'' -> append("\\'")
                    c < ' ' || c == '\u007f' -> append("\\x").append(String.format("%02x", c.code))
                    c in '\u0080'..'\u009f' -> append("\\u").append(String.format("%04x", c.code))
                    else -> append(c)
                }
                append('\'')
            }
        }
        return buildString {
            for (c in s) { if (c in META) append('\\'); append(c) }
        }
    }

 /** La línea como dato para bash: base64 (alfabeto A-Z a-z 0-9 + / =). */
    fun encode(line: String): String = java.util.Base64.getEncoder().encodeToString(line.toByteArray(Charsets.UTF_8))
}
