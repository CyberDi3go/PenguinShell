/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/**
 * 1.2.14: documentación uniforme. Categorías de `help`, ejemplos de `man` y la página
 * de manual con el mismo formato para todos los comandos. Lógica pura.
 * Los tests exigen que cada comando registrado tenga categoría y ejemplo (sin huérfanos).
 */
object CommandDocs {

    /** Categorías en el orden de `help`. */
    val CATEGORIES: List<Pair<String, List<String>>> = listOf(
        "Apps" to listOf("apps", "open", "fav", "tag", "hide", "unhide", "shortcuts", "uninstall"),
        "Phone" to listOf(
            "wifi", "bluetooth", "nfc", "volume", "brightness", "torch", "settings", "setdefault", "home",
            "call", "search", "browse", "share", "notif", "screenshot",
        ),
        "System" to listOf("battery", "device", "df", "free", "uptime", "uname", "top", "htop", "btop", "fastfetch", "doctor"),
        "Productivity" to listOf("notes", "todo", "notify", "timer", "stopwatch", "cal", "date", "calc", "clip", "qr"),
        "Text" to listOf("echo", "base64", "rev", "seq", "uuidgen", "rand", "coin", "dice"),
        "Shell" to listOf(
            "set", "config", "theme", "font", "username", "hostname", "whoami", "alias", "unalias",
            "export", "unset", "env", "history", "palette", "clear", "type", "which", "linux", "tab",
        ),
        "Servidores" to listOf("servidores", "ordenes", "red"),
        "Fun" to listOf("cowsay", "figlet", "fortune", "sl", "cmatrix", "pipes", "cbonsai", "tty-clock"),
        "Help" to listOf("help", "man", "licenses", "crashlog", "crash-test"),
    )

    private val categoryOf: Map<String, String> =
        CATEGORIES.flatMap { (c, names) -> names.map { it to c } }.toMap()

    fun category(name: String): String? = categoryOf[name]

    /** Comandos por categoría, en el orden de [CATEGORIES]; lo que no tenga va a «Other». */
    fun grouped(all: List<Command>): List<Pair<String, List<Command>>> {
        val byName = all.associateBy { it.name }
        val out = CATEGORIES.map { (t, names) -> t to names.mapNotNull { byName[it] } }
            .filter { it.second.isNotEmpty() }
        val rest = all.filter { category(it.name) == null }
        return if (rest.isEmpty()) out else out + ("Other" to rest)
    }

