/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.2.14: documentación sin huérfanos, errores estilo bash, «did you mean» y argumentos. */
class Batch1214Test {
    private val reg = CommandsBootstrap.buildRegistry()

 // ---------------------------------------------------------------- docs

    @Test fun cadaComandoEnUnaSolaCategoria() {
        val listed = CommandDocs.CATEGORIES.flatMap { it.second }
        assertEquals("duplicados", listed.size, listed.toSet().size)
        val names = reg.all().map { it.name }.toSet()
        assertEquals("sin categoría", emptySet<String>(), names - listed.toSet())
 // crash-test solo existe en debug: en release puede faltar.
        assertEquals("categoría con comando inexistente", emptySet<String>(), listed.toSet() - names - DEBUG_ONLY)
        assertTrue(CommandDocs.grouped(reg.all()).none { it.first == "Other" })
    }

    @Test fun cadaComandoTieneEjemploValido() {
        for (c in reg.all()) {
            val ex = CommandDocs.EXAMPLES[c.name]
            assertTrue("sin ejemplo: ${c.name}", !ex.isNullOrEmpty())
            for ((line, what) in ex!!) {
                val first = line.substringBefore(' ')
                assertTrue("$line no empieza por ${c.name}", first == c.name || first in c.aliases)
                assertTrue(what.isNotBlank() && !what.endsWith("."))
            }
        }
        assertEquals(emptySet<String>(), CommandDocs.EXAMPLES.keys - reg.all().map { it.name }.toSet() - DEBUG_ONLY)
    }

    private companion object { val DEBUG_ONLY = setOf("crash-test") }

    @Test fun formatoUniformeDeUsoYResumen() {
        for (c in reg.all()) {
            assertTrue("usage ${c.name}", c.usage.startsWith(c.name))
            assertTrue("summary ${c.name}", c.summary.isNotBlank() && !c.summary.endsWith("."))
        }
    }

    @Test fun paginaDeManualConSecciones() {
        for (c in reg.all()) {
            val p = ManualTexts.render(reg, c.name)
            for (s in listOf("NOMBRE", "USO", "EJEMPLOS", "VER TAMBIÉN")) assertTrue("${c.name} sin $s", p.contains(s))
            assertTrue(p.contains("    ${c.name} - ${c.summary}"))
            if (c.aliases.isNotEmpty()) assertTrue(p.contains("TAMBIÉN"))
        }
        val index = ManualTexts.render(reg, null)
        CommandDocs.CATEGORIES.forEach { assertTrue(index.contains("${it.first}:")) }
        assertEquals("man: no hay manual para 'zzz'", ManualTexts.render(reg, "zzz"))
    }

    @Test fun descripcionSinTituloDuplicado() {
        val man = reg.find("man")!!
        val d = CommandDocs.description(man)
        assertTrue(d.none { it.startsWith("man —") })
    }

 // ---------------------------------------------------------------- errores

    @Test fun erroresEstiloBash() {
        assertEquals("todo: uso: todo add <texto>", ErrorStyle.format("todo", "Uso: todo add <texto>"))
        assertEquals("todo: no existe esa tarea", ErrorStyle.format("todo", "No existe esa tarea."))
        assertEquals("fav: no existe esa favorita", ErrorStyle.format("fav", "No existe esa favorita."))
        assertEquals("config import: bad file", ErrorStyle.format("config", "config import: bad file"))
        assertEquals("wifi: Wi-Fi apagado", ErrorStyle.format("wifi", "Wi-Fi apagado."))
        assertEquals("open: no se encuentra la app: x", ErrorStyle.format("open", "No se encuentra la app: x"))
        assertEquals("df: wait...", ErrorStyle.format("df", "wait..."))
        assertEquals("a: x\nsecond.", ErrorStyle.format("a", "x.\nsecond."))
    }

    @Test fun normalizaSoloLaPrimeraLineaDeError() {
        val r = CommandResult(
            listOf(
                OutputLine("info", OutputLine.Kind.STDOUT),
                OutputLine("No existe esa nota.", OutputLine.Kind.STDERR),
                OutputLine("Other.", OutputLine.Kind.STDERR),
            ),
            1,
        )
        val n = ErrorStyle.normalize("notes", r)
        assertEquals(listOf("info", "notes: no existe esa nota", "Other."), n.lines.map { it.text })
        assertEquals(1, n.exitCode)
        assertEquals(CommandResult.EMPTY, ErrorStyle.normalize("x", CommandResult.EMPTY))
    }

