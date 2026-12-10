/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import io.github.cyberdi3go.penguinshell.ui.terminal.HistoryCursor
import org.junit.Test

/**
 * deslizar → / Tab rellena SOLO el nombre exacto de la app (nunca `open`). Intro la abre,
 * también si el nombre choca con LINUX_COMMON, un builtin o caracteres que el router veta,
 * mientras el usuario no edite la línea. Nada se abre sin Intro.
 */
class R29CoreTest {

    private fun ghost(label: String, pkg: String = "x.${label.lowercase()}") =
        AppGhost.Ghost(AppMatcher.App(label, pkg), suffix = "rest")

    private fun ctx(label: String) = LineRouter.Context(
        isLauncherCommand = { it == "open" || it == "clear" || it == "notes" },
 // Un builtin (`cd`, `echo`) no suele estar en la caché del PATH; si lo metemos,
 // el choque exacto lo trataría como app. Aquí solo coinciden órdenes reales.
        hasGuestCommand = { it in setOf("nano", "vim", "git") ||
            (it == label.lowercase() && it !in AppGhost.BASH_BUILTINS) },
        isApp = { AppMatcher.isExactLabel(it, label) },
        linux = LineRouter.Linux.INSTALLED,
        isExactApp = { AppMatcher.isExactLabel(it, label) },
        linuxRunning = true,
    )

    @Test fun rellenaSoloElNombreNuncaOpenYNadaSeEjecuta() {
        for (label in listOf("WhatsApp", "PS App", "Nano", "C&A", "A/B", "foo.bar", "X-Y")) {
            val g = ghost(label)
            val line = AcceptSuggestion.appLine(g)
            assertEquals(label, line)
            assertFalse("no se escribe la orden open: $line", line.startsWith("open ") || line.startsWith("open\t"))
            val mark = AcceptSuggestion.mark(g)
            assertEquals(label, mark.line)
            assertEquals("", mark.ghost.suffix) // la línea ya está completa
        }
    }

    @Test fun introAbreLaAppAceptadaAunqueElRouterNoLaTomaria() {
 // Casos en los que LineRouter NO iría a APP (o podría no ir), pero Intro SÍ abre la marcada.
        val cases = listOf(
            "nano",   // LINUX_COMMON
            "vim",    // LINUX_COMMON
            "cd",     // builtin de bash
            "echo",   // builtin
            "A/B",    // barra (ruta / carácter vetado)
            "foo.bar",
            "C&A",    // metacaracter de shell
            "-Weird", // parece una opción
        )
        for (label in cases) {
            val g = ghost(label)
            val mark = AcceptSuggestion.mark(g)
            val isCommand = { w: String ->
                w.lowercase() in LineRouter.LINUX_COMMON || w in AppGhost.BASH_BUILTINS
            }
            val may = EnterAppGhost.mayBeApp(label, isCommand)
            val action = EnterAppGhost.decide(label, cachedFor = "na", cached = null, mayBeApp = may, accepted = mark)
            assertTrue("$label: Intro debe abrir la app marcada (mayBeApp=$may)", action is EnterAppGhost.Action.UseCached)
            assertEquals(label, (action as EnterAppGhost.Action.UseCached).ghost.app.label)
 // Sin la marca, Intro no debe abrir (el router/mayBeApp no basta).
            val without = EnterAppGhost.decide(label, cachedFor = "na", cached = null, mayBeApp = may, accepted = null)
            assertFalse("$label: sin marca no se abre sola", without is EnterAppGhost.Action.UseCached)
        }
 // Comprobación explícita del router: `nano` y `cd` van a Linux, no a la app.
        assertEquals(LineRouter.Target.LINUX, LineRouter.decide("nano", ctx("nano")).target)
        assertEquals(LineRouter.Target.LINUX, LineRouter.decide("cd", ctx("cd")).target)
    }

