/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [VtScreen] frente a bytes REALES de readline/bash 5.2 (capturas de BUILD en
 * `resources/pty-capturas`, proot x86 + Debian 13) y la pantalla esperada de pyte (`PANTALLAS.txt`).
 * Cubre `\r`, `\b`, `\a`, `ESC[K`, `ESC[nC`, `ESC[nA`, `ESC[n@`, `ESC[H`/`ESC[2J`, autowrap diferido,
 * OSC 0/7/6973 con BEL y `?2004h/l` ignorados. Los `resize-*` no tienen oráculo (pyte no redimensiona).
 */
class R7VtCapturesTest {
    private fun res(name: String): ByteArray =
        checkNotNull(javaClass.classLoader!!.getResourceAsStream("pty-capturas/$name")) { "falta $name" }.readBytes()

    private data class Expected(val lines: List<String>, val row: Int, val col: Int)

    private fun oracle(): Map<String, Expected> {
        val out = LinkedHashMap<String, Expected>()
        var name: String? = null; var row = 0; var col = 0; val acc = mutableListOf<String>()
        fun flush() { name?.let { out[it] = Expected(acc.toList().let { l -> if (l == listOf("(vacía)")) emptyList() else l }, row, col) }; acc.clear() }
        val head = Regex("""^=== (\S+)\s+\(cursor fila (\d+) col (\d+)\)""")
        for (line in String(res("PANTALLAS.txt"), Charsets.UTF_8).lines()) {
            val m = head.find(line)
            when {
                m != null -> { flush(); name = m.groupValues[1]; row = m.groupValues[2].toInt(); col = m.groupValues[3].toInt() }
                line.startsWith("|") -> acc += line.substring(1)
            }
        }
        flush()
        return out
    }

    private fun render(name: String): Pair<List<String>, Pair<Int, Int>> {
        val (cols, rows) = Regex("""(\d+)x(\d+)""").find(name)!!.destructured
        val vt = VtScreen(cols.toInt(), rows.toInt())
 // Trozos pequeños, como lee la pty: secuencias partidas a la mitad.
        String(res("$name.bin"), Charsets.UTF_8).chunked(5).forEach { vt.feed(it) }
        val lines = (0 until rows.toInt()).map { vt.rowText(it) }.toMutableList()
        while (lines.isNotEmpty() && lines.last().isEmpty()) lines.removeAt(lines.lastIndex)
        return lines to (vt.cursorRow to vt.cursorCol)
    }

    @Test fun everyCaptureMatchesReferenceScreen() {
        val cases = oracle().filterKeys { !it.startsWith("resize") }
        assertTrue("faltan capturas: ${cases.size}", cases.size >= 90)
        val bad = mutableListOf<String>()
        for ((name, exp) in cases) {
            val (lines, cur) = render(name)
            if (lines != exp.lines || cur != (exp.row to exp.col))
                bad += "$name\n  esperado ${exp.lines} cursor ${exp.row},${exp.col}\n  obtenido $lines cursor ${cur.first},${cur.second}"
        }
        assertEquals("pantallas distintas de la referencia:\n" + bad.joinToString("\n"), 0, bad.size)
    }

    @Test fun bracketedPasteAndMarksNeverPaint() {
        val vt = VtScreen(40, 5)
        vt.feed("\u001b]6973;abcd;p;0;L2hvbWU=\u0007\u001b[?2004h\u001b]0;titulo\u0007\u001b]7;file://h/home\u0007ok\u0007\u001b[?2004l\r")
        assertEquals("ok", vt.rowText(0))
        assertEquals(0, vt.cursorCol)
    }

    @Test fun resizeRedrawOnEmptyPromptLeavesNothing() {
 // readline al recibir SIGWINCH con la línea vacía (`PS1=`): `\r\e[K\r`.
        val vt = VtScreen(40, 5)
        vt.feed("echo ok\r\nok\r\n")
        vt.resize(97, 31)
        vt.feed("\r\u001b[K\r")
        assertEquals(listOf("echo ok", "ok", ""), (0..2).map { vt.rowText(it) })
        assertEquals(2 to 0, vt.cursorRow to vt.cursorCol)
    }
}