    @Test fun didYouMean() {
        val names = reg.names() + setOf("ll")
        assertEquals("help", ErrorStyle.didYouMean("hepl", names))
        assertEquals("battery", ErrorStyle.didYouMean("batery", names))
        assertEquals("theme", ErrorStyle.didYouMean("them", names))
        assertNull(ErrorStyle.didYouMean("x", names))
        assertNull(ErrorStyle.didYouMean("zzzzzzzz", names))
        assertNull(ErrorStyle.didYouMean("help", listOf("help")))
        assertEquals(1, ErrorStyle.distance("ab", "ba"))
        val r = CommandEngine.resolveAppLaunch("hepl", "hepl", emptyList(), "help") { error("no launch") }
 // el texto de bash, y la sugerencia en una segunda línea atenuada.
        assertEquals(listOf("bash: hepl: orden no encontrada", "¿Querías decir 'help'?"), r.lines.map { it.text })
        assertEquals(127, r.exitCode)
        val r2 = CommandEngine.resolveAppLaunch("qqq", "qqq", emptyList()) { error("no launch") }
        assertEquals("bash: qqq: orden no encontrada", r2.lines.single().text)
    }

 // ---------------------------------------------------------------- autocompletado

    private val src = CommandCompleter.ArgSource(
        apps = { listOf("Google Maps", "Gmail", "Camera", "Calculator") },
        hidden = { listOf("Calculator") },
        tags = { listOf("games", "work") },
    )

    private fun c(line: String) = CommandCompleter.complete(line, reg.names(), emptySet(), src)

    @Test fun completaApps() {
        assertEquals(CompleteResult.Replace("open Google Maps "), c("open goo"))
        assertEquals(CompleteResult.Replace("hide Gmail "), c("hide gm"))
        assertEquals(CompleteResult.Replace("open Ca"), c("open c"))
        assertEquals(CompleteResult.Candidates(listOf("open Calculator", "open Camera")), c("open ca"))
        assertEquals(CompleteResult.Replace("unhide Calculator "), c("unhide c"))
        assertEquals(CompleteResult.Replace("fav add Camera "), c("fav add cam"))
        assertEquals(CompleteResult.Replace("tag games add Gmail "), c("tag games add gm"))
        assertEquals(CompleteResult.Replace("sc Google Maps "), c("sc google m"))
        assertEquals(CompleteResult.None, c("open zz"))
    }

    @Test fun completaSubcomandosYValores() {
        assertEquals(CompleteResult.Replace("set app-sort "), c("set app-s"))
        assertEquals(CompleteResult.Replace("set app-sort recent "), c("set app-sort re"))
        assertEquals(CompleteResult.Candidates(listOf("on", "off", "default")), c("set wrap "))
        assertEquals(CompleteResult.None, c("set font "))
        assertEquals(CompleteResult.Replace("config export file "), c("config export f"))
        assertEquals(CompleteResult.Replace("tag games "), c("tag ga"))
        assertEquals(CompleteResult.Replace("tag games add "), c("tag games a"))
        assertEquals(CompleteResult.Replace("wifi internet "), c("wifi i"))
        assertEquals(CompleteResult.Replace("vol panel "), c("vol pa"))
        assertEquals(CompleteResult.Replace("theme silver "), c("theme sil"))
        assertEquals(CompleteResult.Replace("help gestures "), c("help gestu"))
        assertEquals(CompleteResult.None, c("set wrap on x"))
    }

    @Test fun valoresCerradosSinRangos() {
        assertEquals(emptyList<String>(), CommandCompleter.values("10-28"))
        assertEquals(emptyList<String>(), CommandCompleter.values("1-32 de [A-Za-z0-9._-]"))
        assertEquals(listOf("long", "short", "default"), CommandCompleter.values("long|short"))
    }
}

