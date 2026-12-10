/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.api.Completion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** -d (§24.9): lo que vería la terminal con el eco de readline, y el parseo/escapado del TAB. Lógica pura. */
class R7EchoWordTest {
 // ------------------------------------------------------------------ EchoLine
    @Test fun echoSimpleYSaltoDeLinea() {
        assertEquals("ls", EchoLine.view("ls\r", 40))
        assertEquals("echo ls", EchoLine.view("echo ls", 80))
        assertEquals("", EchoLine.view("", 80))
    }

    @Test fun echoAplicaCrBackspaceYBorrado() {
 // Capturas de BUILD: flecha arriba + Ctrl+U y luego «grok»; retroceso con \b ESC[K.
        assertEquals("grok", EchoLine.view("ls\r\u001b[Kgrok\r", 97))
        assertEquals("ls", EchoLine.view("ls -la\b\u001b[K\b\u001b[K\b\u001b[K\b\u001b[K", 97))
        assertEquals("echo ok", EchoLine.view("ls -la\u0008\u001b[K\r\u001b[Kecho ok", 40))
 // Bell de un TAB crudo antes del eco.
        assertEquals("grok", EchoLine.view("\u0007grok\r", 97))
    }

    @Test fun echoIgnoraBracketedPasteYColores() {
        assertEquals("ls", EchoLine.view("\u001b[?2004hls\u001b[?2004l\r", 40))
        assertEquals("ls", EchoLine.view("\u001b[01;34mls\u001b[0m", 40))
        assertEquals("ls", EchoLine.view("\u001b]0;titulo\u0007ls", 40))
    }

    @Test fun echoLineaMasAnchaQueLaPantallaConSaltoDeReadline() {
        val digits = "0123456789".repeat(10)
 // readline a 40 columnas (captura larga-40x20-char): ` \r` al pasar del ancho.
        val raw = "echo 01234567890123456789012345678901234 \r5678901234567890123456789012345678901234 \r5678901234567890123456789\r"
        assertEquals("echo $digits", EchoLine.view(raw, 40))
 // Sin esos saltos (línea escrita de golpe y envuelta por la propia terminal) sale igual.
        assertEquals("echo $digits", EchoLine.view("echo $digits", 40))
 // Justo en el borde del ancho: el espacio del salto no queda al final.
        assertEquals("a".repeat(40), EchoLine.view("a".repeat(40) + " \r", 40))
    }

    @Test fun echoNoConfundeOtraLineaConLaOrden() {
 // El eco es `echo ls`; la salida `ls` es otra línea y nunca es «el eco».
        assertFalse(EchoLine.view("ls", 80) == "echo ls")
        assertFalse(EchoLine.view("lsgrok\r", 97) == "grok")
    }

 // ------------------------------------------------------------------ WordCompletion.target
    private fun t(line: String, cursor: Int = line.length) = WordCompletion.target(line, cursor)

    @Test fun palabraYTipo() {
        assertEquals(Completion.Kind.COMMAND, t("ls")!!.kind)
        assertEquals("ls", t("ls")!!.literal)
        assertEquals(Completion.Kind.PATH, t("cd /us")!!.kind)
        assertEquals("/us", t("cd /us")!!.literal)
        assertEquals(3, t("cd /us")!!.start)
        assertEquals(Completion.Kind.COMMAND, t("ls; gre")!!.kind)
        assertEquals(Completion.Kind.COMMAND, t("cat x | gre")!!.kind)
        assertEquals(Completion.Kind.PATH, t("cat x > /tm")!!.kind)
        assertEquals("", t("ls ")!!.literal)
        assertEquals(Completion.Kind.PATH, t("ls ")!!.kind)
 // El cursor en mitad de la línea: solo cuenta lo de su izquierda.
        assertEquals("/u", t("cd /usr/lib", 5)!!.literal)
    }

