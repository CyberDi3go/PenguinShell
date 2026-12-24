// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop

internal object DesktopCommand {
    // Only the literal values below may reach the desktop PTY. Never forward a command line.
    private val targets = mapOf(
        "terminal" to "console", "archivos" to "files", "documentos" to "document",
        "descargas" to "downloads", "escritorio" to "desktopfolder",
        "editor" to "editor", "writer" to "writer", "calc" to "calc", "impress" to "impress",
        "draw" to "draw", "pdf" to "pdf", "procesos" to "tasks", "ajustes" to "settings",
        "calculadora" to "calculator", "fotos" to "images", "buscar" to "search",
        "administrar" to "admin", "ssh" to "ssh", "sonido" to "sound", "juegos" to "games",
        "mosaico" to "grid", "terminales" to "quad"
    )
    private val verbs = listOf("start", "status", "stop", "help") + targets.keys
    private val syntax = Regex("""(?:xfce|debian-ui|debian-xfce|debian[ \t]+xfce)(?:[ \t]+([a-z]+|--help))?""")
    private val command = Regex("""(xfce|debian-ui|debian-xfce|debian xfce) ([a-z]*)""")

    fun target(verb: String): String? = targets[verb]

    /** Return replacement words only. Never inspect a shell expression. */
    fun words(line: String): List<String> {
        if (line == "xf" || line == "xfc") return listOf("xfce")
        if (line.length >= 3 && line != "debian-ui" && "debian-ui".startsWith(line)) return listOf("debian-ui")
        if (line.startsWith("debian ") && "debian xfce".startsWith(line)) return listOf("xfce")
        if (line.startsWith("debian-x") && "debian-xfce".startsWith(line)) return listOf("debian-xfce")
        val prefix = command.matchEntire(line)?.groupValues?.get(2) ?: return emptyList()
        return verbs.filter { it.startsWith(prefix) }
    }

    fun predict(line: String): String? = words(line).singleOrNull()?.let { word ->
        (line.substringBeforeLast(' ', "") + (if (' ' in line) " " else "") + word).takeIf { it != line }
    }

    fun parse(input: String): String? {
        val line = input.trim(' ', '\t')
        if (line == "help debian-ui" || line == "help xfce") return "help"
        val verb = syntax.matchEntire(line)?.groupValues?.get(1) ?: return null
        return when (verb) {
            "" -> "start"
            "--help" -> "help"
            else -> verb.takeIf { it in verbs }
        }
    }

    val help: String get() = "xfce o debian-ui  ·  Abrir o recuperar el escritorio\n" +
        "xfce status  ·  Estado     xfce stop  ·  Confirmar el cierre\n" +
        "Abre una aplicación directamente, p. ej. xfce archivos o xfce writer.\n" +
        targets.keys.joinToString("  ·  ")
}