    /** Ejemplos: orden escrita tal cual y qué hace. */
    val EXAMPLES: Map<String, List<Pair<String, String>>> = mapOf(
        "apps" to listOf("apps" to "list all apps", "apps cam" to "apps whose name contains 'cam'", "apps @games" to "apps in the games group"),
        "open" to listOf("open maps" to "open Maps", "open com.android.settings" to "open by package"),
        "fav" to listOf("fav" to "list favorites", "fav add Maps" to "add a favorite", "fav 1" to "open favorite 1"),
        "tag" to listOf("tag" to "list groups", "tag games add steam" to "add Steam to games", "tag games del" to "delete the group"),
        "hide" to listOf("hide" to "list hidden apps", "hide calculator" to "hide an app"),
        "unhide" to listOf("unhide calculator" to "show it again"),
        "shortcuts" to listOf("shortcuts maps" to "list Maps shortcuts", "shortcuts maps 1" to "open the first one"),
        "uninstall" to listOf("uninstall calculator" to "open its app info to uninstall"),
        "wifi" to listOf("wifi" to "Wi-Fi panel", "wifi internet" to "internet panel"),
        "bluetooth" to listOf("bt" to "Bluetooth settings"),
        "nfc" to listOf("nfc" to "NFC panel"),
        "volume" to listOf("vol" to "show media volume", "vol 40" to "set media volume to 40%", "vol panel" to "volume panel"),
        "brightness" to listOf("brightness" to "display settings"),
        "torch" to listOf("torch" to "toggle the flashlight", "torch off" to "turn it off"),
        "settings" to listOf("settings" to "app settings", "settings battery" to "Android battery settings"),
        "setdefault" to listOf("setdefault" to "make this the home app"),
        "home" to listOf("home" to "pick another launcher"),
        "call" to listOf("call 112" to "open the dialer with 112"),
        "search" to listOf("search news today" to "web search", "search weather \$CITY" to "with a variable (see export)"),
        "browse" to listOf("browse https://example.com" to "open a URL"),
        "share" to listOf("share hello" to "share text"),
        "notif" to listOf("notif" to "notification history"),
        "screenshot" to listOf("screenshot" to "save the terminal as PNG"),
        "battery" to listOf("battery" to "battery level and status"),
        "device" to listOf("device" to "device summary"),
        "df" to listOf("df" to "storage space"),
        "free" to listOf("free" to "RAM usage"),
        "uptime" to listOf("uptime" to "time since boot"),
        "uname" to listOf("uname -a" to "all system info"),
        "top" to listOf("top" to "this app's CPU and memory"),
        "htop" to listOf("htop" to "classic monitor"),
        "btop" to listOf("btop" to "modern monitor"),
        "fastfetch" to listOf("fastfetch" to "system summary with logo"),
        "doctor" to listOf("doctor" to "quick diagnostics"),
        "notes" to listOf("notes" to "list notes", "notes add buy milk" to "add a note", "notes rm 1" to "remove note 1"),
        "todo" to listOf("todo add backup photos" to "add a task", "todo done 1" to "mark task 1 done", "todo clear done" to "remove done tasks"),
        "notify" to listOf("notify hello" to "notification now", "notify -t 10m tea" to "reminder in 10 minutes"),
        "timer" to listOf("timer 25m focus" to "25-minute timer"),
        "stopwatch" to listOf("sw start" to "start", "sw lap" to "lap time", "sw stop" to "stop"),
        "cal" to listOf("cal" to "this month", "cal 12 2026" to "December 2026"),
        "date" to listOf("date" to "local date and time", "date +%F" to "custom format", "date -u" to "UTC"),
        "calc" to listOf("calc 2^10" to "1024", "calc (3+4)*2" to "14"),
        "clip" to listOf("clip" to "show the clipboard", "clip set hello" to "copy text"),
        "qr" to listOf("qr https://example.com" to "QR code for a URL"),
        "echo" to listOf("echo hello" to "print text", "echo \$USER" to "print a variable", "echo \$?" to "exit code of the last command"),
        "base64" to listOf("base64 hello" to "encode", "base64 -d aGVsbG8=" to "decode"),
        "rev" to listOf("rev hello" to "olleh"),
        "seq" to listOf("seq 5" to "1 to 5", "seq 0 2 10" to "0 to 10 in steps of 2"),
        "uuidgen" to listOf("uuidgen" to "random UUID"),
        "rand" to listOf("rand 100" to "1 to 100", "rand 2d6" to "roll two dice", "rand coin" to "flip a coin"),
        "coin" to listOf("coin" to "heads or tails"),
        "dice" to listOf("dice" to "one six-sided die", "dice 3d20" to "three d20"),
        "set" to listOf("set" to "list settings", "set theme matrix" to "change a setting", "set app-sort recent" to "sort apps by recent use", "set keyboard auto off" to "no keyboard on open/return", "set font default" to "reset to default"),
        "config" to listOf("config" to "show the config file", "config export file" to "save it to a file", "config import" to "load a file, then config apply"),
        "theme" to listOf("theme" to "list themes", "theme amber-crt" to "switch theme"),
        "font" to listOf("font" to "show the font size", "font 18" to "set it to 18 sp"),
        "username" to listOf("username user" to "change the prompt user"),
        "hostname" to listOf("hostname phone" to "change the prompt host"),
        "whoami" to listOf("whoami" to "print the prompt user"),
        "alias" to listOf("alias" to "list aliases", "alias m='open maps'" to "create an alias"),
        "unalias" to listOf("unalias m" to "delete an alias"),
        "export" to listOf("export CITY=Madrid" to "set a session variable"),
        "unset" to listOf("unset CITY" to "remove it"),
        "env" to listOf("env" to "list session variables"),
        "history" to listOf("history" to "command history", "history 20" to "last 20 lines", "history clear" to "delete all saved history and session"),
        "palette" to listOf("palette" to "open the command palette"),
        "clear" to listOf("clear" to "clear the screen"),
        "crashlog" to listOf("crashlog" to "show the last recorded crash", "crashlog clear" to "delete the local crash log"),
        "type" to listOf("type maps" to "command, alias or app?"),
        "which" to listOf("which open" to "what a name runs"),
        "cowsay" to listOf("cowsay hello" to "a talking cow"),
        "figlet" to listOf("figlet hi" to "big letters"),
        "fortune" to listOf("fortune" to "a random fortune"),
        "sl" to listOf("sl" to "steam locomotive"),
        "cmatrix" to listOf("cmatrix" to "Matrix rain"),
        "pipes" to listOf("pipes" to "screensaver", "pipes -p 4 -t 1" to "4 pipes, double lines"),
        "cbonsai" to listOf("cbonsai -l" to "watch it grow"),
        "tty-clock" to listOf("tty-clock" to "big clock", "tty-clock -C cyan" to "in cyan"),
        "help" to listOf("help" to "commands by category", "help open" to "usage of open", "help gestures" to "gestures", "help licenses" to "licenses and notices"),
        "licenses" to listOf("licenses" to "list licenses and third-party notices"),
        "man" to listOf("man" to "manual index", "man set" to "manual for set", "man pipe" to "text filters"),
        "crash-test" to listOf("crash-test" to "test safe mode (debug)"),
        "tab" to listOf(
            "tab new" to "open another Debian terminal",
            "tab 2" to "switch to tab 2 (tab 1 is the main terminal)",
            "tab list" to "list the open tabs",
            "tab close" to "close the current tab",
        ),
        "servidores" to listOf(
            "srv" to "abre el panel de servidores",
            "srv añadir web admin@192.168.1.10" to "guarda un servidor",
            "srv web" to "entra por SSH en una pestaña nueva",
            "srv web resumen" to "sistema, memoria, disco y servicios",
            "srv estado" to "qué servidores contestan",
        ),
        "ordenes" to listOf("ordenes" to "abre tus órdenes favoritas"),
        "red" to listOf(
            "red ejemplo.com" to "lo comprueba todo de una vez",
            "red dns ejemplo.com mx" to "servidores de correo",
            "red puertos 192.168.1.10 22,80,443" to "qué puertos contestan",
            "red cert ejemplo.com" to "caducidad del certificado",
        ),
        "linux" to listOf(
            "linux install" to "install bundled Debian",
            "linux" to "start Linux now (it also starts on the first Linux command)",
            "linux reset" to "reinstall from scratch (also 'linux reinstall')",
            "linux remove" to "delete Debian",
            "linux log" to "why the last start failed",
            "linux passwd" to "set a new Linux password without the old one (Linux stopped; confirms your screen lock)",
        ),
    )