/** 1.3.0: varias órdenes en una línea. */
class ChainTest {
    @Test fun parte() {
        assertEquals(Chain.Result.Single, Chain.split("apps | grep cam"))
        assertEquals(Chain.Result.Single, Chain.split("echo 'a; b && c'"))
        assertEquals(Chain.Result.Single, Chain.split("echo a\\;b"))
        val m = Chain.split("date; battery && vol 40 || apps") as Chain.Result.Many
        assertEquals(
            listOf(Chain.Op.SEQ to "date", Chain.Op.SEQ to "battery", Chain.Op.AND to "vol 40", Chain.Op.OR to "apps"),
            m.segments.map { it.op to it.text },
        )
        assertEquals(listOf("date"), (Chain.split("date;") as Chain.Result.Many).segments.map { it.text })
        assertTrue(Chain.split("; date") is Chain.Result.Fail)
        assertTrue(Chain.split("date &&") is Chain.Result.Fail)
        assertTrue(Chain.split("a;;b") is Chain.Result.Fail)
        assertTrue(Chain.split((1..11).joinToString(";") { "date" }) is Chain.Result.Fail)
    }

    @Test fun ejecutaSegunCodigo() {
        val ran = ArrayList<String>()
        val r = Chain.run((Chain.split("ok && bad || fix ; ok && skip || x") as Chain.Result.Many).segments) {
            ran += it
            if (it == "bad") CommandResult.error("bad: no") else CommandResult.ok(it)
        }
 // ok → bad (falla) → fix (se ejecuta) → ok → skip (ok previo) → x no.
        assertEquals(listOf("ok", "bad", "fix", "ok", "skip"), ran)
        assertEquals(0, r.exitCode)
    }

    @Test fun clearYAcciones() {
        val segs = (Chain.split("a; clear; b; man x; c") as Chain.Result.Many).segments
        val r = Chain.run(segs) {
            when (it) {
                "clear" -> CommandResult(action = CommandResult.Action.CLEAR_SCREEN)
                "man x" -> CommandResult(action = CommandResult.Action.OPEN_MANUAL, actionArg = "x")
                else -> CommandResult.ok(it)
            }
        }
        assertEquals(listOf("b"), r.lines.map { it.text })
        assertEquals(CommandResult.Action.OPEN_MANUAL, r.action)
    }

    @Test fun completaTrasSeparador() {
        val reg = CommandsBootstrap.buildRegistry()
        assertEquals(CompleteResult.Replace("date && batt"), CommandCompleter.complete("date && batt", reg.names()).let {
            if (it is CompleteResult.Replace) CompleteResult.Replace(it.text.trimEnd().take(12)) else it
        })
        assertEquals(CompleteResult.Replace("date; theme toxic "), CommandCompleter.complete("date; theme tox", reg.names()))
        assertEquals(CompleteResult.None, CommandCompleter.complete("date; ", reg.names()))
    }
}

/** 1.3.0: $VAR, ${VAR} y $?. */
class VarExpansionTest {
    private val vars = mapOf("USER" to "user", "A_1" to "x y", "?" to "1")
    private fun e(s: String) = (VarExpansion.expand(s) { vars[it] } as VarExpansion.Result.Ok).line

    @Test fun expande() {
        assertEquals("echo user", e("echo \$USER"))
        assertEquals("echo user!", e("echo \${USER}!"))
        assertEquals("echo \"x y\"", e("echo \"\$A_1\""))
        assertEquals("echo 1", e("echo \$?"))
        assertEquals("echo ", e("echo \$NOPE"))
        assertEquals("echo '\$USER'", e("echo '\$USER'"))
        assertEquals("echo \\\$USER", e("echo \\\$USER"))
        assertEquals("open \$1 \$@ 5\$", e("open \$1 \$@ 5\$"))
        assertEquals("date +%F", e("date +%F"))
        assertTrue(VarExpansion.expand("echo \${USER") { null } is VarExpansion.Result.Fail)
        assertTrue(VarExpansion.expand("echo \${1x}") { null } is VarExpansion.Result.Fail)
        val big = "a".repeat(LineParser.MAX_LINE)
        assertTrue(VarExpansion.expand("\$B\$B\$B") { big } is VarExpansion.Result.Fail)
    }
}
