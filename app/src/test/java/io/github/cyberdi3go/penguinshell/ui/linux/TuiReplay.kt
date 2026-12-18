/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction

/**
 * reproduce una captura real de nano/vim (lecturas del pty tal cual, con marcas de resize)
 * por el mismo camino que [LinuxSessionController]: UTF-8 por trozos → [AltScreenSplitter] → [VtScreen].
 * Formato: por trozo, u32 big-endian con la longitud y los bytes; 0xFFFFFFFF + u16 cols + u16 rows = resize.
 */
object TuiReplay {
    sealed class Ev {
        class Data(val bytes: ByteArray) : Ev()
        class Resize(val cols: Int, val rows: Int) : Ev()
    }

    fun load(name: String): List<Ev> {
        val d = TuiReplay::class.java.classLoader!!.getResourceAsStream("tui25/$name.chunks")!!.readBytes()
        val b = ByteBuffer.wrap(d)
        val out = ArrayList<Ev>()
        while (b.remaining() >= 4) {
            val n = b.int
            if (n == -1) { out += Ev.Resize(b.short.toInt() and 0xFFFF, b.short.toInt() and 0xFFFF); continue }
            val a = ByteArray(n); b.get(a); out += Ev.Data(a)
        }
        return out
    }

 /** Lo que se ve en cada momento: una entrada por trozo con la rejilla (null fuera de la pantalla completa). */
    class Result(val frames: List<List<String>?>, val exitedAlt: Boolean, val lastAlt: List<String>?)

    fun run(evs: List<Ev>, cols: Int = 40, rows: Int = 20, split: (ByteArray) -> List<ByteArray> = { listOf(it) }): Result {
        val dec = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE)
        val splitter = AltScreenSplitter()
        var screen: VtScreen? = null
        var size = cols to rows
        val frames = ArrayList<List<String>?>()
        var exited = false
        var lastAlt: List<String>? = null
        var pending = ByteArray(0)
        for (e in evs) when (e) {
            is Ev.Resize -> { size = e.cols to e.rows; screen?.resize(e.cols, e.rows) }
            is Ev.Data -> for (part in split(e.bytes)) {
                val all = pending + part
                val bb = ByteBuffer.wrap(all)
                val cb = CharBuffer.allocate(all.size + 4)
                dec.decode(bb, cb, false)
                pending = all.copyOfRange(bb.position(), all.size)
                cb.flip()
                for (p in splitter.feed(cb.toString())) when (p) {
                    AltScreenSplitter.Part.Enter -> screen = VtScreen(size.first, size.second)
                    AltScreenSplitter.Part.Exit -> { lastAlt = screen?.mapRows { screen!!.rowText(it) }; screen = null; exited = true }
                    is AltScreenSplitter.Part.Alt -> screen?.feed(p.text)
                    is AltScreenSplitter.Part.Normal -> Unit
                }
                frames += screen?.let { s -> s.mapRows { s.rowText(it) } }
            }
        }
        return Result(frames, exited, lastAlt)
    }
}
