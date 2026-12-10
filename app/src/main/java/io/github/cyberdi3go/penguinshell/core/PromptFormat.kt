/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

/**
 * el ÚNICO formato de prompt de la terminal, igual con Linux parado,
 * arrancando, arrancado o en la shell de root: `usuario@equipo:cwd $ ` (`root@equipo:cwd# ` en root).
 *
 * - El cwd va SIEMPRE (con Linux parado, el guardado en prefs con `~`; si no hay, `~`).
 * - El PS1 de bash ([ps1]) sale de la misma plantilla ([render] de [Segments] con `\u` y `\w`),
 * así que bash y el launcher pintan carácter a carácter lo mismo.
 * - Lo pinta un solo sitio (la UI, a partir del estado); nunca se escribe en la PTY ni sirve de
 * marca: las marcas llevan nonce ([MarkFilter]) y un prompt pintado por la app no lo tiene.
 * - El color lo decide la UI con [Segments] (mismo color en todos los estados).
 */
object PromptFormat {

 /** Partes del prompt. [symbol] es `$` (usuario) o `#` (root). */
    data class Segments(val user: String, val host: String, val cwd: String, val symbol: Char) {
        val root: Boolean get() = symbol == '#'
 /** `usuario@equipo` (lo que la UI colorea). */
        val identity: String get() = "$user@$host"
 /** Lo que va detrás de [identity]: `:cwd $ ` o `:cwd# `. */
        val tail: String get() = if (root) ":$cwd# " else ":$cwd $ "
        val text: String get() = identity + tail
    }

    fun segments(user: String, host: String, cwd: String? = null, root: Boolean = false): Segments =
        Segments(if (root) "root" else user, host, cwd?.takeIf { it.isNotEmpty() } ?: "~", if (root) '#' else '$')

    fun render(s: Segments): String = s.text

 /** [cwd] null → `~` (Linux parado sin cwd guardado). */
    fun render(user: String, host: String, cwd: String? = null, root: Boolean = false): String =
        render(segments(user, host, cwd, root))

 /**
 * PS1 de bash con la misma plantilla: `\u@equipo:\w $ ` o `\u@equipo:\w# `. El hostname va
 * validado (RFC 1123) y, además, escapado para PS1 y para ir entre comillas simples.
 */
    fun ps1(host: String, root: Boolean): String =
        render(Segments("\\u", escapePs1(HostnameRule.orDefault(host)), "\\w", if (root) '#' else '$'))

 /**
 * Prompt de las pestañas con colores ANSI del tema: `usuario@equipo` en un solo color (SGR [accent], en
 * negrita), carpeta y `$` en el color de texto por defecto y el `$` en [fail] tras un fallo. Va en
 * PROMPT_COMMAND (se recalcula en cada prompt); el hostname pasa por [escapePs1] y lo único que se expande
 * es `__tl_s`, un número puesto aquí. [accent] y [fail] se limitan a códigos SGR de color.
 */
    fun tabPromptCommand(host: String, accent: Int = 92, fail: Int = 91): String {
        val h = escapePs1(HostnameRule.orDefault(host))
        val a = sgr(accent, 92)
        val f = sgr(fail, 91)
        val ps1 = "\\[\\e[1;${a}m\\]\\u@$h\\[\\e[0m\\]:\\w \\[\\e[${'$'}{__tl_s}m\\]\\$\\[\\e[0m\\] "
        return "__tl_s=\$?; if [ \"\$__tl_s\" = 0 ]; then __tl_s=39; else __tl_s=$f; fi; PS1='$ps1'"
    }

    private fun sgr(code: Int, fallback: Int): Int = if (code in 30..37 || code in 90..97) code else fallback

 /**
 * Defensa en profundidad (el hostname ya llega validado): QUITA `\`, `$`, `` ` ``, comillas,
 * saltos y controles. No se escapan: en PS1 bash decodifica `\$` (y `\[`) ANTES de expandir
 * `$(…)`, así que un `\$(orden)` acabaría ejecutándose. Sin ellos, PS1 no puede expandir nada.
 */
    fun escapePs1(s: String): String =
        s.filter { ch -> ch >= ' ' && ch != '\u007f' && ch !in '\u0080'..'\u009f' && ch !in "\\$`'\"" }

 /** Ruta absoluta del invitado → con `~` si está dentro de [home]. Quita caracteres de control. */
    fun tildify(path: String, home: String): String {
        val p = path.filter { it >= ' ' && it != '\u007f' && it !in '\u0080'..'\u009f' }
        return when {
            home.isEmpty() || home == "/" -> p
            p == home -> "~"
            p.startsWith("$home/") -> "~" + p.substring(home.length)
            else -> p
        }
    }
}
