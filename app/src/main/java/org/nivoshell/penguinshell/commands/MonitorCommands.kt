/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult

/** `btop`: monitor moderno en vivo a pantalla completa (estética btop++, métricas reales, 0 permisos). */
class BtopCommand : Command {
    override val name = "btop"
    override val summary = "Monitor moderno en directo (CPU, RAM, batería y almacenamiento)"
    override val usage = "btop"
    override val manual = """
        |btop — monitor moderno del sistema en directo
        |
        |Uso
        |  btop
        |
        |Abre un monitor a pantalla completa como btop++, con gráficas Braille, barras
        |por núcleo, desglose de memoria, almacenamiento, batería y los hilos de esta
        |app. Solo enseña datos reales del dispositivo (sin root y sin red).
        |
        |Teclas: [+/-] intervalo, [p] pausa, [q] o Atrás para salir.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        if (args.isNotEmpty()) CommandResult.error("Uso: $usage")
        else CommandResult(action = CommandResult.Action.OPEN_BTOP)
}

/** `htop`: monitor clásico interactivo estilo Linux `htop` (métricas reales, 0 permisos). */
class HtopCommand : Command {
    override val name = "htop"
    override val summary = "Monitor clásico de sistema e hilos, al estilo de Linux"
    override val usage = "htop"
    override val manual = """
        |htop — monitor clásico e interactivo del sistema
        |
        |Uso
        |  htop
        |
        |Abre una pantalla como el htop de Linux, con los núcleos en 2 columnas,
        |barras Mem/Swp, carga media, tiempo encendido, batería y una tabla que se puede
        |ordenar y filtrar con los hilos reales de este launcher (Android oculta
        |las demás apps sin root).
        |
        |Teclas: F1 ayuda, F2 ordenar, F3 filtrar, F5 actualizar, F10/q/Atrás salir.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        if (args.isNotEmpty()) CommandResult.error("Uso: $usage")
        else CommandResult(action = CommandResult.Action.OPEN_HTOP)
}

/** `cmatrix`: abre la animación de lluvia verde estilo Matrix a pantalla completa. */
class CmatrixCommand : Command {
    override val name = "cmatrix"
    override val summary = "Lluvia de Matrix a pantalla completa"
    override val usage = "cmatrix"
    override val manual = """
        |cmatrix — lluvia de Matrix
        |
        |Uso
        |  cmatrix
        |
        |Llena la pantalla de la terminal con la lluvia verde de Matrix.
        |Pulsa q, Atrás o toca la pantalla para volver al prompt.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        if (args.isNotEmpty()) CommandResult.error("Uso: $usage")
        else CommandResult(action = CommandResult.Action.OPEN_CMATRIX)
}

/** `pipes` (`pipes.sh`): salvapantallas animado de tuberías Unicode (100 % offline, 0 permisos). */
class PipesCommand : Command {
    override val name = "pipes"
    override val aliases = listOf("pipes.sh")
    override val summary = "Salvapantallas de tuberías animadas"
    override val usage = "pipes [-p 1..8] [-t 0..2]"
    override val manual = """
        |pipes — tuberías animadas (pipes.sh)
        |
        |También: pipes.sh
        |
        |Uso
        |  pipes [-p 1..8] [-t 0..2]
        |
        |Opciones
        |  -p <1..8>   cuántas tuberías a la vez (por defecto, 5)
        |  -t <0..2>   dibujo: 0 grueso (┃━), 1 doble (║═), 2 redondeado (│─)
        |
        |Teclas: [s] dibujo, [c] limpiar, [p] pausa, [q] o Atrás para salir.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val parsed = parseArgs(args) ?: return CommandResult.error("Uso: $usage")
        return CommandResult(
            action = CommandResult.Action.OPEN_PIPES,
            actionArg = "${parsed.pipes},${parsed.style}",
        )
    }

    internal data class Options(val pipes: Int = DEFAULT_PIPES, val style: Int = DEFAULT_STYLE)

    companion object {
        const val DEFAULT_PIPES = 5
        const val DEFAULT_STYLE = 0

        internal fun parseArgs(args: List<String>): Options? {
            var pipes = DEFAULT_PIPES
            var style = DEFAULT_STYLE
            var i = 0
            while (i < args.size) {
                val a = args[i]
                when {
                    a == "-p" -> {
                        val v = args.getOrNull(++i)?.toIntOrNull() ?: return null
                        if (v !in 1..8) return null
                        pipes = v
                    }
                    a.startsWith("-p") && a.length > 2 -> {
                        val v = a.substring(2).toIntOrNull() ?: return null
                        if (v !in 1..8) return null
                        pipes = v
                    }
                    a == "-t" -> {
                        val v = args.getOrNull(++i)?.toIntOrNull() ?: return null
                        if (v !in 0..2) return null
                        style = v
                    }
                    a.startsWith("-t") && a.length > 2 -> {
                        val v = a.substring(2).toIntOrNull() ?: return null
                        if (v !in 0..2) return null
                        style = v
                    }
                    else -> return null
                }
                i++
            }
            return Options(pipes = pipes, style = style)
        }
    }
}

