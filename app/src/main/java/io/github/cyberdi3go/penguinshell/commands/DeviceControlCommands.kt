/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult
import io.github.cyberdi3go.penguinshell.system.AndroidController

internal fun AndroidController.Result.toCmd(): CommandResult = when (this) {
    is AndroidController.Result.Ok -> if (message.isEmpty()) CommandResult.EMPTY else CommandResult.info(message)
    is AndroidController.Result.Err -> CommandResult.error(message)
}

class TorchCommand : Command {
    override val name = "torch"
    override val aliases = listOf("flash")
    override val summary = "Turn flashlight on, off, or toggle"
    override val usage = "torch [on|off]"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val on = when (args.firstOrNull()?.lowercase()) {
            null -> null
            "on", "1" -> true
            "off", "0" -> false
            else -> return CommandResult.error("Usage: $usage")
        }
        return ctx.android.setTorch(on).toCmd()
    }
}

class VolumeCommand : Command {
    override val name = "volume"
    override val aliases = listOf("vol")
    override val summary = "Media volume: view, raise, lower, mute, or set %"
    override val usage = "volume [up|down|mute|0-100|panel]"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        if (args.firstOrNull()?.lowercase() == "panel") ctx.android.openPanel("volume").toCmd()
        else ctx.android.volume(args.firstOrNull()).toCmd()
}

class WifiCommand : Command {
    override val name = "wifi"
    override val summary = "Open quick Wi-Fi panel (Android restricts apps from toggling it directly)"
    override val usage = "wifi [internet]"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        ctx.android.openPanel(if (args.firstOrNull() == "internet") "internet" else "wifi").toCmd()
}

class BluetoothCommand : Command {
    override val name = "bluetooth"
    override val aliases = listOf("bt")
    override val summary = "Open Bluetooth settings (no Bluetooth permissions needed)"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        ctx.android.openSettings("bluetooth").toCmd()
}

class BrightnessCommand : Command {
    override val name = "brightness"
    override val summary = "Open display settings for brightness"
    override val manual = """
        |brightness — display brightness
        |
        |Changing system brightness requires the special WRITE_SETTINGS permission.
        |To keep permissions minimal, this command opens Android display settings.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        ctx.android.openSettings("display").toCmd()
}

class CallCommand : Command {
    override val name = "call"
    override val aliases = listOf("dial")
    override val summary = "Open dialer with a number (you tap Call; no permissions)"
    override val usage = "call <number>"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.isEmpty()) return CommandResult.error("Usage: $usage")
        return ctx.android.dial(args.joinToString("")).toCmd()
    }
}

class SearchCommand : Command {
    override val name = "search"
    override val aliases = listOf("find", "google", "ddg")
    override val summary = "Search the web using the system search app"
    override val usage = "search <query>"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val q = args.joinToString(" ").trim()
        if (q.isEmpty()) return CommandResult.error("Usage: $usage")
        return ctx.android.webSearch(q).toCmd()
    }
}

class UninstallCommand : Command {
    override val name = "uninstall"
    override val aliases = listOf("appinfo")
    override val summary = "Open an app's info page to uninstall it (you confirm)"
    override val usage = "uninstall <app>"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.isEmpty()) return CommandResult.error("Usage: $usage")
        return ctx.android.openAppDetails(args.joinToString(" ")).toCmd()
    }
}

class TopCommand : Command {
    override val name = "top"
    override val aliases = listOf("ps")
    override val summary = "CPU, memory, and status of this app (Android hides other apps)"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val rt = Runtime.getRuntime()
        val used = rt.totalMemory() - rt.freeMemory()
        val cpuMs = android.os.Process.getElapsedCpuTime()
        return CommandResult.ok(
            "PID ${android.os.Process.myPid()}  ${ctx.appContext.packageName}",
            "Threads: ${Thread.activeCount()}  CPU time: ${cpuMs / 1000}s  Cores: ${rt.availableProcessors()}",
            "Heap: ${human(used)} / ${human(rt.maxMemory())}",
            "Note: since Android 7, non-root apps cannot list other apps' processes.",
        )
    }
}
