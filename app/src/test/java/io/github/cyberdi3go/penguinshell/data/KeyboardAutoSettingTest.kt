/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.data

import io.github.cyberdi3go.penguinshell.api.TerminalSettings
import io.github.cyberdi3go.penguinshell.commands.SetCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** `set keyboard auto on|off` (`TerminalSettings.keyboardAuto`, on por defecto). */
class KeyboardAutoSettingTest {
    private val builtins = setOf("set", "open", "ls")

    @Test fun onPorDefecto() {
        assertTrue(TerminalSettings().keyboardAuto)
        assertEquals("on", ConfigSchema.find("keyboard-auto")!!.default())
    }

    @Test fun setKeyboardAutoTraduceALaClave() {
        assertEquals(listOf("keyboard-auto", "off"), ConfigSchema.normalizeSetArgs(listOf("keyboard", "auto", "off")))
        assertEquals(listOf("keyboard-auto"), ConfigSchema.normalizeSetArgs(listOf("keyboard", "auto")))
        assertEquals(listOf("keyboard-auto"), ConfigSchema.normalizeSetArgs(listOf("keyboard")))
        assertEquals(listOf("header", "on"), ConfigSchema.normalizeSetArgs(listOf("header", "on")))
        val off = SetCommand.change(TerminalSettings(), "keyboard-auto", "off") as SetCommand.Outcome.Changed
        assertFalse(off.next.keyboardAuto)
        assertEquals("on", off.before)
        assertEquals("off", off.after)
        val back = SetCommand.change(off.next, "keyboard-auto", "default") as SetCommand.Outcome.Changed
        assertTrue(back.next.keyboardAuto)
        assertTrue(SetCommand.change(TerminalSettings(), "keyboard-auto", "on") is SetCommand.Outcome.Same)
    }

    @Test fun valorInvalidoSeRechaza() {
        for (v in listOf("maybe", "", "2", "onn")) {
            assertTrue(v, SetCommand.change(TerminalSettings(), "keyboard-auto", v) is SetCommand.Outcome.Invalid)
        }
    }

    @Test fun persisteYSeValidaAlImportar() {
        val s = TerminalSettings(keyboardAuto = false)
        val text = ConfigParser.render(s)
        assertTrue(text.contains("keyboard-auto = off"))
        val ok = ConfigParser.parse(text, builtins::contains, emptyMap()) as ConfigParser.Result.Ok
        assertFalse(SettingsStoreImpl.sanitize(ok.parsed.applyTo(TerminalSettings())).keyboardAuto)
 // Valor inválido en el archivo: falla la importación entera, como el resto de claves.
        assertTrue(ConfigParser.parse("keyboard-auto = quizá", builtins::contains, emptyMap()) is ConfigParser.Result.Fail)
 // Sin la clave (config antigua): se queda en on.
        val old = ConfigParser.parse("user = user", builtins::contains, emptyMap()) as ConfigParser.Result.Ok
        assertTrue(old.parsed.applyTo(TerminalSettings()).keyboardAuto)
    }

    @Test fun aparecenEnLaAyuda() {
        val man = SetCommand().manual
        assertTrue(man.contains("keyboard-auto"))
        assertTrue(man.contains("set keyboard auto off"))
    }
}