/** `cbonsai` (`bonsai`): árbol bonsái ASCII procedural a pantalla completa (100 % offline). */
class CbonsaiCommand : Command {
    override val name = "cbonsai"
    override val aliases = listOf("bonsai")
    override val summary = "Bonsáis ASCII que crecen al azar"
    override val usage = "cbonsai [-l] [-i] [-b]"
    override val manual = """
        |cbonsai — un bonsái ASCII al azar
        |
        |También: bonsai
        |
        |Uso
        |  cbonsai [-l] [-i] [-b]
        |
        |Opciones
        |  -l    lo ves crecer (rama a rama)
        |  -i    sin fin (hace crecer otro automáticamente)
        |  -b    cerezo en flor (pétalos rosas)
        |
        |Toca la pantalla para otro árbol; pulsa q o Atrás para salir.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val parsed = parseArgs(args) ?: return CommandResult.error("Uso: $usage")
        return CommandResult(
            action = CommandResult.Action.OPEN_BONSAI,
            actionArg = "${parsed.live},${parsed.infinite},${parsed.blossom}",
        )
    }

    internal data class Options(
        val live: Boolean = true,
        val infinite: Boolean = false,
        val blossom: Boolean = false,
    )

    companion object {
        internal fun parseArgs(args: List<String>): Options? {
            var live = true
            var infinite = false
            var blossom = false
            for (a in args) {
                if (!a.startsWith("-") || a.length < 2) return null
                for (ch in a.substring(1)) {
                    when (ch) {
                        'l' -> live = true
                        'i' -> {
                            infinite = true
                            live = true
                        }
                        'b' -> blossom = true
                        else -> return null
                    }
                }
            }
            return Options(live = live, infinite = infinite, blossom = blossom)
        }
    }
}

/** `tty-clock` (`clock`): reloj digital gigante de bloques Unicode a pantalla completa. */
class TtyClockCommand : Command {
    override val name = "tty-clock"
    override val aliases = listOf("clock")
    override val summary = "Reloj digital de bloques a pantalla completa"
    override val usage = "tty-clock [-C color]"
    override val manual = """
        |tty-clock — reloj digital a pantalla completa
        |
        |También: clock
        |
        |Uso
        |  tty-clock [-C color]
        |
        |Opciones
        |  -C <color>   green, amber, cyan, red, white, magenta, blue (o ANSI 1..7)
        |
        |Toca o pulsa c para cambiar el color; pulsa q o Atrás para salir.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val color = parseColor(args) ?: return CommandResult.error(
            "Uso: $usage (colores: ${COLORS.joinToString(", ")})",
        )
        return CommandResult(
            action = CommandResult.Action.OPEN_TTY_CLOCK,
            actionArg = color,
        )
    }

    companion object {
        val COLORS = listOf("green", "amber", "cyan", "red", "white", "magenta", "blue")

        internal fun normalizeColor(raw: String): String? = when (raw.trim().lowercase()) {
            "green", "2" -> "green"
            "amber", "yellow", "3" -> "amber"
            "cyan", "6" -> "cyan"
            "red", "1" -> "red"
            "white", "7" -> "white"
            "magenta", "5" -> "magenta"
            "blue", "4" -> "blue"
            else -> null
        }

        internal fun parseColor(args: List<String>): String? {
            if (args.isEmpty()) return "green"
            return when {
                args.size == 2 && (args[0] == "-C" || args[0] == "-c") -> normalizeColor(args[1])
                args.size == 1 && (args[0].startsWith("-C") || args[0].startsWith("-c")) && args[0].length > 2 ->
                    normalizeColor(args[0].substring(2))
                else -> null
            }
        }
    }
}

/** `font`: atajo Linux directo a `set font [10-28|default]`. */
class FontCommand : Command {
    override val name = "font"
    override val summary = "Muestra o cambia el tamaño de letra de la terminal (10-28 sp)"
    override val usage = "font [10-28|default]"
    override val manual = """
        |font — tamaño de letra de la terminal
        |
        |Uso
        |  font              muestra el tamaño actual
        |  font 16           pone la letra a 16 sp (de 10 a 28)
        |  font default      vuelve al inicial (15 sp)
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val forwarded = if (args.isEmpty()) listOf("font") else listOf("font") + args
        return SetCommand().execute(forwarded, ctx)
    }
}
