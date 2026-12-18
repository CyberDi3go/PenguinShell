/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.api.TerminalSettings
import io.github.cyberdi3go.penguinshell.core.CommandCompleter
import io.github.cyberdi3go.penguinshell.core.CommandResult
import io.github.cyberdi3go.penguinshell.core.CommandsBootstrap
import io.github.cyberdi3go.penguinshell.core.ManualTexts
import io.github.cyberdi3go.penguinshell.data.ConfigParser
import io.github.cyberdi3go.penguinshell.data.ConfigSchema
import io.github.cyberdi3go.penguinshell.data.SettingsStoreImpl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MonitorAndPromptColorTest {

    @Test fun btopHtopCmatrixPipesCbonsaiTtyClockYFontRegistrados() {
        val reg = CommandsBootstrap.buildRegistry()
        val btop = reg.find("btop")
        val htop = reg.find("htop")
        val cmatrix = reg.find("cmatrix")
        val pipes = reg.find("pipes")
        val pipesSh = reg.find("pipes.sh")
        val cbonsai = reg.find("cbonsai")
        val bonsai = reg.find("bonsai")
        val ttyClock = reg.find("tty-clock")
        val clock = reg.find("clock")
        val font = reg.find("font")

        assertNotNull(btop)
        assertNotNull(htop)
        assertEquals("btop", btop!!.name)
        assertEquals("htop", htop!!.name)
        assertNotEquals("btop y htop deben ser comandos separados", btop, htop)
        assertTrue(btop.aliases.isEmpty())
        assertTrue(htop.aliases.isEmpty())

        assertNotNull(cmatrix)
        assertSame(pipes, pipesSh)
        assertEquals("pipes", pipes!!.name)
        assertSame(cbonsai, bonsai)
        assertEquals("cbonsai", cbonsai!!.name)
        assertSame(ttyClock, clock)
        assertEquals("tty-clock", ttyClock!!.name)
        assertNotNull(font)
        assertEquals("font", font!!.name)
    }

    @Test fun accionesYParseoDeFlagsVisuales() {
        val actions = CommandResult.Action.values().toSet()
        for (expected in listOf(
            CommandResult.Action.OPEN_BTOP,
            CommandResult.Action.OPEN_HTOP,
            CommandResult.Action.OPEN_CMATRIX,
            CommandResult.Action.OPEN_PIPES,
            CommandResult.Action.OPEN_BONSAI,
            CommandResult.Action.OPEN_TTY_CLOCK,
        )) {
            assertTrue("Falta acción $expected", expected in actions)
        }

        // pipes
        assertEquals(PipesCommand.Options(5, 0), PipesCommand.parseArgs(emptyList()))
        assertEquals(PipesCommand.Options(8, 2), PipesCommand.parseArgs(listOf("-p", "8", "-t", "2")))
        assertEquals(PipesCommand.Options(3, 1), PipesCommand.parseArgs(listOf("-p3", "-t1")))
        assertNull(PipesCommand.parseArgs(listOf("-p", "0")))
        assertNull(PipesCommand.parseArgs(listOf("-p", "9")))
        assertNull(PipesCommand.parseArgs(listOf("-t", "3")))
        assertNull(PipesCommand.parseArgs(listOf("--bad")))

        // cbonsai
        assertEquals(CbonsaiCommand.Options(live = true, infinite = false, blossom = false), CbonsaiCommand.parseArgs(emptyList()))
        assertEquals(CbonsaiCommand.Options(live = true, infinite = true, blossom = true), CbonsaiCommand.parseArgs(listOf("-lib")))
        assertEquals(CbonsaiCommand.Options(live = true, infinite = false, blossom = true), CbonsaiCommand.parseArgs(listOf("-l", "-b")))
        assertNull(CbonsaiCommand.parseArgs(listOf("-z")))
        assertNull(CbonsaiCommand.parseArgs(listOf("hola")))

        // tty-clock
        assertEquals("green", TtyClockCommand.parseColor(emptyList()))
        assertEquals("cyan", TtyClockCommand.parseColor(listOf("-C", "cyan")))
        assertEquals("amber", TtyClockCommand.parseColor(listOf("-C", "yellow")))
        assertEquals("red", TtyClockCommand.parseColor(listOf("-C1")))
        assertEquals("magenta", TtyClockCommand.parseColor(listOf("-c", "5")))
        assertNull(TtyClockCommand.parseColor(listOf("-C", "verde")))
        assertNull(TtyClockCommand.parseColor(listOf("-x")))
    }

    @Test fun promptColorPorDefectoPaletaYValidacion() {
        val defaults = TerminalSettings()
        assertEquals("default", defaults.promptColor)
        assertEquals(
            listOf("default", "green", "white", "cyan", "amber", "blue", "magenta", "red"),
            SettingsStoreImpl.PROMPT_COLORS,
        )
        assertNotNull(ConfigSchema.find("prompt-color"))

        for (color in SettingsStoreImpl.PROMPT_COLORS) {
            val sanitized = SettingsStoreImpl.sanitize(TerminalSettings(promptColor = color.uppercase()))
            assertEquals(color, sanitized.promptColor)
        }
        assertEquals("default", SettingsStoreImpl.sanitize(TerminalSettings(promptColor = "neon")).promptColor)

        val changed = SetCommand.change(defaults, "prompt-color", "green") as SetCommand.Outcome.Changed
        assertEquals("default", changed.before)
        assertEquals("green", changed.after)
        assertEquals("green", changed.next.promptColor)

        val reset = SetCommand.change(changed.next, "prompt-color", "default") as SetCommand.Outcome.Changed
        assertEquals("green", reset.before)
        assertEquals("default", reset.after)

        val invalid = SetCommand.change(defaults, "prompt-color", "verde")
        assertTrue(invalid is SetCommand.Outcome.Invalid)
    }

    @Test fun configParserRoundTripPromptColor() {
        val custom = TerminalSettings(user = "user", host = "android", promptColor = "cyan")
        val rendered = ConfigParser.render(custom)
        assertTrue(rendered.contains("prompt-color = cyan"))
        val parsed = ConfigParser.parse(rendered) as ConfigParser.Result.Ok
        val applied = parsed.parsed.applyTo(TerminalSettings())
        assertEquals("cyan", applied.promptColor)
    }

    @Test fun hideNavBarPorDefectoSetYConfigParser() {
        val defaults = TerminalSettings()
        assertTrue(defaults.hideNavBar)
        assertNotNull(ConfigSchema.find("hide-nav"))
        assertEquals("on", ConfigSchema.find("hide-nav")!!.default())

        val off = SetCommand.change(defaults, "hide-nav", "off") as SetCommand.Outcome.Changed
        assertEquals("on", off.before)
        assertEquals("off", off.after)
        assertFalse(off.next.hideNavBar)

        val backDefault = SetCommand.change(off.next, "hide-nav", "default") as SetCommand.Outcome.Changed
        assertEquals("off", backDefault.before)
        assertEquals("on", backDefault.after)
        assertTrue(backDefault.next.hideNavBar)

        assertTrue(SetCommand.change(defaults, "hide-nav", "ocultar") is SetCommand.Outcome.Invalid)

        val rendered = ConfigParser.render(off.next)
        assertTrue(rendered.contains("hide-nav = off"))
        val parsed = ConfigParser.parse(rendered) as ConfigParser.Result.Ok
        val applied = parsed.parsed.applyTo(TerminalSettings())
        assertFalse(applied.hideNavBar)

        assertTrue("hide-nav" in CommandCompleter.subcommands("set", emptyList()))
    }

    @Test fun comandosYAutocompletadoEnInglesEstiloLinux() {
        val reg = CommandsBootstrap.buildRegistry()

        val expectedLinux = listOf(
            "help", "clear", "exit", "home", "android", "settings", "apps", "open",
            "find", "info", "fastfetch", "date", "time", "battery", "uptime", "calc",
            "note", "notes", "todo", "alias", "unalias", "env", "export", "echo",
            "history", "theme", "font", "config", "set", "notify", "notif", "notifs",
            "btop", "htop", "cmatrix", "pipes", "pipes.sh", "cbonsai", "bonsai", "tty-clock", "clock",
        )
        for (cmd in expectedLinux) {
            assertNotNull("Debe existir comando Linux «$cmd»", reg.find(cmd))
        }

        val forbiddenSpanish = listOf(
            "salir", "ajustes", "notificaciones", "aviso", "linterna", "volumen",
            "brillo", "llamar", "buscar", "desinstalar", "bateria", "batería",
            "fecha", "hora", "paleta", "notas", "tareas", "favoritos", "captura",
        )
        for (es in forbiddenSpanish) {
            assertNull("No debe existir alias español «$es»", reg.find(es))
        }

        val helpSubs = CommandCompleter.subcommands("help", reg.all().map { it.name })
        assertTrue("gestures" in helpSubs)
        assertFalse("gestos" in helpSubs)
        assertTrue(CommandCompleter.subcommands("notif", emptyList()).isEmpty())
        assertEquals(listOf("-p", "-t"), CommandCompleter.subcommands("pipes", emptyList()))
        assertEquals(listOf("-l", "-i", "-b"), CommandCompleter.subcommands("cbonsai", emptyList()))
        assertEquals(listOf("-C"), CommandCompleter.subcommands("tty-clock", emptyList()))
        assertTrue("prompt-color" in CommandCompleter.subcommands("set", emptyList()))
        assertTrue("gestures" in ManualTexts.TOPICS)
        assertFalse("gestos" in ManualTexts.TOPICS)
    }
}
