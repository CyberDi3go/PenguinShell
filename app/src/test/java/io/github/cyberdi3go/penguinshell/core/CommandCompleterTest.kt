/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandCompleterTest {
    private val cmds = listOf("home", "help", "hostname", "theme", "todo", "salir", "exit")
    private val aliases = setOf("yt", "ff")

    private fun complete(line: String) = CommandCompleter.complete(line, cmds, aliases)

    @Test fun lineaVaciaListaComandos() {
        val r = complete("") as CompleteResult.Candidates
        assertEquals(cmds.sorted(), r.names)
    }

    @Test fun comandoPorPrefijoUnico() {
        val r = complete("the") as CompleteResult.Replace
        assertEquals("theme ", r.text)
    }

    @Test fun comandoYAlias() {
        val r = complete("y") as CompleteResult.Replace
        assertEquals("yt ", r.text)
    }

    @Test fun variosCandidatos() {
        val r = complete("h") as CompleteResult.Candidates
        assertTrue(r.names.containsAll(listOf("help", "home", "hostname")))
        assertTrue("theme" !in r.names)
    }

    @Test fun prefijoComun() {
        val r = complete("ho")
        // home + hostname -> prefijo común "home" no: home vs hostname = "ho"? 
        // "home".startsWith("ho"), "hostname".startsWith("ho"), common is "home"? 
        // home vs hostname: home vs host... longestCommonPrefix is "hom"? 
        // "home" vs "hostname": h,o,m,e vs h,o,s,t -> "ho"
        // prefix is already "ho", common.length == prefix.length -> Candidates
        assertTrue(r is CompleteResult.Candidates)
        val names = (r as CompleteResult.Candidates).names
        assertEquals(listOf("home", "hostname"), names)
    }

    @Test fun subcomandoTheme() {
        val r = complete("theme mat") as CompleteResult.Replace
        assertEquals("theme matrix ", r.text)
    }

    @Test fun subcomandoTrasEspacioSinPrefijo() {
        // 1.2.14: "theme " lista los temas para elegir; "open " no lista cientos de apps.
        val r = complete("theme ") as CompleteResult.Candidates
        assertEquals(io.github.cyberdi3go.penguinshell.data.SettingsStoreImpl.THEMES.toList(), r.names)
        assertEquals(CompleteResult.None, complete("open "))
    }

    @Test fun subcomandoUnico() {
        val r = complete("theme am") as CompleteResult.Replace
        assertEquals("theme amber-crt ", r.text)
    }

    @Test fun subcomandoTodo() {
        val r = complete("todo d") as CompleteResult.Replace
        assertEquals("todo done ", r.text)
    }

    @Test fun subcomandoHelp() {
        val r = complete("help ho") as CompleteResult.Candidates
        assertEquals(listOf("home", "hostname"), r.names)
    }

    @Test fun sinCoincidencias() {
        assertEquals(CompleteResult.None, complete("zzzz"))
        assertEquals(CompleteResult.None, complete("theme z"))
    }
}
