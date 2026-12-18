/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.terminal

/**
 * Formato compartido por la entrada y el prefijo de las órdenes nuevas.
 *
 * Linux apagado o sin instalar: `usuario@equipo:~ $ ` (último cwd conocido o ~).
 * - Linux encendido: `usuario@equipo:~ $ ` (con el cwd que da la marca de prompt con nonce).
 * - root dentro de proot (`sudo -i`, `su`): `root@equipo:~# `.
 *
 * El formato corto omite usuario y equipo. Mantiene el directorio y la marca de root.
 * Los dos formatos eliminan ANSI y caracteres de control de los datos de Linux.
 */
object UnifiedPrompt {

    const val MAX_USER = 32
    const val MAX_HOST = 63
    const val MAX_CWD = 96
    const val DEFAULT_HOST = "android"

    /** Con Linux apagado también se puede mostrar el último directorio conocido. */
    data class Inputs(
        val user: String,
        val host: String,
        val linuxOn: Boolean = false,
        val cwd: String? = null,
        val root: Boolean = false,
        val compact: Boolean = false,
    )

    fun format(i: Inputs): String {
        val cwd = PromptText.shortenCwd(PromptText.sanitize(i.cwd ?: "~", 4096).ifEmpty { "~" }, MAX_CWD)
        if (i.compact) return if (i.root) "$cwd# " else "$cwd › "
        val user = if (i.root) "root" else PromptText.sanitize(i.user, MAX_USER).ifEmpty { "user" }
        val host = PromptText.sanitize(i.host, MAX_HOST).ifEmpty { DEFAULT_HOST }
        return org.nivoshell.penguinshell.core.PromptFormat.render(user, host, cwd = cwd, root = i.root)
    }

 /** Lo que sale de un PS1 de bash `user@host:cwd$ ` o `root@host:cwd# ` (ya saneado). */
    data class Parsed(val user: String, val host: String, val cwd: String, val root: Boolean)

 // usuario y equipo con las reglas de Linux/RFC 1123; el cwd sin control (ya saneado).
    private val PS1 = Regex("([a-z_][a-z0-9_-]{0,31})@([A-Za-z0-9][A-Za-z0-9-]{0,62}):([^\\s][^\\n]*?) ?([$#]) ?$")

 /**
 * Respaldo mientras LÓGICA no exponga la marca con nonce: si la línea en curso del pty es
 * uno o varios PS1 seguidos (p. ej. repintados de bash tras Ctrl+L), se queda solo con el
 * último. Solo sirve para PINTAR; nunca decide nada de seguridad ni ejecuta órdenes.
 */
    fun parseBashLine(raw: String): Parsed? {
        val clean = PromptText.sanitize(raw, 4096)
        if (clean.isEmpty()) return null
 // Último `x@y:` de la línea: lo anterior son repintados duplicados.
        val starts = Regex("[a-z_][a-z0-9_-]{0,31}@[A-Za-z0-9][A-Za-z0-9-]{0,62}:").findAll(clean).map { it.range.first }.toList()
        for (s in starts.asReversed()) {
 // El comienzo de un usuario no puede ir pegado a otra letra de usuario.
            if (s > 0 && (clean[s - 1].isLetterOrDigit() || clean[s - 1] == '_' || clean[s - 1] == '-')) continue
            val m = PS1.matchEntire(clean.substring(s)) ?: continue
            val (user, host, cwd, sig) = m.destructured
            val root = sig == "#"
            return Parsed(user, host, cwd.trimEnd(), root)
        }
        return null
    }
}

/** Saneado de todo texto que se pinta en el prompt o en listas que vienen de Linux. */
object PromptText {

    private val ANSI = Regex(
        "\u001B\\][^\u0007\u001B]*(\u0007|\u001B\\\\)?" + // OSC
            "|\u001B\\[[0-?]*[ -/]*[@-~]" + // CSI
            "|\u001B[PX^_][^\u001B]*(\u001B\\\\)?" + // DCS, SOS, PM, APC
            "|\u001B[@-Z\\\\-_]" + // ESC + una
            "|\u009B[0-?]*[ -/]*[@-~]", // CSI de 8 bits
    )

