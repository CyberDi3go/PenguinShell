/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.api.LinuxProvider
import io.github.cyberdi3go.penguinshell.api.SettingsStore

/**
 * órdenes del launcher que tocan Linux y se resuelven en core antes del registro:
 * `set hostname <nombre>` (y `set host`, mismo valor y misma regla RFC 1123), `set linux idle
 * <1-30>` y `which <nombre>…` (dice a dónde iría cada palabra con el mismo [LineRouter]).
 */
object LinuxLauncherHooks {
 /** Solo tests. */
    @Volatile internal var providerOverride: LinuxProvider? = null

    private fun provider(): LinuxProvider =
        providerOverride ?: runCatching { io.github.cyberdi3go.penguinshell.ui.AppDependencies.linuxProvider }
            .getOrDefault(io.github.cyberdi3go.penguinshell.api.NoLinuxProvider)

 /** null = no es una de estas órdenes (sigue el registro normal). */
    fun intercept(
        name: String,
        args: List<String>,
        settings: SettingsStore?,
        env: MutableMap<String, String>,
        isLauncherCommand: (String) -> Boolean,
        appFor: (String) -> String?,
    ): CommandResult? {
        if (name == "set" && args.isNotEmpty() && (args[0] == "hostname" || args[0] == "host")) {
            return hostname(args.drop(1), settings, env)
        }
        if (name == "set" && args.size >= 2 && args[0] == "linux" && args[1] == "idle") return idle(args.drop(2))
        if (name == "which") return which(args, isLauncherCommand, appFor)
        return null
    }

 /**
 * `set hostname` y la orden `hostname <nombre>`: un solo camino. se pasa a
 * minúsculas (los nombres de equipo no distinguen), se valida con RFC 1123 y se guarda en los
 * ajustes; el prompt cambia al instante (parado o arrancado), y `/etc/hostname`, `/etc/hosts` y el
 * PS1 se reescriben ya. `uname -n` (PROOT_HOSTNAME) solo cambia al siguiente arranque: se avisa.
 */
    internal fun hostname(rest: List<String>, settings: SettingsStore?, env: MutableMap<String, String>): CommandResult {
        val cur = settings?.settings?.value?.host ?: env["HOSTNAME"] ?: HostnameRule.DEFAULT
        if (rest.isEmpty()) return CommandResult.ok("hostname = $cur")
        val v = if (rest.size == 1 && rest[0] == "default") HostnameRule.DEFAULT else rest.joinToString(" ").trim().lowercase(java.util.Locale.ROOT)
        HostnameRule.reject(v)?.let { return CommandResult.error("set: hostname: invalid name ($it; RFC 1123, 1-63)") }
        if (v == cur) return CommandResult.info("hostname: $v (unchanged)")
        settings?.update { it.copy(host = v) }
        env["HOSTNAME"] = v
        val p = provider()
        val linux = if (p.available()) p.setHostname(v).exceptionOrNull()?.let { " (Linux: ${LinuxErrors.describe(it)})" } ?: "" else ""
        val running = p.available() && runCatching { p.shellState.value.phase }.getOrNull().let {
            it == io.github.cyberdi3go.penguinshell.api.LinuxPhase.FREE || it == io.github.cyberdi3go.penguinshell.api.LinuxPhase.BUSY ||
                it == io.github.cyberdi3go.penguinshell.api.LinuxPhase.STARTING
        }
        val later = if (running && linux.isEmpty()) arrayOf(RUNNING_HOSTNAME_NOTE) else emptyArray()
        return CommandResult.info("hostname: $cur → $v$linux", *later)
    }

    const val RUNNING_HOSTNAME_NOTE = "The prompt uses it now; Linux's own 'hostname' changes the next time Linux starts."

    private fun idle(rest: List<String>): CommandResult {
        val p = provider()
        if (!p.available()) return CommandResult.error("set: linux idle: ${LineRouter.NOT_AVAILABLE}")
        val cur = p.idleMinutes()
        if (rest.isEmpty()) return CommandResult.ok("linux idle = $cur min (${IdlePolicy.MIN_MINUTES}-${IdlePolicy.MAX_MINUTES})")
        val raw = if (rest.size == 1 && rest[0] == "default") IdlePolicy.DEFAULT_MINUTES.toString() else rest.joinToString(" ")
        val n = IdlePolicy.parse(raw)
            ?: return CommandResult.error("set: linux idle: use a whole number of minutes from ${IdlePolicy.MIN_MINUTES} to ${IdlePolicy.MAX_MINUTES}")
        if (!p.setIdleMinutes(n)) return CommandResult.error("set: linux idle: could not save")
        return CommandResult.info("linux idle: $cur → $n min")
    }

 /** `which`: misma decisión que el reparto real, sin arrancar nada. */
    fun which(args: List<String>, isLauncherCommand: (String) -> Boolean, appFor: (String) -> String?): CommandResult {
        if (args.isEmpty()) return CommandResult.error("which: usage: which <name>...")
        val p = provider()
        val linux = linuxState(p)
        val ctx = LineRouter.Context(isLauncherCommand, { runCatching { p.hasGuestCommand(it) }.getOrDefault(false) }, { appFor(it) != null }, linux,
            isExactApp = { w -> appFor(w)?.let { AppMatcher.isExactLabel(w, it) } == true })
        val lines = args.take(20).map { w ->
            val word = w.take(64)
            val r = LineRouter.decide(word, ctx)
            when (r.target) {
                LineRouter.Target.LAUNCHER -> "$word: launcher command"
                LineRouter.Target.LINUX -> if (r.rootSwitch) "$word: Linux (as 'sudo -i')" else "$word: Linux command"
                LineRouter.Target.NO_LINUX -> "$word: Linux command (${r.message})"
                LineRouter.Target.APP -> "$word: app (${appFor(word.removePrefix("@")) ?: word.removePrefix("@")})"
                LineRouter.Target.UNKNOWN -> "$word: not found"
            }
        }
        return CommandResult.ok(*lines.toTypedArray())
    }

    fun linuxState(p: LinuxProvider): LineRouter.Linux = when {
        !runCatching { p.available() }.getOrDefault(false) -> LineRouter.Linux.UNAVAILABLE
        runCatching { p.shellState.value.phase }.getOrNull() == io.github.cyberdi3go.penguinshell.api.LinuxPhase.NOT_INSTALLED ->
            LineRouter.Linux.NOT_INSTALLED
        else -> LineRouter.Linux.INSTALLED
    }
}
