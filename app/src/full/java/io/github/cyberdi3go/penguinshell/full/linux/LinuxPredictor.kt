/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.full.linux

import io.github.cyberdi3go.penguinshell.api.SessionPredictor

/**
 * predicción en gris dentro de Debian. Todo local, sin red. Lógica pura: las
 * fuentes (PATH del rootfs, historial de bash, listar carpetas) se inyectan.
 *
 * Orden: historial (lo más reciente primero) > subcomando habitual > comando del PATH > ruta.
 * Devuelve solo el sufijo que falta, o null.
 */
class LinuxPredictor(
    private val commands: () -> Set<String>,
    private val history: () -> List<String>,
    private val list: (guestDir: String) -> List<String>?,
    private val home: String = "/root",
) : SessionPredictor {

    override fun predict(line: String, cwd: String?): String? {
        if (line.isBlank() || line.length > MAX_LINE || line.any { it.code < 0x20 || it.code == 0x7F }) return null
        fromHistory(line)?.let { return it }
        val start = line.length - line.trimStart().length
        val words = line.substring(start).split(' ')
        if (words.size == 1) return command(words[0])
 // Saltamos «sudo», «time»... y espacios repetidos para encontrar el comando real.
        var i = 0
        while (i < words.size - 1 && (words[i].isEmpty() || words[i] in PREFIXES)) i++
        val last = words.last()
        if (i == words.size - 1) return if (last.isEmpty()) null else command(last)
        val cmd = words[i]
        val argIndex = words.subList(i + 1, words.size).count { it.isNotEmpty() } - (if (last.isEmpty()) 0 else 1)
        val subs = SUBCOMMANDS[cmd]
        if (subs != null && argIndex == 0 && '/' !in last) {
            subs.firstOrNull { it.length > last.length && it.startsWith(last) }?.let { return it.substring(last.length) }
        }
        if (last.isEmpty() || cmd in NO_PATHS) return null
        return path(last, cwd, dirsOnly = cmd in DIRS_ONLY)
    }

    private fun fromHistory(line: String): String? {
        val h = runCatching(history).getOrDefault(emptyList())
        for (k in h.indices.reversed()) {
            val e = h[k]
            if (e.length > line.length && e.startsWith(line) && e.length <= MAX_LINE) return e.substring(line.length)
        }
        return null
    }

    private fun command(word: String): String? {
        if (word.isEmpty()) return null
        if ('/' in word || word.startsWith('~') || word.startsWith('.')) return path(word, null, dirsOnly = false)
        val names = runCatching(commands).getOrDefault(emptySet()) + BUILTINS
        val best = FAVORITES.firstOrNull { it.length > word.length && it.startsWith(word) && it in names }
            ?: names.filter { it.length > word.length && it.startsWith(word) }
                .minWithOrNull(compareBy<String>({ it.length }, { it }))
            ?: return null
        return best.substring(word.length)
    }

    private fun path(token: String, cwd: String?, dirsOnly: Boolean): String? {
        if (token.any { it in QUOTES }) return null
        if (token == "~") return "/"
        val slash = token.lastIndexOf('/')
        val dirPart = if (slash < 0) "" else token.substring(0, slash + 1)
        val name = token.substring(slash + 1)
        val base = cwd?.takeIf { it.startsWith('/') } ?: home
        val guestDir = when {
            dirPart.startsWith("/") -> dirPart
            dirPart.startsWith("~/") -> home + "/" + dirPart.substring(2)
            dirPart.startsWith("~") -> return null // ~usuario: no se predice
            else -> "$base/$dirPart"
        }
        val entries = runCatching { list(guestDir) }.getOrNull() ?: return null
        val pick = entries.asSequence()
            .filter { it.length > name.length && it.startsWith(name) }
            .filter { name.startsWith('.') || !it.startsWith('.') }
            .filter { !dirsOnly || it.endsWith('/') }
            .filter { e -> e.none { it.code < 0x20 || it.code == 0x7F || it in QUOTES || it == ' ' } }
            .sorted()
            .firstOrNull() ?: return null
        return pick.substring(name.length)
    }

    companion object {
        const val MAX_LINE = 4000
        private const val QUOTES = "'\"`\\$"
        val PREFIXES = setOf("sudo", "time", "nohup", "nice", "command", "exec")
        val BUILTINS = setOf(
            "cd", "exit", "export", "history", "source", "alias", "unalias", "type", "echo", "pwd",
            "unset", "jobs", "fg", "bg", "kill", "umask", "help", "logout", "read", "wait",
        )
 /** Los más usados ganan al empatar (p. ej. «ap» → «apt» antes que «apt-get»). */
        val FAVORITES = listOf(
            "apt", "ls", "cd", "cat", "clear", "nano", "git", "grep", "python3", "ping", "curl", "wget",
            "top", "htop", "man", "mkdir", "rm", "cp", "mv", "echo", "history", "exit", "df", "du",
            "free", "uname", "whoami", "systemctl", "ssh", "tar", "unzip", "vim", "less", "find",
        )
        val SUBCOMMANDS: Map<String, List<String>> = mapOf(
            "dnf" to listOf("install", "remove", "update", "upgrade", "search", "info", "list"),
            "apt" to listOf("update", "upgrade", "install", "search", "show", "remove", "purge", "autoremove",
                "list", "full-upgrade", "policy", "clean", "autoclean", "reinstall", "edit-sources"),
            "apt-get" to listOf("update", "upgrade", "install", "remove", "purge", "autoremove", "dist-upgrade",
                "clean", "autoclean", "download", "source"),
            "apt-cache" to listOf("search", "show", "policy", "depends", "rdepends", "showpkg", "madison"),
            "systemctl" to listOf("status", "start", "stop", "restart", "reload", "enable", "disable",
                "is-active", "is-enabled", "list-units", "list-unit-files", "daemon-reload"),
            "git" to listOf("status", "add", "commit", "push", "pull", "clone", "checkout", "switch", "branch",
                "log", "diff", "fetch", "merge", "rebase", "restore", "init", "remote", "stash", "tag", "show", "reset"),
            "pip" to listOf("install", "uninstall", "list", "show", "freeze"),
            "pip3" to listOf("install", "uninstall", "list", "show", "freeze"),
            "npm" to listOf("install", "run", "start", "test", "init", "update", "uninstall"),
            "ip" to listOf("addr", "route", "link", "neigh"),
            "dpkg" to listOf("-l", "-L", "-s", "-S", "-i", "-r", "--configure"),
        )
 /** Tras estos comandos no se predicen rutas (paquetes, servicios...). */
        val NO_PATHS = setOf("apt", "apt-get", "apt-cache", "systemctl", "service", "man", "which", "type", "ping")
        val DIRS_ONLY = setOf("cd", "pushd", "rmdir")
    }
}