    @Test fun escapesYComillasSeDesescapan() {
        assertEquals("/tmp/My Dir/x", t("ls /tmp/My\\ Dir/x")!!.literal)
        assertEquals("/tmp/My Dir/x", t("ls '/tmp/My Dir/x'")!!.literal)
        assertEquals("/tmp/My Dir/x", t("ls \"/tmp/My Dir/x\"")!!.literal)
        assertEquals("a\$b", t("ls a\\\$b")!!.literal)
        assertEquals("a\$b", t("ls 'a\$b'")!!.literal)
        assertEquals("~/Do", t("ls ~/Do")!!.literal)
    }

    @Test fun palabrasPeligrosasNoSeCompletan() {
        for (l in listOf("ls \$(touch /tmp/x)", "ls `touch /tmp/x`", "ls \$HOME/a", "ls \"\$HOME/a\"", "ls *", "ls a?", "ls [a", "ls (a",
            "ls {a,b}", "ls 'sin cerrar", "ls \"sin cerrar", "ls a\\", "ls a\nb", "ls a\u0001b", "ls !!")) assertNull(l, t(l))
        assertNull(t("ls " + "a".repeat(WordCompletion.MAX_WORD + 1)))
 // Entre comillas simples o con escape, `$` y la comilla invertida son texto.
        assertNotNull(t("ls '\$(touch x)'"))
        assertNotNull(t("ls \\\$\\(x"))
    }

 // ------------------------------------------------------------------ build / escape
    @Test fun escapeComoBash() {
        assertEquals("My\\ Dir/", WordCompletion.escape("My Dir/", false))
        assertEquals("a\\\$b", WordCompletion.escape("a\$b", false))
        assertEquals("semi\\;colon", WordCompletion.escape("semi;colon", false))
        assertEquals("q\\\"u\\'o\\\\e", WordCompletion.escape("q\"u'o\\e", false))
        assertEquals("\\~x", WordCompletion.escape("~x", false))
        assertEquals("~/a\\ b", WordCompletion.escape("~/a b", true))
 // Con salto de línea o ESC: `$'…'`, nunca un carácter de control.
        val nl = WordCompletion.escape("a\nb", false)
        assertEquals("\$'a\\nb'", nl)
        assertTrue(WordCompletion.escape("x\u001by", false).none { it < ' ' })
    }

    @Test fun buildCandidatosPrefijoComunUnicoYTruncado() {
        val target = t("cd /us")!!
        val one = WordCompletion.build(target, listOf("/usr/"))
        assertEquals(listOf("/usr/"), one.candidates)
        assertTrue(one.unique && one.isDirectory)
        assertEquals("/usr/", one.insert)
        val file = WordCompletion.build(t("ls /tmp/a")!!, listOf("/tmp/a.txt"))
        assertEquals("/tmp/a.txt ", file.insert)
        val many = WordCompletion.build(t("ls")!!, listOf("lsblk", "ls", "lscpu"))
        assertEquals(listOf("ls", "lsblk", "lscpu"), many.candidates)
        assertEquals("ls", many.commonPrefix)
        assertFalse(many.unique)
        assertEquals("ls", many.insert)
        val sp = WordCompletion.build(t("ls /tmp/My")!!, listOf("/tmp/My Dir/", "/tmp/My Other"))
        assertEquals(listOf("/tmp/My\\ Dir/", "/tmp/My\\ Other"), sp.candidates)
        assertEquals("/tmp/My\\ ", sp.commonPrefix)
        val tr = WordCompletion.build(t("ls")!!, listOf("ls", WordCompletion.TRUNCATED))
        assertTrue(tr.truncated)
        assertEquals(listOf("ls"), tr.candidates)
 // Datos no confiables: lo que no empieza por lo tecleado se descarta.
        assertEquals(listOf("lsx"), WordCompletion.build(t("ls")!!, listOf("lsx", "otra", "")).candidates)
        val tilde = WordCompletion.build(t("ls ~/a")!!, listOf("~/a.txt", "~/a b"))
        assertEquals(listOf("~/a\\ b", "~/a.txt"), tilde.candidates)
        assertEquals("~/a", tilde.commonPrefix)
    }
}