    /** Página de manual con el mismo formato para todos: NAME, SYNOPSIS, ALIASES, DESCRIPTION, EXAMPLES. */
    fun page(cmd: Command): String {
        val out = ArrayList<String>()
        out += "NAME"
        out += "    ${cmd.name} - ${cmd.summary}"
        out += ""
        out += "SYNOPSIS"
        out += "    ${cmd.usage}"
        val aliases = LineRouter.displayAliases(cmd.name, cmd.aliases)
        if (aliases.isNotEmpty()) {
            out += ""
            out += "ALIASES"
            out += "    ${aliases.joinToString(", ")}"
        }
        val body = description(cmd)
        if (body.isNotEmpty()) {
            out += ""
            out += "DESCRIPTION"
            body.forEach { out += if (it.isBlank()) "" else "    $it" }
        }
        val ex = EXAMPLES[cmd.name].orEmpty()
        if (ex.isNotEmpty()) {
            out += ""
            out += "EXAMPLES"
            val w = ex.maxOf { it.first.length }.coerceAtMost(28)
            ex.forEach { (c, what) -> out += "    ${c.padEnd(w)}  $what" }
        }
        category(cmd.name)?.let {
            out += ""
            out += "SEE ALSO"
            out += "    help (category: $it)"
        }
        return out.joinToString("\n")
    }

    /** Texto propio del comando sin su primera línea de título («name — ...») ni el resumen repetido. */
    internal fun description(cmd: Command): List<String> {
        if (cmd.manual.trim() == cmd.summary.trim()) return emptyList()
        val lines = cmd.manual.lines().toMutableList()
        val first = lines.firstOrNull()?.trim().orEmpty()
        if (first.startsWith(cmd.name) && (first.contains(" — ") || first.contains(" - "))) lines.removeAt(0)
        while (lines.isNotEmpty() && lines.first().isBlank()) lines.removeAt(0)
        while (lines.isNotEmpty() && lines.last().isBlank()) lines.removeAt(lines.size - 1)
        return lines.map { it.trimEnd() }
    }
}
