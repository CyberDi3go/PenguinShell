/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.fake

import android.content.Context
import io.github.cyberdi3go.penguinshell.api.EmergencyExit
import io.github.cyberdi3go.penguinshell.api.EngineEvent
import io.github.cyberdi3go.penguinshell.api.PromptInfo
import io.github.cyberdi3go.penguinshell.api.SettingsStore
import io.github.cyberdi3go.penguinshell.api.TerminalEngine
import io.github.cyberdi3go.penguinshell.ui.fastfetch.FastfetchFormatter
import io.github.cyberdi3go.penguinshell.ui.fastfetch.TerminalMetrics
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalThemes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

/**
 * Motor falso para que la UI funcione antes de que LOGICA entregue el real.
 * Órdenes: help, clear, echo, theme, settings, man, history, whoami, hostname,
 * colors, seq, sleep, home/exit/android y crash-test (simula un fallo del motor).
 */
class FakeEngine(
    context: Context,
    private val settingsStore: SettingsStore,
    private val emergencyExit: EmergencyExit,
) : TerminalEngine {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _prompt = MutableStateFlow(promptFrom())
    override val prompt: StateFlow<PromptInfo> = _prompt.asStateFlow()

    private val hist = ArrayList<String>()

    init {
        scope.launch {
            settingsStore.settings.collect { _prompt.value = promptFrom() }
        }
    }

    private fun promptFrom(): PromptInfo {
        val s = settingsStore.settings.value
        return PromptInfo(user = s.user, host = s.host, cwd = "~")
    }

    override fun execute(line: String): Flow<EngineEvent> = flow {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return@flow
        synchronized(hist) {
            if (hist.lastOrNull() != trimmed) hist.add(trimmed)
            if (hist.size > 500) hist.removeAt(0)
        }
        val parts = trimmed.split(Regex("\\s+"))
        val cmd = parts[0]
        val args = parts.drop(1)
        when (cmd) {
            "help" -> emit(EngineEvent.Output(HELP))
            "clear" -> emit(EngineEvent.Clear)
            "echo" -> emit(EngineEvent.Output(args.joinToString(" ")))
            "theme" -> {
                val id = args.firstOrNull()
                if (id == null || id.lowercase() == "list") {
                    emit(EngineEvent.Output(io.github.cyberdi3go.penguinshell.ui.theme.ThemePreview.lines(settingsStore.settings.value.themeId).joinToString("\n")))
                } else if (TerminalThemes.contains(id)) {
                    emit(EngineEvent.SetTheme(id.lowercase()))
                } else {
                    emit(EngineEvent.Output("theme: unknown theme '$id'", isError = true))
                }
            }
            "settings" -> emit(EngineEvent.OpenSettings)
            "linux" -> emit(EngineEvent.OpenLinux)
            "btop" -> emit(EngineEvent.OpenBtop)
            "htop" -> emit(EngineEvent.OpenHtop)
            "cmatrix" -> emit(EngineEvent.OpenCmatrix)
            "pipes", "pipes.sh" -> emit(EngineEvent.OpenPipes())
            "cbonsai", "bonsai" -> emit(EngineEvent.OpenBonsai(blossom = "-b" in args, infinite = "-i" in args))
            "tty-clock", "clock" -> emit(EngineEvent.OpenTtyClock(color = args.lastOrNull()?.takeIf { !it.startsWith("-") } ?: "green"))
            "man" -> emit(EngineEvent.OpenManual(args.firstOrNull()))
            "history" -> {
                val h = history()
                emit(EngineEvent.Output(h.mapIndexed { i, s -> "${(i + 1).toString().padStart(4)}  $s" }.joinToString("\n")))
            }
            "whoami" -> emit(EngineEvent.Output(settingsStore.settings.value.user))
            "hostname" -> emit(EngineEvent.Output(settingsStore.settings.value.host))
            "colors" -> {
                val sb = StringBuilder()
                for (c in 30..37) sb.append("\u001B[${c}m ${c} \u001B[0m")
                sb.append('\n')
                for (c in 90..97) sb.append("\u001B[${c}m ${c} \u001B[0m")
                sb.append('\n')
                sb.append("\u001B[1mbold\u001B[0m \u001B[4munderline\u001B[0m \u001B[7minverse\u001B[0m ")
                sb.append("\u001B[38;5;208m256:208\u001B[0m \u001B[38;2;80;250;123mrgb\u001B[0m")
                emit(EngineEvent.Output(sb.toString()))
            }
            "seq" -> {
                val n = args.firstOrNull()?.toIntOrNull()?.coerceIn(1, 10_000) ?: 10
                emit(EngineEvent.Output((1..n).joinToString("\n")))
            }
            "sleep" -> {
                val s = args.firstOrNull()?.toLongOrNull()?.coerceIn(0, 60) ?: 1
                for (i in 1..s) {
                    delay(1000)
                    emit(EngineEvent.Output("… $i s"))
                }
            }
            "home", "exit", "android", "exitlauncher" -> {
                emergencyExit.openHomeChooser(appContext)
                emit(EngineEvent.Output("Opening Android home launcher chooser..."))
            }
            "fastfetch", "neofetch" -> {
                val st = settingsStore.settings.value
                val info = FakeDeviceInfo.collect(appContext, st.user, st.host, TerminalThemes.byId(st.themeId).displayName)
                emit(EngineEvent.Output(FastfetchFormatter.render(info, TerminalThemes.byId(st.themeId), TerminalMetrics.columns.value)))
            }
            "open" -> if (args.isEmpty()) emit(EngineEvent.Output("open: missing app name.", isError = true))
            "notify-test" -> {
                @android.annotation.SuppressLint("InlinedApi")
                val perm = android.Manifest.permission.POST_NOTIFICATIONS
                val granted = android.os.Build.VERSION.SDK_INT < 33 ||
                    appContext.checkSelfPermission(perm) == android.content.pm.PackageManager.PERMISSION_GRANTED
                if (granted) emit(EngineEvent.Output("notify-test: notifications permission available (test engine sends nothing)."))
                else emit(EngineEvent.RequestPermission(perm, retryLine = "notify-test"))
            }
            "perm-test" -> emit(EngineEvent.RequestPermission(args.firstOrNull() ?: "android.permission.CAMERA"))
            "screenshot" -> emit(EngineEvent.CaptureTerminal)
            "crash-test" -> throw IllegalStateException("simulated engine failure")
            else -> emit(EngineEvent.Output("$cmd: command not found. Type 'help'.", isError = true))
        }
    }

    override fun complete(partial: String): List<String> {
        val p = partial.trimStart()
        val words = p.split(Regex("\\s+"))
        return when {
            words.size <= 1 -> COMMANDS.filter { it.startsWith(words.firstOrNull() ?: "") && it != p }
            words[0] == "theme" && words.size == 2 -> TerminalThemes.ids.filter { it.startsWith(words[1]) && it != words[1] }
            words[0] == "man" && words.size == 2 -> COMMANDS.filter { it.startsWith(words[1]) && it != words[1] }
            else -> emptyList()
        }
    }

    override fun history(): List<String> = synchronized(hist) { ArrayList(hist) }

    companion object {
        val COMMANDS = listOf(
            "help", "clear", "echo", "theme", "settings", "man", "history", "whoami",
            "hostname", "colors", "seq", "sleep", "home", "exit", "btop", "htop", "cmatrix", "pipes", "cbonsai", "tty-clock", "crash-test", "fastfetch", "open", "notify-test", "perm-test", "screenshot",
            "cal", "stopwatch", "rand", "dice", "coin", "figlet", "cowsay", "fortune", "sl", "uuidgen", "base64",
        )

        private val HELP = """
            |[1mPenguinShell[0m — test engine (UI preview)
            |  help              show this help
            |  clear             clear screen
            |  echo <text>       print text
            |  theme [id]        themes: carbon, amber-crt, green-crt, matrix…
            |  settings          open settings
            |  btop | htop       system monitors
            |  cmatrix | pipes   fullscreen visual overlays
            |  cbonsai | clock   ASCII bonsai / digital block clock
            |  man <cmd>         manual page
            |  history           command history
            |  whoami/hostname   prompt user and host
            |  colors            ANSI color test
            |  fastfetch         device info with logo
            |  seq <n>           print n lines (performance test)
            |  sleep <s>         slow command (Ctrl+C or ^C to cancel)
            |  home | exit       emergency exit to Android launcher
            |  notify-test       request notifications permission on use
            |  perm-test <p>     test closed permission allowlist
            |  screenshot        save terminal screen as PNG
            |  crash-test        simulate an engine failure
        """.trimMargin().replace("[1m", "\u001B[1m").replace("[0m", "\u001B[0m")
    }
}