    @Test fun siElUsuarioEditaSeCaeLaMarca() {
        val mark = AcceptSuggestion.mark(ghost("nano"))
        assertTrue(AcceptSuggestion.holds(mark, "nano"))
        assertFalse(AcceptSuggestion.holds(mark, "nan"))
        assertFalse(AcceptSuggestion.holds(mark, "nano "))
        assertFalse(AcceptSuggestion.holds(mark, "open nano"))
        assertFalse(AcceptSuggestion.holds(null, "nano"))
        val edited = EnterAppGhost.decide("nan", cachedFor = "nan", cached = null, mayBeApp = false, accepted = mark)
        assertEquals(EnterAppGhost.Action.Skip, edited)
    }

    @Test fun unNombreNormalSigueAbriendoseConIntro() {
        val mark = AcceptSuggestion.mark(ghost("WhatsApp"))
        assertEquals("WhatsApp", mark.line)
        val action = EnterAppGhost.decide("WhatsApp", "WhatsApp", mark.ghost, mayBeApp = true, accepted = mark)
        assertTrue(action is EnterAppGhost.Action.UseCached)
 // El router también lo tomaría como app (nombre exacto inocente).
        assertEquals(LineRouter.Target.APP, LineRouter.decide("WhatsApp", ctx("WhatsApp")).target)
        assertEquals(LineRouter.Target.APP, LineRouter.decide("PS App", ctx("PS App")).target)
    }

    @Test fun ayudaYLeyendaNoMencionanOpenEnElFlujoDeTab() {
        val help = GestureHelp.text()
        val start = GestureHelp.start().joinToString("\n")
        val legend = GestureMap.LEGEND.joinToString("\n")
        assertTrue("explica el relleno del nombre", "exact app name" in help)
        for (t in listOf(help, start, legend)) {
            assertFalse("la ayuda de gestos no enseña a escribir open: $t", "open <" in t || "fills open" in t || "`open`" in t)
        }
 // La orden `open` sigue existiendo (no es este flujo).
        assertTrue(GestureMap.onSuggestionTap("open WhatsApp", { false }) is GestureMap.Tap.Run)
    }

    @Test fun historialConLaMismaLineaTiraLaMarca() {
        val mark = AcceptSuggestion.mark(ghost("nano"))
 // El relleno que la creó la conserva, comparado con el texto actual.
        assertEquals(mark, AcceptSuggestion.retain(mark, "nano", fromAcceptFill = true))
        assertTrue(AcceptSuggestion.holds(mark, "nano"))

 // El historial vuelve a dejar exactamente «nano»: es otro cambio de línea, la marca se cae.
        val cursor = HistoryCursor()
        val recalled = cursor.prev(listOf("ls", "nano"), "nano")
        assertEquals("nano", recalled)
        val after = AcceptSuggestion.retain(mark, recalled!!, fromAcceptFill = false)
        assertEquals(null, after)
        val action = EnterAppGhost.decide(
            recalled, cachedFor = "na", cached = null, mayBeApp = false, accepted = after,
        )
        assertFalse("Intro no debe abrir la app tras el historial", action is EnterAppGhost.Action.UseCached)
        assertEquals(LineRouter.Target.LINUX, LineRouter.decide(recalled, ctx("nano")).target)
    }

    @Test fun pegarLaMismaLineaTiraLaMarca() {
        val mark = AcceptSuggestion.mark(ghost("nano"))
        assertEquals(mark, AcceptSuggestion.retain(mark, "nano", fromAcceptFill = true))

 // Sustituye toda la línea por el mismo texto (portapapeles = «nano»).
        val (replaced, _) = PasteRules.insert("nano", 0, "nano".length, "nano")
        assertEquals("nano", replaced)
        val afterReplace = AcceptSuggestion.retain(mark, replaced, fromAcceptFill = false)
        assertEquals(null, afterReplace)
        val action = EnterAppGhost.decide(
            replaced, cachedFor = "na", cached = null, mayBeApp = false, accepted = afterReplace,
        )
        assertFalse("Intro no debe abrir la app tras pegar", action is EnterAppGhost.Action.UseCached)

 // Pegar «nano» en una línea vacía también es un cambio que no es el relleno.
        val (pasted, _) = PasteRules.insert("", 0, 0, "nano")
        assertEquals("nano", pasted)
        assertEquals(null, AcceptSuggestion.retain(mark, pasted, fromAcceptFill = false))
    }
}
