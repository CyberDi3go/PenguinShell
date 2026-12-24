/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult
import org.nivoshell.penguinshell.system.AndroidController

internal fun AndroidController.Result.toCmd(): CommandResult = when (this) {
    is AndroidController.Result.Ok -> if (message.isEmpty()) CommandResult.EMPTY else CommandResult.info(message)
    is AndroidController.Result.Err -> CommandResult.error(message)
}

class TorchCommand : Command {
    override val name = "torch"
    override val aliases = listOf("flash")
    override val summary = "Enciende, apaga o cambia la linterna"
    override val usage = "torch [on|off]"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val on = when (args.firstOrNull()?.lowercase()) {
            null -> null
            "on", "1" -> true
            "off", "0" -> false
            else -> return CommandResult.error("Uso: $usage")
        }
        return ctx.android.setTorch(on).toCmd()
    }
}

class VolumeCommand : Command {
    override val name = "volume"
    override val aliases = listOf("vol")
    override val summary = "Volumen multimedia: ver, subir, bajar, silenciar o fijar un %"
    override val usage = "volume [up|down|mute|0-100|panel]"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        if (args.firstOrNull()?.lowercase() == "panel") ctx.android.openPanel("volume").toCmd()
        else ctx.android.volume(args.firstOrNull()).toCmd()
}

class WifiCommand : Command {
    override val name = "wifi"
    override val summary = "Abre el panel rápido de Wi-Fi (Android no deja a las apps cambiarlo directamente)"
    override val usage = "wifi [internet]"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        ctx.android.openPanel(if (args.firstOrNull() == "internet") "internet" else "wifi").toCmd()
}

class BluetoothCommand : Command {
    override val name = "bluetooth"
    override val aliases = listOf("bt")
    override val summary = "Abre los ajustes de Bluetooth (no hacen falta permisos)"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        ctx.android.openSettings("bluetooth").toCmd()
}

class BrightnessCommand : Command {
    override val name = "brightness"
    override val summary = "Abre los ajustes de pantalla para cambiar el brillo"
    override val manual = """
        |brightness — brillo de la pantalla
        |
        |Cambiar el brillo del sistema necesita el permiso especial WRITE_SETTINGS.
        |Para pedir los permisos mínimos, esta orden abre los ajustes de pantalla de Android.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        ctx.android.openSettings("display").toCmd()
}

class CallCommand : Command {
    override val name = "call"
    override val aliases = listOf("dial")
    override val summary = "Abre el teléfono con un número (tú pulsas Llamar; sin permisos)"
    override val usage = "call <número>"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.isEmpty()) return CommandResult.error("Uso: $usage")
        return ctx.android.dial(args.joinToString("")).toCmd()
    }
}

class SearchCommand : Command {
    override val name = "search"
    override val aliases = listOf("find", "google", "ddg")
    override val summary = "Busca en la web con la app de búsqueda del sistema"
    override val usage = "search <texto>"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val q = args.joinToString(" ").trim()
        if (q.isEmpty()) return CommandResult.error("Uso: $usage")
        return ctx.android.webSearch(q).toCmd()
    }
}

class UninstallCommand : Command {
    override val name = "uninstall"
    override val aliases = listOf("appinfo")
    override val summary = "Abre la ficha de una app para desinstalarla (tú confirmas)"
    override val usage = "uninstall <app>"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.isEmpty()) return CommandResult.error("Uso: $usage")
        return ctx.android.openAppDetails(args.joinToString(" ")).toCmd()
    }
}

class TopCommand : Command {
    override val name = "top"
    override val aliases = listOf("ps")
    override val summary = "CPU, memoria y estado de esta app (Android oculta las demás)"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val rt = Runtime.getRuntime()
        val used = rt.totalMemory() - rt.freeMemory()
        val cpuMs = android.os.Process.getElapsedCpuTime()
        return CommandResult.ok(
            "PID ${android.os.Process.myPid()}  ${ctx.appContext.packageName}",
            "Hilos: ${Thread.activeCount()}  Tiempo de CPU: ${cpuMs / 1000}s  Núcleos: ${rt.availableProcessors()}",
            "Memoria: ${human(used)} / ${human(rt.maxMemory())}",
            "Nota: desde Android 7, sin root no se pueden ver los procesos de otras apps.",
        )
    }
}
