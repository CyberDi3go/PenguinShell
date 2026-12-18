/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult

/** `btop`: monitor moderno en vivo a pantalla completa (estética btop++, métricas reales, 0 permisos). */
class BtopCommand : Command {
    override val name = "btop"
    override val summary = "Modern live system monitor (CPU, RAM, battery, storage)"
    override val usage = "btop"
    override val manual = """
        |btop — modern live system monitor
        |
        |Usage
        |  btop
        |
        |Opens a full-screen btop++-style monitor with Braille graphs, per-core
        |bars, memory breakdown, storage, battery telemetry, and this app's live
        |threads. Only real device metrics are displayed (no root, no network).
        |
        |Controls: [+/-] refresh interval, [p] pause, [q] or Back to quit.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        if (args.isNotEmpty()) CommandResult.error("Usage: $usage")
        else CommandResult(action = CommandResult.Action.OPEN_BTOP)
}

/** `htop`: monitor clásico interactivo estilo Linux `htop` (métricas reales, 0 permisos). */
class HtopCommand : Command {
    override val name = "htop"
    override val summary = "Classic interactive Linux-style system and thread monitor"
    override val usage = "htop"
    override val manual = """
        |htop — classic interactive system monitor
        |
        |Usage
        |  htop
        |
        |Opens a classic Linux htop-style screen with 2-column ASCII core meters,
        |Mem/Swp bars, load average, uptime, battery, and a sortable/filterable
        |table of this launcher's real live threads (other apps are hidden by
        |Android without root).
        |
        |Controls: F1 Help, F2 Sort, F3 Filter, F5 Refresh, F10/q/Back Quit.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        if (args.isNotEmpty()) CommandResult.error("Usage: $usage")
        else CommandResult(action = CommandResult.Action.OPEN_HTOP)
}

/** `cmatrix`: abre la animación de lluvia verde estilo Matrix a pantalla completa. */
class CmatrixCommand : Command {
    override val name = "cmatrix"
    override val summary = "Full-screen Matrix rain animation"
    override val usage = "cmatrix"
    override val manual = """
        |cmatrix — Matrix rain animation
        |
        |Usage
        |  cmatrix
        |
        |Starts a full-screen green Matrix rain animation inside the terminal.
        |Press q, Back, or tap the screen to exit back to the prompt.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        if (args.isNotEmpty()) CommandResult.error("Usage: $usage")
        else CommandResult(action = CommandResult.Action.OPEN_CMATRIX)
}

/** `pipes` (`pipes.sh`): salvapantallas animado de tuberías Unicode (100 % offline, 0 permisos). */
class PipesCommand : Command {
    override val name = "pipes"
    override val aliases = listOf("pipes.sh")
    override val summary = "Animated Unicode terminal pipes screensaver"
    override val usage = "pipes [-p 1..8] [-t 0..2]"
    override val manual = """
        |pipes — animated terminal pipes (pipes.sh)
        |
        |Aliases: pipes.sh
        |
        |Usage
        |  pipes [-p 1..8] [-t 0..2]
        |
        |Options
        |  -p <1..8>   number of simultaneous pipes (default: 5)
        |  -t <0..2>   pipe charset: 0 heavy (┃━), 1 double (║═), 2 rounded (│─)
        |
        |Controls: [s] style, [c] clear, [p] pause, [q] or Back to quit.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val parsed = parseArgs(args) ?: return CommandResult.error("Usage: $usage")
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
    override val summary = "Procedural ASCII bonsai tree generator"
    override val usage = "cbonsai [-l] [-i] [-b]"
    override val manual = """
        |cbonsai — procedural ASCII bonsai tree
        |
        |Aliases: bonsai
        |
        |Usage
        |  cbonsai [-l] [-i] [-b]
        |
        |Options
        |  -l    live growth animation (branch by branch)
        |  -i    infinite mode (grows a new bonsai automatically)
        |  -b    cherry blossom mode (pink petals)
        |
        |Tap the screen to grow a new tree; press q or Back to quit.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val parsed = parseArgs(args) ?: return CommandResult.error("Usage: $usage")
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
    override val summary = "Full-screen digital block clock"
    override val usage = "tty-clock [-C color]"
    override val manual = """
        |tty-clock — full-screen digital terminal clock
        |
        |Aliases: clock
        |
        |Usage
        |  tty-clock [-C color]
        |
        |Options
        |  -C <color>   green, amber, cyan, red, white, magenta, blue (or ANSI 1..7)
        |
        |Tap or press c to cycle colors; press q or Back to quit.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val color = parseColor(args) ?: return CommandResult.error(
            "Usage: $usage (colors: ${COLORS.joinToString(", ")})",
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
    override val summary = "Show or change terminal font size (10-28 sp)"
    override val usage = "font [10-28|default]"
    override val manual = """
        |font — terminal font size
        |
        |Usage
        |  font              show current size
        |  font 16           set font size to 16 sp (range 10-28)
        |  font default      reset to default (15 sp)
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val forwarded = if (args.isEmpty()) listOf("font") else listOf("font") + args
        return SetCommand().execute(forwarded, ctx)
    }
}
