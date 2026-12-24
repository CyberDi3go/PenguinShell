/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.AppMatcher
import org.nivoshell.penguinshell.core.CommandEngine
import org.nivoshell.penguinshell.core.CommandResult
import org.nivoshell.penguinshell.core.LineParser
import org.nivoshell.penguinshell.core.OutputLine
import org.nivoshell.penguinshell.system.AndroidController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SilentAppLaunchTest {
    private val sampleApps = listOf(
        AppMatcher.App("Chrome", "com.android.chrome"),
        AppMatcher.App("Maps", "com.google.android.apps.maps"),
        AppMatcher.App("Messages", "com.google.android.apps.messaging"),
    )

    @Test fun launchingByAppNameProducesNoOutput() {
        var launched: String? = null
        val res = CommandEngine.resolveAppLaunch("chrome", "chrome", sampleApps) { pkg ->
            launched = pkg
            AndroidController.Result.Ok("")
        }
        assertEquals("com.android.chrome", launched)
        assertEquals(0, res.exitCode)
        assertEquals(CommandResult.EMPTY, res)
        assertTrue(res.lines.isEmpty())
    }

    @Test fun launchingViaOpenCommandProducesNoOutput() {
        var launched: String? = null
        val r = OpenCommand.resolveByLabel("Chrome", sampleApps) { pkg ->
            launched = pkg
            AndroidController.Result.Ok("")
        }
        val res = OpenCommand.toCommandResult(r)
        assertEquals("com.android.chrome", launched)
        assertEquals(0, res.exitCode)
        assertTrue(res.lines.isEmpty())
    }

    @Test fun launchingViaAliasProducesNoOutput() {
        val parsed = LineParser.parse(
            "m",
            isBuiltin = { it == "open" },
            resolveAlias = { if (it == "m") "open Maps" else null },
        ) as LineParser.Result.Ok
        assertEquals("open", parsed.name)
        val r = OpenCommand.resolveByLabel(parsed.args.joinToString(" "), sampleApps) {
            AndroidController.Result.Ok("")
        }
        val res = OpenCommand.toCommandResult(r)
        assertEquals(0, res.exitCode)
        assertTrue(res.lines.isEmpty())
    }

    @Test fun launchingViaFavToCmdProducesNoOutputOnEmptyOk() {
        val res = AndroidController.Result.Ok("").toCmd()
        assertEquals(0, res.exitCode)
        assertTrue(res.lines.isEmpty())

        val withMsg = AndroidController.Result.Ok("Linterna encendida.").toCmd()
        assertEquals(listOf("Linterna encendida."), withMsg.lines.map { it.text })
    }

    @Test fun failedAppLaunchReportsSpanishError() {
        val res = CommandEngine.resolveAppLaunch("chrome", "chrome", sampleApps) { pkg ->
            AndroidController.Result.Err("No se pudo abrir $pkg")
        }
        assertEquals(1, res.exitCode)
        assertEquals(1, res.lines.size)
        assertEquals(OutputLine.Kind.STDERR, res.lines[0].kind)
        assertEquals("No se pudo abrir com.android.chrome", res.lines[0].text)

        val missing = OpenCommand.toCommandResult(
            OpenCommand.resolveByLabel("NonExistent", sampleApps) { AndroidController.Result.Ok("") },
        )
        assertEquals(1, missing.exitCode)
        assertEquals("Ninguna app coincide con 'NonExistent'.", missing.lines.single().text)
    }
}