 /** Quita secuencias ANSI y cualquier control C0/C1, DEL y saltos de línea. Corta a [max]. */
    fun sanitize(s: String, max: Int = 256): String {
        if (max <= 0) return ""
        // Los nombres y directorios normales no requieren expresiones regulares ni copias.
        if (s.length <= max && s.none { isControl(it) }) return s
        val noAnsi = ANSI.replace(s, "")
        val sb = StringBuilder(minOf(noAnsi.length, max))
        for (ch in noAnsi) {
            if (isControl(ch)) continue
            sb.append(ch)
            if (sb.length >= max) break
        }
        if (sb.lastOrNull()?.isHighSurrogate() == true) sb.setLength(sb.length - 1)
        return sb.toString()
    }

    fun isControl(ch: Char): Boolean {
        val c = ch.code
        return c < 0x20 || c == 0x7F || (c in 0x80..0x9F) ||
 // Saltos y marcas de dirección que pueden falsear lo que se ve.
            c == 0x2028 || c == 0x2029 || (c in 0x202A..0x202E) || (c in 0x2066..0x2069) || c == 0x200E || c == 0x200F
    }

 /** Si el cwd es muy largo se deja el final con `…/`. */
    fun shortenCwd(cwd: String, max: Int): String {
        if (max <= 0) return ""
        if (cwd.length <= max) return cwd
        if (max <= 2) return "…"
        val tail = cwd.takeLast(max - 2).dropWhile { it.isLowSurrogate() }
        val cut = tail.indexOf('/')
        return "…" + if (cut >= 0) tail.substring(cut) else tail
    }
}

/**
 * Decide qué prompt pinta la línea de órdenes. Un solo sitio, un solo prompt.
 *
 * - Sin Linux, o con bash libre en su prompt: el prompt único ([UnifiedPrompt.format]).
 * - Con una orden de Linux en marcha que deja texto sin `\n` (p. ej. `>>> ` de python o
 * `Password: ` de sudo): esa línea, saneada y sin colores del launcher ([Resolved.plain]).
 */
object PromptSource {

    data class Resolved(val text: String, val plain: Boolean)

 /**
 * [bashIdle]: true si LÓGICA confirma con la marca con nonce que bash está libre; null si
 * aún no lo expone (se usa [UnifiedPrompt.parseBashLine] sobre [ptyLine] solo para pintar).
 * [root] y [cwd] de LÓGICA tienen prioridad sobre lo deducido de la línea.
 */
    fun resolve(
        user: String,
        host: String,
        linuxOn: Boolean,
        ptyLine: String,
        bashIdle: Boolean? = null,
        root: Boolean? = null,
        cwd: String? = null,
        compact: Boolean = false,
    ): Resolved {
        val needsFallback = bashIdle == null || root == null || cwd == null
        val parsed = if (linuxOn && bashIdle != false && needsFallback && ptyLine.isNotEmpty()) {
            UnifiedPrompt.parseBashLine(ptyLine)
        } else null
        val idle = !linuxOn || (bashIdle ?: (parsed != null || PromptText.sanitize(ptyLine).isBlank()))
        if (!idle) return Resolved(PromptText.sanitize(ptyLine, 512), plain = true)
        val inputs = UnifiedPrompt.Inputs(
            user, host, linuxOn,
            cwd = cwd ?: parsed?.cwd,
            root = linuxOn && (root ?: parsed?.root ?: false),
            compact = compact,
        )
        return Resolved(UnifiedPrompt.format(inputs), plain = false)
    }
}

/**
 * Lo que LÓGICA sabe por la marca de prompt con nonce. Valores null = aún no se sabe.
 * Debe estar respaldado por estado de Compose para que el prompt se repinte solo.
 */
interface LinuxPromptState {
 /** bash está libre en su prompt (marca con nonce válida). */
    val bashIdle: Boolean?
 /** La shell libre es la de root (`sudo -i`). */
    val root: Boolean?
 /** cwd de la última marca válida (sin sanear: la UI lo sanea). */
    val cwd: String?
 /** código de salida de la última orden de Linux (null = no se sabe). */
    val lastExit: Int? get() = null
}
