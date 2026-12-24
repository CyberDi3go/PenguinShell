/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/**
 * En la edición completa todo lo que existe en Linux lo ejecuta Debian: el launcher solo conserva lo
 * que Linux no puede hacer (abrir apps, ajustes, linterna…). La edición sin Linux mantiene sus
 * versiones propias porque allí no hay ningún Debian que las sustituya.
 */
object RealLinux {
    val ACTIVE: Boolean = org.nivoshell.penguinshell.BuildConfig.FLAVOR == "full"

    /** Órdenes y alias del launcher que ocupan el nombre de un programa de Linux. */
    val IMITATIONS = listOf(
        "echo", "whoami", "uname", "env", "export", "unset", "date", "df", "free", "uptime",
        "fastfetch", "top", "btop", "htop", "cal", "type", "which", "seq", "rev", "base64", "uuidgen",
        "cowsay", "figlet", "fortune", "sl", "cmatrix", "pipes", "cbonsai", "tty-clock",
        // Alias de órdenes que sí se quedan (calc, search y device).
        "bc", "find", "info", "net", "xdg-open",
    )

    /**
     * Nombres que siempre son de Linux aunque el programa no esté instalado todavía: así se ofrece
     * instalarlo en vez de abrir una app de nombre parecido.
     */
    val PROGRAMS = setOf(
        "echo", "whoami", "uname", "env", "printenv", "export", "unset", "date", "df", "free", "uptime",
        "fastfetch", "neofetch", "screenfetch", "top", "btop", "htop", "atop", "iotop", "nvtop", "cal", "ncal",
        "type", "which", "seq", "rev", "base64", "uuidgen", "cowsay", "cowthink", "figlet", "toilet", "lolcat",
        "fortune", "sl", "cmatrix", "pipes", "pipes.sh", "cbonsai", "tty-clock", "bc", "dc", "ps", "ls", "id",
        "find", "info", "tail", "head", "sort", "uniq", "wc", "awk", "sed", "cut", "tr", "xargs", "tee", "du",
        "ping", "dig", "nslookup", "host", "whois", "traceroute", "mtr", "nmap", "nc", "netcat", "telnet", "ip", "ss",
        "ifconfig", "netstat", "sftp", "rsync", "ssh-keygen", "ssh-copy-id", "mosh", "tmux", "screen", "lsof", "strace",
        "htpasswd", "openssl", "gpg", "tar", "gzip", "zip", "unzip", "7z", "jq", "yq", "tree", "ncdu", "ranger", "mc",
        "emacs", "nvim", "micro", "less", "more", "file", "stat", "touch", "ln", "chown", "kill", "pkill", "pgrep",
        "killall", "pstree", "watch", "crontab", "systemctl", "service", "journalctl", "docker", "kubectl", "ansible",
        "node", "npm", "ruby", "perl", "php", "java", "javac", "go", "cargo", "rustc", "clang", "g++", "cmake", "gdb",
        "sqlite3", "psql", "mysql", "redis-cli", "ffmpeg", "lscpu", "lsblk", "dmesg", "neomutt", "lynx", "w3m",
    )

    /** Palabras corrientes: escritas solas, si hay una app que se llama exactamente así, gana la app. */
    val ALSO_APP_NAMES = setOf(
        "watch", "find", "info", "more", "host", "screen", "service", "go", "file", "java", "node", "micro", "ruby",
        "head", "tail", "cut", "sort", "docker", "ranger", "perl",
    )

    /** ¿[word] es casi una orden del launcher (`setings`)? Las palabras cortas no cuentan: `bat` no es `bt`. */
    fun looksLike(word: String, names: Collection<String>): Boolean =
        word.length >= 5 && ErrorStyle.didYouMean(word, names)?.let { ErrorStyle.distance(word.lowercase(), it) == 1 } == true

    /** Programas que también tienen una orden propia del launcher con otro cometido. */
    private val TWINS = setOf("clear", "hostname", "history", "alias", "unalias", "set")

    /**
     * Nombres que existen en los dos sitios. ¿Esta línea concreta es del launcher? Se decide por lo que
     * hace: `hostname movil` cambia el nombre guardado, `hostname` a secas lo pregunta a Debian.
     */
    fun launcherOwns(first: String, rest: String, ctx: LineRouter.Context): Boolean {
        val arg = rest.trim().substringBefore(' ')
        return when (first) {
            "set" -> !(arg.startsWith("-") || arg.startsWith("+"))
            "hostname" -> arg.isNotEmpty() && !arg.startsWith("-")
            // El trabajo lo hacen ping, dig, nc, openssl y curl; Android solo sabe sus propias direcciones.
            "red" -> arg.lowercase() in setOf("", "ip", "ayuda", "help")
            "history" -> HistoryRules.isClearCommand("$first $rest")
            "alias" -> when {
                arg.startsWith("-") -> false
                // `alias ls='ls -l'` solo tiene sentido dentro de bash.
                '=' in rest -> arg.substringBefore('=') != rest.substringAfter('=').trim(' ', '\'', '"').substringBefore(' ')
                else -> true
            }
            "unalias" -> ctx.launcherAlias(arg) != null
            "man" -> arg.isEmpty() || arg.lowercase() in ManualTexts.TOPICS ||
                (ctx.isLauncherCommand(arg) && arg !in TWINS)
            else -> true
        }
    }

    private val PLACEHOLDER = Regex("\\$([1-9@*#])")

    /** Texto de un alias con lo que se ha escrito detrás. Los huecos `$1`, `$@` y `$#` se rellenan. */
    fun expandAlias(body: String, rest: String): String {
        if (!PLACEHOLDER.containsMatchIn(body)) return if (rest.isEmpty()) body else "$body $rest"
        val args = Tokenizer.parse(rest).tokens.map { "'" + it.replace("'", "'\\''") + "'" }
        return PLACEHOLDER.replace(body) { m ->
            when (val k = m.groupValues[1]) {
                "@", "*" -> args.joinToString(" ")
                "#" -> args.size.toString()
                else -> args.getOrNull(k.toInt() - 1).orEmpty()
            }
        }.trim()
    }

    /** Órdenes del launcher que también se pueden usar dentro de Debian (ver AndroidBridge). */
    val BRIDGED = setOf(
        "open", "lsapps", "apps", "browse", "search", "share", "battery", "device", "torch", "volume",
        "brightness", "wifi", "bluetooth",
    )

    /** La línea usa sintaxis de shell fuera de comillas (tuberías, redirecciones, sustituciones…). */
    fun shellSyntax(line: String): Boolean {
        var quote = ' '
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '\\' && quote != '\'' -> i++
                quote == '\'' -> if (c == '\'') quote = ' '
                c == '`' || (c == '$' && line.getOrNull(i + 1) == '(') -> return true
                quote == '"' -> if (c == '"') quote = ' '
                c == '\'' || c == '"' -> quote = c
                c in "|;&<>" -> return true
            }
            i++
        }
        return false
    }

    /** Cadena (`;`, `&&`, `||`) hecha solo de órdenes del launcher: la resuelve él sin arrancar Debian. */
    fun launcherOnlyChain(line: String, isLauncherCommand: (String) -> Boolean): Boolean {
        val segments = (Chain.split(line) as? Chain.Result.Many)?.segments ?: return false
        return segments.all { s ->
            val first = s.text.trim().substringBefore(' ')
            isLauncherCommand(first) && !Regex("[|<>&`]|\\$\\(").containsMatchIn(s.text)
        }
    }
}
